package me.mallows.kanade.playback

import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder
import kotlin.random.Random

/**
 * Media3はシャッフルをオンにしても今の曲を先頭にしないので、今の曲より前に来る曲がリピートなしでは流れない。
 * そのため、今の曲を先頭にして作り直す。
 */
@OptIn(UnstableApi::class)
fun ExoPlayer.shuffleFromCurrent() {
  val count = mediaItemCount
  if (count <= 1) return
  val current = currentMediaItemIndex
  val rest = (0 until count).filter { it != current }.shuffled()
  setShuffleOrder(ShuffleOrder.DefaultShuffleOrder((listOf(current) + rest).toIntArray(), Random.nextLong()))
}

/**
 * キューへの追加では作り直さない (今のランダムな順を保つ)。
 * 全曲リピートでは、順の最後の曲が始まったときに作り直す (一周して戻ってからだと、戻った先の曲が毎周同じになる)
 */
@OptIn(UnstableApi::class)
fun ExoPlayer.keepShuffleFromCurrent() {
  addListener(object : Player.Listener {
    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
      if (shuffleModeEnabled) shuffleFromCurrent()
    }

    override fun onRepeatModeChanged(repeatMode: Int) {
      reshuffleAtLast()
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
      if (!shuffleModeEnabled) return
      if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) shuffleFromCurrent() else reshuffleAtLast()
    }

    fun reshuffleAtLast() {
      if (!shuffleModeEnabled || repeatMode != Player.REPEAT_MODE_ALL || mediaItemCount <= 2) return
      val timeline = currentTimeline
      if (!timeline.isEmpty && currentMediaItemIndex == timeline.getLastWindowIndex(true)) shuffleFromCurrent()
    }
  })
}
