package me.mallows.kanade.playback.output

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class DeviceKind { SPEAKER, WIRED, BLUETOOTH, USB, HDMI, OTHER }

data class OutputDevice(
  val kind: DeviceKind,
  val name: String,
  /** 空なら任意 (端末が変換する) */
  val sampleRates: List<Int>,
  val bitDepths: List<Int>,
  val bitPerfectRates: List<Int>,
)

data class StreamFormat(val bits: Int, val sampleRate: Int, val channels: Int, val float: Boolean = false)

enum class BitPerfectState {
  UNAVAILABLE,
  OFF,
  NOT_USB,
  UNSUPPORTED_DEVICE,
  WAITING,
  UNSUPPORTED_FORMAT,
  ACTIVE,
}

data class OutputInfo(
  val source: StreamFormat? = null,
  val floatProcessing: Boolean = false,
  val output: StreamFormat? = null,
  val device: OutputDevice? = null,
  val bitPerfect: BitPerfectState = BitPerfectState.UNAVAILABLE,
  val replayGainDb: Float? = null,
)

@Singleton
class OutputMonitor @Inject constructor() {
  private val state = MutableStateFlow(OutputInfo())
  val info: StateFlow<OutputInfo> = state.asStateFlow()

  fun update(transform: (OutputInfo) -> OutputInfo) = state.update(transform)
}
