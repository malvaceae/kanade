package me.mallows.kanade.playback.output

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import me.mallows.kanade.audio.ReplayGainMode
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Singleton
class OutputSettings @Inject constructor(private val dataStore: DataStore<Preferences>) {

  val bitPerfect: Flow<Boolean> = dataStore.data.map { it[BIT_PERFECT] ?: false }.distinctUntilChanged()

  suspend fun setBitPerfect(enabled: Boolean) {
    dataStore.edit { it[BIT_PERFECT] = enabled }
  }

  val replayGain: Flow<ReplayGainMode> = dataStore.data
    .map { p -> p[REPLAY_GAIN]?.let { runCatching { ReplayGainMode.valueOf(it) }.getOrNull() } ?: ReplayGainMode.OFF }
    .distinctUntilChanged()

  suspend fun setReplayGain(mode: ReplayGainMode) {
    dataStore.edit { it[REPLAY_GAIN] = mode.name }
  }

  val speed: Flow<Float> = dataStore.data.map { it[SPEED] ?: 1f }.distinctUntilChanged()

  suspend fun setSpeed(speed: Float) {
    dataStore.edit { it[SPEED] = speed }
  }

  private companion object {
    val SPEED = floatPreferencesKey("playback_speed")
    val REPLAY_GAIN = stringPreferencesKey("replay_gain")
    val BIT_PERFECT = booleanPreferencesKey("usb_bit_perfect")
  }
}
