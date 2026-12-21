package me.mallows.kanade.playback

import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder
import androidx.media3.session.SessionCommand
import timber.log.Timber

object QueueCommand {
  const val CLEAR = "me.mallows.kanade.CLEAR_QUEUE"
  const val RESTORE = "me.mallows.kanade.RESTORE_QUEUE"

  val clear = SessionCommand(CLEAR, Bundle.EMPTY)
  val restore = SessionCommand(RESTORE, Bundle.EMPTY)
}

/** シャッフルの順は `MediaController` からは指定できないので、消去と元に戻すはサービスの中で行う */
@OptIn(UnstableApi::class)
class QueueClearer(private val player: ExoPlayer, private val fading: FadingPlayer) {

  private class Snapshot(
    val items: List<MediaItem>,
    val index: Int,
    val positionMs: Long,
    val shuffleOrder: ShuffleOrder,
    val playWhenReady: Boolean,
  )

  private var snapshot: Snapshot? = null

  suspend fun clear(): Boolean {
    if (player.mediaItemCount == 0) return false
    val playWhenReady = fading.playWhenReady
    fading.pauseAndWait()
    val s = Snapshot(
      items = (0 until player.mediaItemCount).map(player::getMediaItemAt),
      index = player.currentMediaItemIndex,
      positionMs = player.currentPosition,
      shuffleOrder = player.shuffleOrder,
      playWhenReady = playWhenReady,
    )
    snapshot = s
    player.clearMediaItems()
    Timber.d("キューを消去: %d曲, %d曲目, %dms", s.items.size, s.index, s.positionMs)
    return true
  }

  fun restore(): Boolean {
    val s = snapshot ?: return false
    snapshot = null
    // 消したあとに曲を入れていたら、そちらを残す
    if (player.mediaItemCount > 0) return false
    Timber.d("キューを戻す: %d曲, %d曲目, %dms", s.items.size, s.index, s.positionMs)
    player.setMediaItems(s.items, s.index, s.positionMs)
    // 入れ直すと `keepShuffleFromCurrent` が順を作り直すので、そのあとで戻す
    player.setShuffleOrder(s.shuffleOrder)
    player.prepare()
    if (s.playWhenReady) fading.play()
    return true
  }
}
