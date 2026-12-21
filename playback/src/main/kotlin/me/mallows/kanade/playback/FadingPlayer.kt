package me.mallows.kanade.playback

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.FlagSet
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine

internal const val FADE_MS = 300L
private const val FADE_STEP_MS = 10L

internal fun fadeDuration(from: Float, to: Float): Long = (abs(to - from) * FADE_MS).roundToLong()

internal fun fadeLevel(from: Float, to: Float, elapsedMs: Long, durationMs: Long): Float =
  if (durationMs <= 0) to else from + (to - from) * (elapsedMs.toFloat() / durationMs).coerceIn(0f, 1f)

/**
 * 一時停止は音量を下げきってから止め、曲の途中からの再開は音が出始めてから音量を上げる。
 * 音量は `AudioTrack` の音量で変える (DSPで下げると、出力のバッファの分だけ遅れて聞こえる)。
 */
@OptIn(UnstableApi::class)
class FadingPlayer(
  private val player: ExoPlayer,
  private val scope: CoroutineScope,
  private val canFade: () -> Boolean,
) : ForwardingPlayer(player) {

  private var job: Job? = null
  private val listeners = mutableListOf<Player.Listener>()

  // 下げている間も、画面や通知のボタンはすぐ「止まった」にする (MediaControllerは押した時点で切り替えるが、セッションから届く状態で戻ってしまう)
  private var fadingOut = false

  // 音量の数値を直線で変えると、終わり際に急に消えたように聞こえるので、2乗で変える
  private var level: Float
    get() = sqrt(player.volume)
    set(value) { player.volume = value * value }

  override fun addListener(listener: Player.Listener) {
    super.addListener(listener)
    listeners += listener
  }

  override fun removeListener(listener: Player.Listener) {
    super.removeListener(listener)
    listeners -= listener
  }

  override fun getPlayWhenReady(): Boolean = !fadingOut && super.getPlayWhenReady()

  override fun isPlaying(): Boolean = !fadingOut && super.isPlaying()

  override fun play() {
    job?.cancel()
    setFadingOut(false)
    when {
      !canFade() -> {
        level = 1f
        super.play()
      }
      player.isPlaying -> job = scope.launch { ramp(1f) }
      player.currentPosition > 0 -> {
        level = 0f
        super.play()
        job = scope.launch {
          awaitPlaying()
          ramp(1f)
        }
      }
      else -> {
        level = 1f
        super.play()
      }
    }
  }

  override fun pause() {
    job?.cancel()
    if (!canFade() || !player.isPlaying) {
      super.pause()
      fadingOut = false
      return
    }
    setFadingOut(true)
    job = scope.launch {
      ramp(0f)
      super.pause()
      fadingOut = false
    }
  }

  suspend fun pauseAndWait() {
    pause()
    job?.join()
  }

  override fun setPlayWhenReady(playWhenReady: Boolean) = if (playWhenReady) play() else pause()

  override fun release() {
    job?.cancel()
    super.release()
  }

  private fun setFadingOut(value: Boolean) {
    if (fadingOut == value) return
    fadingOut = value
    val playWhenReady = getPlayWhenReady()
    val playing = isPlaying()
    val events = Player.Events(
      FlagSet.Builder().addAll(Player.EVENT_PLAY_WHEN_READY_CHANGED, Player.EVENT_IS_PLAYING_CHANGED).build(),
    )
    listeners.toList().forEach {
      it.onPlayWhenReadyChanged(playWhenReady, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
      it.onIsPlayingChanged(playing)
      it.onEvents(this, events)
    }
  }

  private suspend fun ramp(to: Float) {
    val from = level
    val duration = fadeDuration(from, to)
    val start = SystemClock.uptimeMillis()
    while (true) {
      val elapsed = SystemClock.uptimeMillis() - start
      level = fadeLevel(from, to, elapsed, duration)
      if (elapsed >= duration) return
      delay(FADE_STEP_MS)
    }
  }

  private suspend fun awaitPlaying() {
    if (player.isPlaying) return
    suspendCancellableCoroutine { cont ->
      val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
          if (!isPlaying) return
          player.removeListener(this)
          cont.resumeWith(Result.success(Unit))
        }
      }
      player.addListener(listener)
      cont.invokeOnCancellation { player.removeListener(listener) }
    }
  }
}
