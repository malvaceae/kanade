package me.mallows.kanade.playback

import androidx.media3.common.Player
import javax.inject.Inject
import javax.inject.Singleton

/**
 * MediaControllerの位置は見積もりで、再生を始めた直後の約0.1秒は先に進みすぎてあとで戻るので、
 * 同じプロセスにある再生サービスのプレイヤーの位置を直接読む。メインスレッドから読む
 */
@Singleton
class PlayerPosition @Inject constructor() {
  @Volatile
  private var player: Player? = null

  fun attach(player: Player) {
    this.player = player
  }

  fun detach(player: Player) {
    if (this.player === player) this.player = null
  }

  fun read(mediaId: String?): Long? {
    val player = player ?: return null
    return positionIfCurrent(player.currentMediaItem?.mediaId, player.currentPosition, mediaId)
  }
}

internal fun positionIfCurrent(current: String?, position: Long, wanted: String?): Long? =
  if (current != null && current == wanted) position else null
