package me.mallows.kanade.audio

data class EqSettings(
  val enabled: Boolean = false,
  val bands: List<Float> = List(BAND_FREQUENCIES.size) { 0f },
  val preampDb: Float = 0f,
  val bassDb: Float = 0f,
  val trebleDb: Float = 0f,
  val limiter: Boolean = true,
  val balance: Float = 0f,
  val mono: Boolean = false,
) {
  init {
    require(bands.size == BAND_FREQUENCIES.size) { "バンド数が違います" }
  }

  fun withBand(index: Int, db: Float) = copy(bands = bands.toMutableList().also { it[index] = db.coerceIn(-MAX_DB, MAX_DB) })

  fun toPreset(name: String) = EqPreset(name, bands, preampDb, bassDb, trebleDb)

  fun applyPreset(preset: EqPreset) = copy(
    bands = preset.bands,
    preampDb = preset.preampDb,
    bassDb = preset.bassDb,
    trebleDb = preset.trebleDb,
  )

  fun encode(): String =
    listOf(enabled, preampDb, bassDb, trebleDb, limiter, bands.joinToString(","), balance, mono).joinToString(";")

  companion object {
    val BAND_FREQUENCIES = listOf(31.0, 62.0, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0)

    /** 1オクターブ間隔のバンドに合うQ */
    const val BAND_Q = 1.41

    const val MAX_DB = 15f
    const val BASS_FREQUENCY = 100.0
    const val TREBLE_FREQUENCY = 10000.0

    fun decode(text: String?): EqSettings {
      val parts = text?.split(';') ?: return EqSettings()
      return runCatching {
        EqSettings(
          enabled = parts[0].toBooleanStrict(),
          preampDb = parts[1].toFloat(),
          bassDb = parts[2].toFloat(),
          trebleDb = parts[3].toFloat(),
          limiter = parts[4].toBooleanStrict(),
          bands = parts[5].split(',').map(String::toFloat),
          // 古い保存データには6番目以降が無い
          balance = parts.getOrNull(6)?.toFloat()?.coerceIn(-1f, 1f) ?: 0f,
          mono = parts.getOrNull(7)?.toBooleanStrict() ?: false,
        )
      }.getOrDefault(EqSettings())
    }
  }
}

data class EqPreset(
  val name: String,
  val bands: List<Float>,
  val preampDb: Float = 0f,
  val bassDb: Float = 0f,
  val trebleDb: Float = 0f,
) {
  companion object {
    val BUILT_IN = listOf(
      EqPreset("フラット", List(10) { 0f }),
      EqPreset("低音強調", listOf(6f, 5f, 4f, 2f, 0f, 0f, 0f, 0f, 0f, 0f), preampDb = -3f),
      EqPreset("高音強調", listOf(0f, 0f, 0f, 0f, 0f, 1f, 2f, 4f, 5f, 6f), preampDb = -3f),
      EqPreset("ボーカル", listOf(-2f, -2f, -1f, 0f, 2f, 4f, 4f, 2f, 0f, -1f), preampDb = -2f),
      EqPreset("クラシック", listOf(3f, 2f, 1f, 0f, 0f, 0f, -1f, -1f, 1f, 2f), preampDb = -1f),
      EqPreset("ロック", listOf(4f, 3f, 1f, -1f, -2f, -1f, 1f, 3f, 4f, 4f), preampDb = -2f),
      EqPreset("ポップス", listOf(-1f, 2f, 3f, 4f, 3f, 0f, -1f, -1f, -1f, -1f), preampDb = -3f),
      EqPreset("ライブ", listOf(-2f, 0f, 2f, 3f, 3f, 3f, 2f, 1f, 1f, 1f), preampDb = -2f),
      EqPreset("ラウドネス", listOf(5f, 4f, 2f, 0f, -1f, -1f, 0f, 2f, 4f, 5f), preampDb = -3f),
    )
  }
}
