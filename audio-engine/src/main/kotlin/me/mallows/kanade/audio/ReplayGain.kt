package me.mallows.kanade.audio

import kotlin.math.pow

enum class ReplayGainMode { OFF, TRACK, ALBUM }

data class ReplayGain(
  val trackGainDb: Float? = null,
  val trackPeak: Float? = null,
  val albumGainDb: Float? = null,
  val albumPeak: Float? = null,
) {
  fun linearGain(mode: ReplayGainMode): Double {
    val (gain, peak) = when (mode) {
      ReplayGainMode.OFF -> return 1.0
      ReplayGainMode.TRACK -> (trackGainDb ?: albumGainDb) to (trackPeak ?: albumPeak)
      ReplayGainMode.ALBUM -> (albumGainDb ?: trackGainDb) to (albumPeak ?: trackPeak)
    }
    val linear = 10.0.pow((gain ?: return 1.0) / 20.0)
    return if (peak != null && peak > 0f) minOf(linear, 1.0 / peak) else linear
  }

  val isEmpty: Boolean get() = trackGainDb == null && albumGainDb == null

  companion object {
    fun parse(tags: Map<String, String>): ReplayGain {
      val t = tags.mapKeys { it.key.uppercase() }
      fun number(key: String): Float? =
        t[key]?.trim()?.removeSuffix("dB")?.removeSuffix("DB")?.trim()?.replace(',', '.')?.toFloatOrNull()
          ?.takeIf { it.isFinite() }
      return ReplayGain(
        trackGainDb = number("REPLAYGAIN_TRACK_GAIN")?.coerceIn(-30f, 30f),
        trackPeak = number("REPLAYGAIN_TRACK_PEAK"),
        albumGainDb = number("REPLAYGAIN_ALBUM_GAIN")?.coerceIn(-30f, 30f),
        albumPeak = number("REPLAYGAIN_ALBUM_PEAK"),
      )
    }
  }
}
