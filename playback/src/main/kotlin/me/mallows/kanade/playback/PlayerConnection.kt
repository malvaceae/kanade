package me.mallows.kanade.playback

import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.SurfaceView
import android.content.ComponentName
import android.content.Context
import kotlinx.coroutines.flow.first
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.core.DataStore
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionToken
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import timber.log.Timber

data class PlayerState(
  val connected: Boolean = false,
  val mediaStoreId: Long? = null,
  val mediaId: String? = null,
  val uri: String? = null,
  val title: String? = null,
  val artist: String? = null,
  val album: String? = null,
  val artworkData: ByteArray? = null,
  val isPlaying: Boolean = false,
  /** シークや曲の切り替え直後の読み込み中に再生ボタンへ変わらないよう、ボタンの表示にはこちらを使う (Media3の標準の画面と同じ決め方) */
  val showPause: Boolean = false,
  val positionMs: Long = 0,
  /** [positionMs]を読んだときの `SystemClock.elapsedRealtime()` */
  val positionAt: Long = 0,
  val durationMs: Long = 0,
  val shuffle: Boolean = false,
  val repeatMode: Int = Player.REPEAT_MODE_OFF,
  val hasNext: Boolean = false,
  val hasPrevious: Boolean = false,
  val speed: Float = 1f,
  /** 画面は、これが変わらない間は再生位置を戻さない (連続して再生しているあいだに戻って見えるのは、見積もりが直される瞬間だけ) */
  val discontinuity: Int = 0,
  val isVideo: Boolean = false,
  val videoAspect: Float = 0f,
) {
  val hasMedia: Boolean get() = mediaId != null

  val isExternal: Boolean get() = mediaId?.startsWith(EXTERNAL_ID_PREFIX) == true
}

data class QueueItem(
  val mediaStoreId: Long,
  val uri: String? = null,
  val isVideo: Boolean = false,
  val title: String,
  val artist: String?,
  val queued: Boolean,
  /** プレイヤー上の位置 (シャッフル中は表示の順と違う) */
  val index: Int = -1,
)

/** 外部のアプリから開いたファイルはIDから作り直せない (URIが要る) ので、プレイヤー上の項目 ([mediaItem]) も持つ */
class RemovedQueueItem internal constructor(internal val item: QueueItem, internal val mediaItem: MediaItem)

data class QueueState(
  val current: QueueItem? = null,
  val currentIndex: Int = 0,
  val upcoming: List<QueueItem> = emptyList(),
  val shuffle: Boolean = false,
)

data class PlaySource(val key: String, val title: String?)

@Singleton
class PlayerConnection @Inject constructor(
  @param:ApplicationContext private val context: Context,
  private val dataStore: DataStore<Preferences>,
  private val playerPosition: PlayerPosition,
) {
  private val scope = MainScope()
  private val _state = MutableStateFlow(PlayerState())
  val state: StateFlow<PlayerState> = _state.asStateFlow()

  @Volatile private var discontinuities = 0

  /** 前回の再生元の読み込みが、外部のファイルを開いたあとに終わっても戻さないための印 */
  @Volatile private var externalOpened = false

  private val _source = MutableStateFlow<PlaySource?>(null)
  val source: StateFlow<PlaySource?> = _source.asStateFlow()

  init {
    scope.launch {
      val prefs = dataStore.data.first()
      val key = prefs[SOURCE_KEY]
      if (_source.value == null && key != null && !externalOpened) _source.value = PlaySource(key, prefs[SOURCE_TITLE])
    }
  }

  private fun saveSource(source: PlaySource?) {
    scope.launch {
      dataStore.edit { prefs ->
        if (source == null) {
          prefs.remove(SOURCE_KEY)
          prefs.remove(SOURCE_TITLE)
        } else {
          prefs[SOURCE_KEY] = source.key
          if (source.title != null) prefs[SOURCE_TITLE] = source.title else prefs.remove(SOURCE_TITLE)
        }
      }
    }
  }

  private val _queue = MutableStateFlow(QueueState())
  val queue: StateFlow<QueueState> = _queue.asStateFlow()

  private var controller: CompletableDeferred<MediaController>? = null

  fun currentPosition(mediaId: String?): Long? = playerPosition.read(mediaId)

  fun connect() {
    if (controller != null) return
    val deferred = CompletableDeferred<MediaController>()
    controller = deferred
    scope.launch {
      try {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val c = MediaController.Builder(context, token)
          .setListener(object : MediaController.Listener {
            // 接続を捨てないと、サービスが解放されない。必要になったらつなぎ直す
            override fun onDisconnected(controller: MediaController) {
              Timber.d("再生サービスが終わったので、接続を捨てる")
              controller.release()
              if (this@PlayerConnection.controller === deferred) this@PlayerConnection.controller = null
              _state.value = PlayerState()
              _queue.value = QueueState()
            }
          })
          .buildAsync().await()
        c.addListener(object : Player.Listener {
          // onEventsより先に呼ばれるので、直後のpublishに反映される
          override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            discontinuities++
          }

          override fun onEvents(player: Player, events: Player.Events) {
            publish(player)
            if (events.containsAny(
                Player.EVENT_TIMELINE_CHANGED,
                Player.EVENT_MEDIA_ITEM_TRANSITION,
                Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
              )
            ) publishQueue(player)
          }
        })
        publish(c)
        publishQueue(c)
        deferred.complete(c)
        while (isActive && c.isConnected) {
          delay(500)
          if (c.isPlaying) publish(c)
        }
      } catch (e: Exception) {
        Timber.e(e, "再生サービスにつなげませんでした")
        controller = null
        deferred.completeExceptionally(e)
      }
    }
  }

  fun playTracks(mediaStoreIds: List<Long>, startIndex: Int, shuffle: Boolean = false, source: PlaySource? = null) = withController {
    _source.value = source
    saveSource(source)
    it.setMediaItems(mediaStoreIds.map(::mediaItemRequest), startIndex, 0L)
    if (shuffle) it.shuffleModeEnabled = true
    it.prepare()
    it.play()
  }

  fun playExternal(uri: Uri, displayName: String?, mimeType: String?) = withController {
    // 保存した前回の再生元は、前回のキューを戻すときのために残す
    externalOpened = true
    _source.value = null
    it.setMediaItem(externalMediaItem(uri, displayName, mimeType))
    it.prepare()
    it.play()
  }

  fun playNext(mediaStoreIds: List<Long>) = withController {
    if (it.mediaItemCount == 0) {
      it.setMediaItems(mediaStoreIds.map { id -> mediaItemRequest(id, queued = true) })
      it.prepare()
      return@withController
    }
    it.addMediaItems(it.currentMediaItemIndex + 1, mediaStoreIds.map { id -> mediaItemRequest(id, queued = true) })
  }

  fun addToQueue(mediaStoreIds: List<Long>) = withController {
    if (it.mediaItemCount == 0) {
      it.setMediaItems(mediaStoreIds.map { id -> mediaItemRequest(id, queued = true) })
      it.prepare()
      return@withController
    }
    var index = it.currentMediaItemIndex + 1
    while (index < it.mediaItemCount && it.getMediaItemAt(index).isQueued) index++
    it.addMediaItems(index, mediaStoreIds.map { id -> mediaItemRequest(id, queued = true) })
  }

  fun attachVideo(view: SurfaceView) = withController { it.setVideoSurfaceView(view) }

  fun detachVideo(view: SurfaceView) = withController { it.clearVideoSurfaceView(view) }

  fun togglePlayPause() = withController {
    if (it.isPlaying) it.pause() else resume(it)
  }

  fun resume() = withController { resume(it) }

  private fun resume(controller: MediaController) {
    if (controller.playbackState == Player.STATE_IDLE) controller.prepare()
    if (controller.playbackState == Player.STATE_ENDED) controller.seekToDefaultPosition()
    controller.play()
  }

  /** 通知・ロック画面・イヤホンのボタンと同じく、Media3の既定の動きにそろえる */
  fun next() = withController { it.seekToNext() }

  fun previous() = withController { it.seekToPrevious() }

  fun previousTrack() = withController { it.seekToPreviousMediaItem() }

  fun seekTo(positionMs: Long) = withController {
    it.seekTo(positionMs)
    publish(it)
  }

  fun setSpeed(speed: Float) = withController { it.setPlaybackSpeed(speed) }
  fun toggleShuffle() = withController { it.shuffleModeEnabled = !it.shuffleModeEnabled }

  fun cycleRepeat() = withController {
    it.repeatMode = when (it.repeatMode) {
      Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
      Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
      else -> Player.REPEAT_MODE_OFF
    }
  }

  data class Sleep(val until: Long? = null, val endOfTrack: Boolean = false) {
    val active: Boolean get() = until != null || endOfTrack
  }

  private val _sleep = MutableStateFlow(Sleep())
  val sleep: StateFlow<Sleep> = _sleep.asStateFlow()

  fun setSleepTimer(minutes: Int, endOfTrack: Boolean) = withController {
    it.sendCustomCommand(SleepCommand.command, SleepCommand.args(minutes, endOfTrack))
    _sleep.value = when {
      endOfTrack -> Sleep(endOfTrack = true)
      minutes > 0 -> Sleep(until = System.currentTimeMillis() + minutes * 60_000L)
      else -> Sleep()
    }
  }

  fun playAt(index: Int) = withController {
    it.seekToDefaultPosition(index)
    it.play()
  }

  suspend fun reorderUpcoming(order: List<Int>): List<Int>? {
    val c = awaitController() ?: return null
    val base = c.currentMediaItemIndex + 1
    val n = c.mediaItemCount - base
    if (order.size != n || order.sorted() != (0 until n).toList()) return null
    val working = (0 until n).toMutableList()
    order.forEachIndexed { p, original ->
      val from = working.indexOf(original)
      if (from != p) {
        c.moveMediaItem(base + from, base + p)
        working.add(p, working.removeAt(from))
      }
    }
    val inverse = IntArray(n)
    order.forEachIndexed { p, original -> inverse[original] = p }
    return inverse.toList()
  }

  suspend fun removeUpcoming(positions: Set<Int>): List<RemovedQueueItem> {
    val c = awaitController() ?: return emptyList()
    val items = _queue.value.upcoming
    val removed = positions.sorted().mapNotNull { p -> items.getOrNull(p) }.map { RemovedQueueItem(it, c.getMediaItemAt(it.index)) }
    // 後ろから消せば、位置がずれない
    removed.sortedByDescending { it.item.index }.forEach { c.removeMediaItem(it.item.index) }
    return removed
  }

  suspend fun restoreUpcoming(removed: List<RemovedQueueItem>) {
    val c = awaitController() ?: return
    removed.sortedBy { it.item.index }.forEach { r ->
      val request = if (r.mediaItem.isExternal) r.mediaItem else mediaItemRequest(r.item.mediaStoreId, r.item.queued)
      c.addMediaItem(r.item.index.coerceAtMost(c.mediaItemCount), request)
    }
  }

  /** キューが空になると開いていた画面が閉じるので、画面のスコープではなくここで待ち、消せたら元に戻す処理を渡す */
  fun clearQueue(onCleared: (undo: suspend () -> Unit) -> Unit) {
    scope.launch {
      val c = awaitController() ?: return@launch
      val source = _source.value
      if (c.sendCustomCommand(QueueCommand.clear, Bundle.EMPTY).await().resultCode != SessionResult.RESULT_SUCCESS) return@launch
      _source.value = null
      saveSource(null)
      onCleared {
        if (c.sendCustomCommand(QueueCommand.restore, Bundle.EMPTY).await().resultCode == SessionResult.RESULT_SUCCESS) {
          _source.value = source
          saveSource(source)
        }
      }
    }
  }

  private suspend fun awaitController(): MediaController? {
    connect()
    return runCatching { controller?.await() }.getOrNull()
  }

  private fun publishQueue(player: Player) {
    val index = player.currentMediaItemIndex
    fun itemAt(i: Int): QueueItem {
      val item = player.getMediaItemAt(i)
      return QueueItem(
        mediaStoreId = item.mediaId.toLongOrNull() ?: -1,
        uri = item.localConfiguration?.uri?.toString(),
        isVideo = item.localConfiguration?.mimeType?.startsWith("video/") == true,
        // 外部から開いたファイルは、タグを読んだ結果が `player.mediaMetadata` にだけ入る
        title = (item.mediaMetadata.title ?: if (i == index) player.mediaMetadata.title else null)?.toString().orEmpty(),
        artist = (item.mediaMetadata.artist ?: if (i == index) player.mediaMetadata.artist else null)?.toString(),
        queued = item.isQueued,
        index = i,
      )
    }
    val count = player.mediaItemCount
    val upcomingIndices = if (player.shuffleModeEnabled && count > 0) {
      val timeline = player.currentTimeline
      generateSequence(timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, true).takeIf { it != C.INDEX_UNSET }) {
        timeline.getNextWindowIndex(it, Player.REPEAT_MODE_OFF, true).takeIf { n -> n != C.INDEX_UNSET }
      }.toList()
    } else {
      ((index + 1) until count).toList()
    }
    _queue.value = QueueState(
      current = if (count > 0) itemAt(index) else null,
      currentIndex = index,
      upcoming = upcomingIndices.map(::itemAt),
      shuffle = player.shuffleModeEnabled,
    )
  }

  private fun withController(block: (MediaController) -> Unit) {
    connect()
    val deferred = controller ?: return
    scope.launch {
      runCatching { deferred.await() }.onSuccess(block)
    }
  }

  private fun publish(player: Player) {
    val sleep = _sleep.value
    if (sleep.until != null && System.currentTimeMillis() >= sleep.until) _sleep.value = Sleep()
    if (sleep.endOfTrack && !player.playWhenReady) _sleep.value = Sleep()
    val metadata = player.mediaMetadata
    _state.value = PlayerState(
      connected = true,
      mediaStoreId = player.currentMediaItem?.mediaId?.toLongOrNull(),
      mediaId = player.currentMediaItem?.mediaId,
      uri = player.currentMediaItem?.localConfiguration?.uri?.toString(),
      title = metadata.title?.toString(),
      artist = metadata.artist?.toString(),
      album = metadata.albumTitle?.toString(),
      artworkData = metadata.artworkData,
      isPlaying = player.isPlaying,
      showPause = player.playWhenReady &&
        player.playbackState != Player.STATE_IDLE &&
        player.playbackState != Player.STATE_ENDED &&
        player.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE,
      positionMs = player.currentPosition,
      positionAt = SystemClock.elapsedRealtime(),
      // 曲が変わった直後は `player.duration` だけが題名より先に次の項目のものになるので、題名と同時に届くライブラリの長さを優先する
      durationMs = settledDuration(player.duration.takeIf { it != C.TIME_UNSET && it > 0 }, metadata.durationMs),
      shuffle = player.shuffleModeEnabled,
      repeatMode = player.repeatMode,
      hasNext = player.hasNextMediaItem(),
      hasPrevious = player.hasPreviousMediaItem(),
      speed = player.playbackParameters.speed,
      discontinuity = discontinuities,
      isVideo = player.currentMediaItem?.localConfiguration?.mimeType?.startsWith("video/") == true,
      videoAspect = player.videoSize.let { if (it.width > 0 && it.height > 0) it.width * it.pixelWidthHeightRatio / it.height else 0f },
    )
  }
}

private val SOURCE_KEY = stringPreferencesKey("play_source_key")
private val SOURCE_TITLE = stringPreferencesKey("play_source_title")

internal fun settledDuration(live: Long?, library: Long?): Long =
  library?.takeIf { it > 0 } ?: live ?: 0
