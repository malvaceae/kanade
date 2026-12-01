package me.mallows.kanade.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameMillis
import me.mallows.kanade.playback.PlayerState

val LocalPlaybackPosition = compositionLocalOf<(String?) -> Long?> { { null } }

@Composable
fun rememberPlaybackPosition(state: PlayerState): State<Long> {
  val read = LocalPlaybackPosition.current
  val latest = rememberUpdatedState(state)
  // 再生中は毎フレーム進めて、位置を読み直す合図にする
  val frame = remember { mutableLongStateOf(0L) }
  LaunchedEffect(state.isPlaying) {
    if (state.isPlaying) while (true) withFrameMillis { frame.longValue = it }
  }
  return remember {
    derivedStateOf {
      frame.longValue
      val s = latest.value
      read(s.mediaId) ?: s.positionMs
    }
  }
}
