package me.mallows.kanade.playback

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** 対象外の曲はキューから外さずに残す (フォルダを選び直せば、元どおり再生できるように) */
class ExcludedSkipper(
  private val player: Player,
  excludedIds: Flow<Set<Long>>,
  scope: CoroutineScope,
) : Player.Listener {
  private var excluded: Set<Long> = emptySet()
  private var lastIndex = C.INDEX_UNSET

  init {
    scope.launch { excludedIds.collect { excluded = it } }
    player.addListener(this)
  }

  private fun isExcluded(index: Int): Boolean =
    player.getMediaItemAt(index).mediaId.toLongOrNull()?.let { it in excluded } == true

  override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
    val now = player.currentMediaItemIndex
    val from = lastIndex
    lastIndex = now
    if (now == C.INDEX_UNSET || player.mediaItemCount == 0 || !isExcluded(now)) return

    val timeline = player.currentTimeline
    val shuffle = player.shuffleModeEnabled
    // Media3の「次へ」「前へ」と同じく、1曲リピートは曲を移るときはリピートなしとして扱う
    val repeat = if (player.repeatMode == Player.REPEAT_MODE_ONE) Player.REPEAT_MODE_OFF else player.repeatMode
    val backward = from != C.INDEX_UNSET && from < player.mediaItemCount &&
      timeline.getPreviousWindowIndex(from, repeat, shuffle) == now
    var i = now
    for (step in 0 until player.mediaItemCount) {
      i = if (backward) timeline.getPreviousWindowIndex(i, repeat, shuffle) else timeline.getNextWindowIndex(i, repeat, shuffle)
      if (i == C.INDEX_UNSET || i == now) break
      if (!isExcluded(i)) {
        lastIndex = i
        player.seekTo(i, 0L)
        return
      }
    }
    if (from != C.INDEX_UNSET && from < player.mediaItemCount && from != now && !isExcluded(from)) {
      lastIndex = from
      player.seekTo(from, 0L)
    }
    if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO || isExcluded(player.currentMediaItemIndex)) player.pause()
  }
}
