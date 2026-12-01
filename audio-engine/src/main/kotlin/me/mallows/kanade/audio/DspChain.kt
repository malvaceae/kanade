package me.mallows.kanade.audio

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow

/**
 * [process]は再生スレッドから、[update]は別スレッドから呼ぶ。
 * 係数を急に替えるとプツッと鳴るため、設定が変わったら新旧の両方で約20ms処理し、出力を少しずつ入れ替える。
 */
class DspChain {

  private class Plan(
    val settings: EqSettings,
    val sampleRate: Double,
    val preampGain: Double,
    val filters: Array<BiquadCoefficients>,
  ) {
    val active: IntArray =
      if (settings.enabled) filters.indices.filter { !filters[it].isIdentity }.toIntArray() else IntArray(0)
    val gain: Double = if (settings.enabled) preampGain else 1.0
    val limiter: Boolean = settings.enabled && settings.limiter
    val left: Double = (1.0 - settings.balance).coerceAtMost(1.0)
    val right: Double = (1.0 + settings.balance).coerceAtMost(1.0)
    val mono: Boolean = settings.mono
    val stereoStage: Boolean = mono || settings.balance != 0f
  }

  @Volatile private var plan: Plan = buildPlan(EqSettings(), 48_000.0)
  /** 再生スレッドだけが触る */
  private var applied: Plan = plan

  private var channels = 2
  /** 再生中に配列を作らないよう使い回す */
  private var frame = DoubleArray(2)
  private var fadeFrame = DoubleArray(2)
  private var states: Array<Array<BiquadState>> = emptyArray()
  private var fading: Plan? = null
  private var fadeStates: Array<Array<BiquadState>> = emptyArray()
  private var fadeLength = 960
  private var fadePosition = 0

  @Volatile private var inputGainTarget = 1.0
  private var inputGain = 1.0
  private var inputGainStep = 1.0 / 960

  fun setInputGain(linear: Double) {
    inputGainTarget = linear
  }

  private var limiterGain = 1.0
  private var releaseCoef = 0.0

  val settings: EqSettings get() = plan.settings

  fun configure(sampleRate: Int, channelCount: Int) {
    channels = channelCount
    frame = DoubleArray(channelCount)
    fadeFrame = DoubleArray(channelCount)
    plan = buildPlan(plan.settings, sampleRate.toDouble())
    applied = plan
    states = newStates()
    fadeStates = newStates()
    releaseCoef = exp(-1.0 / (0.05 * sampleRate))
    fadeLength = (0.02 * sampleRate).toInt().coerceAtLeast(1)
    inputGainStep = 1.0 / fadeLength
    reset()
  }

  fun update(settings: EqSettings) {
    plan = buildPlan(settings, plan.sampleRate)
  }

  fun reset() {
    states.forEach { s -> s.forEach(BiquadState::reset) }
    applied = plan
    fading = null
    limiterGain = 1.0
    inputGain = inputGainTarget
  }

  private fun newStates() = Array(plan.filters.size) { Array(channels) { BiquadState() } }

  private fun beginFade(next: Plan) {
    if (states.size != next.filters.size) states = newStates()
    if (fadeStates.size != states.size) fadeStates = newStates()
    for (k in states.indices) for (c in 0 until channels) fadeStates[k][c].copyFrom(states[k][c])
    // 使っていなかったフィルターには古い値が残っている
    val wasActive = applied.active
    for (k in next.active) if (k !in wasActive) states[k].forEach(BiquadState::reset)
    fading = applied
    fadePosition = 0
    applied = next
  }

  fun process(samples: FloatArray, count: Int) {
    val latest = plan
    if (latest !== applied && fading == null) beginFade(latest)
    val p = applied
    if (states.size != p.filters.size) states = newStates()
    val frames = count / channels
    val threshold = 0.966 // -0.3dBFS
    for (f in 0 until frames) {
      val base = f * channels
      val old = fading
      val mix = if (old != null) (fadePosition + 1).toDouble() / fadeLength else 1.0
      val gainTarget = inputGainTarget
      if (inputGain != gainTarget) {
        val d = gainTarget - inputGain
        inputGain = if (abs(d) <= inputGainStep) gainTarget else inputGain + inputGainStep * if (d > 0) 1 else -1
      }
      for (c in 0 until channels) {
        val input = samples[base + c] * inputGain
        var x = input * p.gain
        for (k in p.active) x = states[k][c].process(p.filters[k], x)
        frame[c] = x
        if (old != null) {
          var y = input * old.gain
          for (k in old.active) y = fadeStates[k][c].process(old.filters[k], y)
          fadeFrame[c] = y
        }
      }
      if (channels == 2) {
        stereo(p, frame)
        if (old != null) stereo(old, fadeFrame)
      }
      var peak = 0.0
      for (c in 0 until channels) {
        val x = if (old != null) fadeFrame[c] + (frame[c] - fadeFrame[c]) * mix else frame[c]
        frame[c] = x
        peak = maxOf(peak, abs(x))
      }
      if (old != null && ++fadePosition >= fadeLength) fading = null
      val useLimiter = p.limiter || old?.limiter == true
      if (useLimiter) {
        val needed = if (peak > threshold) threshold / peak else 1.0
        limiterGain = if (needed < limiterGain) needed else needed + (limiterGain - needed) * releaseCoef
      } else {
        limiterGain = 1.0
      }
      for (c in 0 until channels) {
        samples[base + c] = (frame[c] * limiterGain).coerceIn(-1.0, 1.0).toFloat()
      }
    }
  }

  private fun stereo(p: Plan, lr: DoubleArray) {
    if (!p.stereoStage) return
    if (p.mono) {
      val m = (lr[0] + lr[1]) * 0.5
      lr[0] = m
      lr[1] = m
    }
    lr[0] *= p.left
    lr[1] *= p.right
  }

  companion object {
    private fun buildPlan(settings: EqSettings, sampleRate: Double): Plan {
      val bands = EqSettings.BAND_FREQUENCIES.mapIndexed { i, freq ->
        BiquadCoefficients.peaking(freq, settings.bands[i].toDouble(), EqSettings.BAND_Q, sampleRate)
      }
      val tone = listOf(
        BiquadCoefficients.lowShelf(EqSettings.BASS_FREQUENCY, settings.bassDb.toDouble(), sampleRate),
        BiquadCoefficients.highShelf(EqSettings.TREBLE_FREQUENCY, settings.trebleDb.toDouble(), sampleRate),
      )
      return Plan(
        settings = settings,
        sampleRate = sampleRate,
        preampGain = 10.0.pow(settings.preampDb / 20.0),
        filters = (bands + tone).toTypedArray(),
      )
    }

    fun responseDb(settings: EqSettings, freq: Double, sampleRate: Double = 48_000.0): Double {
      val p = buildPlan(settings, sampleRate)
      return settings.preampDb + p.filters.sumOf { it.magnitudeDb(freq, sampleRate) }
    }
  }
}
