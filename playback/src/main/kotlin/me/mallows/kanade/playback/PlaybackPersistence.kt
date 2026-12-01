package me.mallows.kanade.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import me.mallows.kanade.core.data.db.PlaybackStateDao
import me.mallows.kanade.core.data.db.PlaybackStateEntity
import me.mallows.kanade.core.data.db.TrackDao
import timber.log.Timber

class PlaybackPersistence(
  private val stateDao: PlaybackStateDao,
  private val trackDao: TrackDao,
  /** プレイヤーを読むので、メインスレッドのスコープにする */
  private val scope: CoroutineScope,
) : Player.Listener {

  /** 再生サービスの終了後も保存を最後まで行うため、サービスのスコープとは分ける */
  private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private var player: Player? = null
  private var pending: Job? = null
  private var ticker: Job? = null

  fun attach(player: Player) {
    this.player = player
    player.addListener(this)
  }

  class Saved(
    val items: List<MediaItem>,
    val index: Int,
    val positionMs: Long,
    val shuffle: Boolean,
    val repeatMode: Int,
  )

  suspend fun load(): Saved? {
    val ids = stateDao.queue()
    val saved = stateDao.state() ?: return null
    if (ids.isEmpty()) return null
    val tracks = trackDao.getByMediaStoreIds(ids).associateBy { it.mediaStoreId }
    // スキャン対象外の曲は除かない (再生のときに飛ばす)
    val currentId = ids.getOrNull(saved.currentIndex)
    val items = ids.mapNotNull { tracks[it]?.toMediaItem() }
    if (items.isEmpty()) return null
    val index = items.indexOfFirst { it.mediaId == currentId?.toString() }
    return Saved(
      items = items,
      index = index.coerceAtLeast(0),
      positionMs = if (index >= 0) saved.positionMs else 0L,
      shuffle = saved.shuffle,
      repeatMode = saved.repeatMode,
    )
  }

  suspend fun restore(player: Player) {
    val saved = load() ?: return
    if (player.mediaItemCount > 0) return
    player.setMediaItems(saved.items, saved.index, saved.positionMs)
    player.shuffleModeEnabled = saved.shuffle
    player.repeatMode = saved.repeatMode
    player.prepare()
    Timber.d("再生状態を復元: %d曲, %d曲目, %dms", saved.items.size, saved.index, saved.positionMs)
  }

  override fun onEvents(player: Player, events: Player.Events) {
    if (events.containsAny(
        Player.EVENT_TIMELINE_CHANGED,
        Player.EVENT_MEDIA_ITEM_TRANSITION,
        Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
        Player.EVENT_REPEAT_MODE_CHANGED,
        Player.EVENT_IS_PLAYING_CHANGED,
        Player.EVENT_POSITION_DISCONTINUITY,
      )
    ) {
      pending?.cancel()
      pending = scope.launch {
        delay(1_000)
        save(player)
      }
    }
    if (events.contains(Player.EVENT_IS_PLAYING_CHANGED)) {
      ticker?.cancel()
      if (player.isPlaying) {
        ticker = scope.launch {
          while (isActive) {
            delay(10_000)
            save(player)
          }
        }
      }
    }
  }

  fun saveNow() {
    pending?.cancel()
    ticker?.cancel()
    player?.let(::save)
  }

  private fun save(player: Player) {
    // 外部のファイルがあるあいだは保存しない (数字でない項目を除いた空のキューやずれたキューで、前回のキューを上書きしてしまう)
    if ((0 until player.mediaItemCount).any { player.getMediaItemAt(it).isExternal }) return
    val ids = (0 until player.mediaItemCount).mapNotNull { player.getMediaItemAt(it).idOrNull() }
    val state = PlaybackStateEntity(
      currentIndex = player.currentMediaItemIndex,
      positionMs = player.currentPosition,
      shuffle = player.shuffleModeEnabled,
      repeatMode = player.repeatMode,
    )
    ioScope.launch {
      runCatching { stateDao.saveAll(ids, state) }
        .onFailure { Timber.e(it, "再生状態を保存できませんでした") }
    }
  }

  private fun MediaItem.idOrNull(): Long? = mediaId.toLongOrNull()
}
