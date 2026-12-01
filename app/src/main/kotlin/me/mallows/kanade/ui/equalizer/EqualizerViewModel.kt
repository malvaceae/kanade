package me.mallows.kanade.ui.equalizer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.mallows.kanade.audio.DspChain
import me.mallows.kanade.audio.EqPreset
import me.mallows.kanade.audio.EqSettings
import me.mallows.kanade.playback.EqRepository
import me.mallows.kanade.playback.UserPreset
import me.mallows.kanade.playback.output.BitPerfectState
import me.mallows.kanade.playback.output.OutputDevice
import me.mallows.kanade.playback.output.OutputMonitor
import me.mallows.kanade.playback.output.OutputSettings
import me.mallows.kanade.audio.ReplayGainMode
import me.mallows.kanade.core.data.db.EqPresetEntity

/** 保存は0.3秒待ってまとめる (スライダーを動かしている間に何度も書き込まないため) */
@HiltViewModel
class EqualizerViewModel @Inject constructor(
  private val repository: EqRepository,
  private val dsp: DspChain,
  output: OutputMonitor,
  private val outputSettings: OutputSettings,
) : ViewModel() {

  val replayGain: StateFlow<ReplayGainMode> =
    outputSettings.replayGain.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReplayGainMode.OFF)

  fun setReplayGain(mode: ReplayGainMode) {
    viewModelScope.launch { outputSettings.setReplayGain(mode) }
  }


  val bitPerfectActive: StateFlow<Boolean> = output.info
    .map { it.bitPerfect == BitPerfectState.ACTIVE }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

  val device: StateFlow<OutputDevice?> = output.info
    .map { it.device }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

  val perDevice: StateFlow<Boolean> =
    repository.perDevice.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

  /** 出力先が変わっても、編集を変更前の出力先に保存するため持つ */
  private var target: String? = null

  private val _settings = MutableStateFlow(dsp.settings)
  val settings: StateFlow<EqSettings> = _settings.asStateFlow()

  val userPresets: StateFlow<List<UserPreset>> =
    repository.userPresets.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  private var saveJob: Job? = null

  init {
    viewModelScope.launch {
      repository.target.combine(repository.settings) { t, s -> t to s }.collect { (t, s) ->
        if (saveJob?.isActive == true) return@collect
        target = t
        _settings.value = s
      }
    }
  }

  private fun edit(transform: (EqSettings) -> EqSettings) {
    val next = transform(_settings.value)
    _settings.value = next
    dsp.update(next)
    saveJob?.cancel()
    val to = target
    saveJob = viewModelScope.launch {
      delay(300)
      repository.save(next, to)
    }
  }

  fun setPerDevice(enabled: Boolean) {
    viewModelScope.launch {
      // 分けるときは今の設定をこの出力先の設定として引き継ぐ
      saveJob?.join()
      repository.setPerDevice(enabled)
      if (enabled) repository.save(_settings.value)
    }
  }

  fun setEnabled(enabled: Boolean) = edit { it.copy(enabled = enabled) }
  fun setBand(index: Int, db: Float) = edit { it.withBand(index, db) }
  fun setPreamp(db: Float) = edit { it.copy(preampDb = db) }
  fun setBass(db: Float) = edit { it.copy(bassDb = db) }
  fun setTreble(db: Float) = edit { it.copy(trebleDb = db) }
  fun setLimiter(on: Boolean) = edit { it.copy(limiter = on) }
  fun setBalance(balance: Float) = edit { it.copy(balance = balance.coerceIn(-1f, 1f)) }
  fun setMono(on: Boolean) = edit { it.copy(mono = on) }

  fun applyPreset(preset: EqPreset) = edit { it.applyPreset(preset).copy(enabled = true) }

  fun reset() = edit { it.applyPreset(EqPreset.BUILT_IN.first()) }

  suspend fun savePreset(name: String): String {
    val preset = _settings.value.toPreset(name.trim())
    repository.savePreset(preset)
    return preset.name
  }

  suspend fun renamePreset(id: Long, name: String) = repository.renamePreset(id, name.trim())

  suspend fun deletePreset(id: Long) = repository.deletePreset(id)

  suspend fun restorePreset(preset: EqPresetEntity) = repository.restorePreset(preset)

  override fun onCleared() {
    // viewModelScopeはすでに止まっているので、MainScopeで保存する
    val pending = _settings.value
    val to = target
    if (saveJob?.isActive == true) {
      kotlinx.coroutines.MainScope().launch { repository.save(pending, to) }
    }
  }
}

fun EqSettings.matchingPresetName(userPresets: List<UserPreset>): String? {
  val presets = EqPreset.BUILT_IN + userPresets.map { it.preset }
  return presets.firstOrNull { matches(it) }?.name
}

fun EqSettings.matchingUserPreset(userPresets: List<UserPreset>): UserPreset? =
  if (EqPreset.BUILT_IN.any { matches(it) }) null else userPresets.firstOrNull { matches(it.preset) }

private fun EqSettings.matches(p: EqPreset) =
  p.bands == bands && p.preampDb == preampDb && p.bassDb == bassDb && p.trebleDb == trebleDb
