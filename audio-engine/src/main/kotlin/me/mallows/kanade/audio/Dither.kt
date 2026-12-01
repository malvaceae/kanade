package me.mallows.kanade.audio

/** TPDF (三角分布) のディザ。丸めの誤差が音と相関したひずみにならないよう、1段分の雑音を足してから丸める */
class Dither(seed: Long = 0x2545F4914F6CDD1DL) {
  private var state = if (seed == 0L) 1L else seed

  private fun uniform(): Float {
    var x = state
    x = x xor (x shl 13)
    x = x xor (x ushr 7)
    x = x xor (x shl 17)
    state = x
    return ((x ushr 40).toInt() / 16777216f) - 0.5f
  }

  fun apply(samples: FloatArray, count: Int, bits: Int) {
    val lsb = 1f / (1 shl (bits - 1))
    for (i in 0 until count) samples[i] += (uniform() + uniform()) * lsb
  }
}
