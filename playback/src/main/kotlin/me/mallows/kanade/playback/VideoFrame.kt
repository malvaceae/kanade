package me.mallows.kanade.playback

import androidx.media3.common.VideoSize
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class VideoFrame(val mediaId: String?, val aspect: Float)

/**
 * SurfaceViewは、動画が切り替わっても新しい動画の最初のコマが出るまで前のコマを残し、枠の縦横比も大きさが分かるまで前のままになる。
 * そのため画面は、最初のコマが出るまで映像を覆い、枠の縦横比もそのコマの縦横比が分かってから変える
 */
@Singleton
class VideoFrameMonitor @Inject constructor() {
  private val state = MutableStateFlow(VideoFrame(null, 0f))
  val frame: StateFlow<VideoFrame> = state.asStateFlow()

  fun set(mediaId: String?, aspect: Float = 0f) {
    state.value = VideoFrame(mediaId, aspect)
  }
}

fun VideoSize.aspect(): Float = if (width > 0 && height > 0) width * pixelWidthHeightRatio / height else 0f
