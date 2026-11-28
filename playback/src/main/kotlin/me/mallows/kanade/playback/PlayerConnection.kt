package me.mallows.kanade.playback

import android.net.Uri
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

/** 画面に見せる再生状態 */
data class PlayerState(
  val connected: Boolean = false,
  /** 再生中の曲のMediaStore ID。ライブラリの曲でなければ (外部のアプリから開いたファイルなど) null */
  val mediaStoreId: Long? = null,
  /** 再生中の項目の識別子。ライブラリの曲はMediaStore IDの文字列、外部のファイルは「ext:」から始まる */
  val mediaId: String? = null,
  /** 再生中のファイルのURI。絵や曲の情報を読むのに使う */
  val uri: String? = null,
  val title: String? = null,
  val artist: String? = null,
  val album: String? = null,
  /** 曲に埋め込まれた画像 */
  val artworkData: ByteArray? = null,
  val isPlaying: Boolean = false,
  /**
   * 一時停止ボタンを出すか (再生しようとしているか)。シークや曲の切り替えの直後の読み込み中は音が止まるが、
   * そこで再生ボタンに変わらないよう、ボタンの表示にはこちらを使う (Media3の標準の画面と同じ決め方)
   */
  val showPause: Boolean = false,
  val positionMs: Long = 0,
  /** [positionMs]を読んだ時刻 (SystemClock.elapsedRealtime)。画面ではここから再生位置を進めて表示する */
  val positionAt: Long = 0,
  val durationMs: Long = 0,
  val shuffle: Boolean = false,
  val repeatMode: Int = Player.REPEAT_MODE_OFF,
  val hasNext: Boolean = false,
  val hasPrevious: Boolean = false,
  /** 再生速度 (1が等速) */
  val speed: Float = 1f,
  /**
   * 再生位置が飛んだ回数 (シーク・曲の切り替え・1曲リピートの巻き戻しなど)。画面は、これが変わらない間は、再生位置を戻さない
   * (連続して再生しているあいだの実際の位置は戻らない。戻って見えるのは、位置の見積もりが、更新で直される瞬間)
   */
  val discontinuity: Int = 0,
  /** 再生中の項目が動画か (映像を出す) */
  val isVideo: Boolean = false,
  /** 映像の縦横比 (横 / 縦、画素の縦横比を含む)。まだ分からなければ0 */
  val videoAspect: Float = 0f,
) {
  val hasMedia: Boolean get() = mediaId != null

  /** 外部のアプリから開いたファイル (ライブラリの曲ではない) を再生中か */
  val isExternal: Boolean get() = mediaId?.startsWith(EXTERNAL_ID_PREFIX) == true
}

/** キューの1曲 */
data class QueueItem(
  /** ライブラリの曲のMediaStore ID。外部のファイルは-1 */
  val mediaStoreId: Long,
  /** ファイルのURI (絵を読むのに使う) */
  val uri: String? = null,
  /** 動画か */
  val isVideo: Boolean = false,
  val title: String,
  val artist: String?,
  /** 「次に再生」「キューに追加」で入れた曲 */
  val queued: Boolean,
  /** プレイヤー上の位置 (シャッフル中は表示の順と違う) */
  val index: Int = -1,
)

/**
 * [PlayerConnection.removeUpcoming] で外した1曲。元に戻すために、画面に出している内容 ([item]) に加えて、
 * プレイヤー上の項目 ([mediaItem]) も持つ。外部のアプリから開いたファイルは、IDから作り直せない (URIが要る) ため
 */
class RemovedQueueItem internal constructor(internal val item: QueueItem, internal val mediaItem: MediaItem)

/** 再生キュー。[upcoming]は今の曲の後ろに並んでいる曲 (プレイヤー上の並び順) */
data class QueueState(
  val current: QueueItem? = null,
  val currentIndex: Int = 0,
  val upcoming: List<QueueItem> = emptyList(),
  val shuffle: Boolean = false,
)

/**
 * 再生元の一覧。[key] で一覧を見分け (「再生中」の表示はこの一覧の中だけに出す)、[title] はプレイヤー画面の上部に出す。
 * 例: key = "tracks" (すべての曲)、"group:ALBUM:12" (アルバム)、"playlist:3" (プレイリスト)
 */
data class PlaySource(val key: String, val title: String?)

/** 画面から再生サービスを操作する窓口。MediaController経由で通知やBluetoothと同じ経路を使う */
@Singleton
class PlayerConnection @Inject constructor(
  @param:ApplicationContext private val context: Context,
  private val dataStore: DataStore<Preferences>,
  private val playerPosition: PlayerPosition,
) {
  private val scope = MainScope()
  private val _state = MutableStateFlow(PlayerState())
  val state: StateFlow<PlayerState> = _state.asStateFlow()

  /** 再生位置が飛んだ回数 ([PlayerState.discontinuity]) */
  @Volatile private var discontinuities = 0

  /** 外部のアプリから開いたファイルを再生した (前回の再生元を読み込んだ後で戻さないための印) */
  @Volatile private var externalOpened = false

  private val _source = MutableStateFlow<PlaySource?>(null)
  /** 今の再生キューを、どの一覧から再生したか。保存しておき、アプリを開き直しても戻す。分からなければnull */
  val source: StateFlow<PlaySource?> = _source.asStateFlow()

  init {
    // 前回の再生元を読む (再生キューも前回のものが戻るため、組み合わせが合う)
    scope.launch {
      val prefs = dataStore.data.first()
      val key = prefs[SOURCE_KEY]
      // 外部のファイルを開いた直後は、前回の再生元 (一覧) の名前を出さない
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

  /**
   * [mediaId]の項目の、今の再生位置 (サービスの実際のプレイヤーの位置)。画面の描画ごとに読んでも軽い。
   * 曲が切り替わる途中などで読めないときはnull (呼び出し側は、届いた状態の位置を使う)
   */
  fun currentPosition(mediaId: String?): Long? = playerPosition.read(mediaId)

  /** 再生サービスにつなぐ。何度呼んでもよい */
  fun connect() {
    if (controller != null) return
    val deferred = CompletableDeferred<MediaController>()
    controller = deferred
    scope.launch {
      try {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val c = MediaController.Builder(context, token)
          .setListener(object : MediaController.Listener {
            // サービスが終わった (停止中に通知を払って消された、履歴から消された、など)。接続を捨てて、サービスを解放させる。
            // 次に再生などが必要になったら、つなぎ直す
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
        // 再生位置の表示を進める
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

  /** [mediaStoreIds]を再生順に並べ、[startIndex]の曲から再生する */
  /** [shuffle] ならシャッフルをオンにする (並びはそのまま。解除すれば元の順に戻る) */
  fun playTracks(mediaStoreIds: List<Long>, startIndex: Int, shuffle: Boolean = false, source: PlaySource? = null) = withController {
    _source.value = source
    saveSource(source)
    it.setMediaItems(mediaStoreIds.map(::mediaItemRequest), startIndex, 0L)
    if (shuffle) it.shuffleModeEnabled = true
    it.prepare()
    it.play()
  }

  /**
   * 外部のアプリから渡された音声ファイルを、そのファイルだけの再生キューにして再生する。
   * ライブラリには入れず、再生キューの保存 (前回のキューの復元用) も上書きしない ([PlaybackPersistence])
   */
  fun playExternal(uri: Uri, displayName: String?, mimeType: String?) = withController {
    // 再生元は、メモリ上だけで外す (保存した前回の再生元は、前回のキューを戻すために残す)
    externalOpened = true
    _source.value = null
    it.setMediaItem(externalMediaItem(uri, displayName, mimeType))
    it.prepare()
    it.play()
  }

  /** 今の曲の直後に入れる */
  fun playNext(mediaStoreIds: List<Long>) = withController {
    if (it.mediaItemCount == 0) {
      it.setMediaItems(mediaStoreIds.map { id -> mediaItemRequest(id, queued = true) })
      it.prepare()
      return@withController
    }
    it.addMediaItems(it.currentMediaItemIndex + 1, mediaStoreIds.map { id -> mediaItemRequest(id, queued = true) })
  }

  /** 「次に再生」「キューに追加」で入れた曲の後ろに入れる */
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

  /** 映像の出力先を[view]にする。画面から外れるとき ([detachVideo]) まで、映像はここに出る */
  fun attachVideo(view: SurfaceView) = withController { it.setVideoSurfaceView(view) }

  /** 映像の出力先が[view]なら外す。別の画面が引き継いだ後に外さないよう、[view]を指定する */
  fun detachVideo(view: SurfaceView) = withController { it.clearVideoSurfaceView(view) }

  fun togglePlayPause() = withController {
    if (it.isPlaying) {
      it.pause()
    } else {
      if (it.playbackState == Player.STATE_IDLE) it.prepare()
      if (it.playbackState == Player.STATE_ENDED) it.seekToDefaultPosition()
      it.play()
    }
  }

  /**
   * 次の曲へ。通知・ロック画面・イヤホンのボタンと同じく、Media3の既定の動きにそろえる
   * (リピートなしで最後の曲なら何もしない。そのときプレイヤー画面の「次へ」は押せない見た目にする)
   */
  fun next() = withController { it.seekToNext() }

  /** 再生位置が3秒を過ぎていれば曲の頭に、そうでなければ前の曲に戻る (最初の曲なら曲の頭に戻る) */
  fun previous() = withController { it.seekToPrevious() }

  /** 前の曲そのものへ移る (アートワークのスワイプ用。再生位置に関係なく前の曲にする) */
  fun previousTrack() = withController { it.seekToPreviousMediaItem() }

  fun seekTo(positionMs: Long) = withController {
    it.seekTo(positionMs)
    publish(it)
  }

  fun setSpeed(speed: Float) = withController { it.setPlaybackSpeed(speed) }
  fun toggleShuffle() = withController { it.shuffleModeEnabled = !it.shuffleModeEnabled }

  /** オフ → 全曲 → 1曲 → オフ */
  fun cycleRepeat() = withController {
    it.repeatMode = when (it.repeatMode) {
      Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
      Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
      else -> Player.REPEAT_MODE_OFF
    }
  }

  /** スリープタイマーの状態。[until]は止まる時刻 (ミリ秒)、[endOfTrack]は曲の終わりで止める指定 */
  data class Sleep(val until: Long? = null, val endOfTrack: Boolean = false) {
    val active: Boolean get() = until != null || endOfTrack
  }

  private val _sleep = MutableStateFlow(Sleep())
  val sleep: StateFlow<Sleep> = _sleep.asStateFlow()

  /** [minutes]分後に止める。[endOfTrack]なら今の曲の終わりで止める。両方なしなら解除 */
  fun setSleepTimer(minutes: Int, endOfTrack: Boolean) = withController {
    it.sendCustomCommand(SleepCommand.command, SleepCommand.args(minutes, endOfTrack))
    _sleep.value = when {
      endOfTrack -> Sleep(endOfTrack = true)
      minutes > 0 -> Sleep(until = System.currentTimeMillis() + minutes * 60_000L)
      else -> Sleep()
    }
  }

  /** キューの[index]番目 (プレイヤー上の位置) から再生する */
  fun playAt(index: Int) = withController {
    it.seekToDefaultPosition(index)
    it.play()
  }

  /**
   * 今の曲の後ろの曲を[order]の並びにする。[order]は今の並びでの位置 (0始まり) を並べたもの。
   * 元に戻すための並びを返す。
   */
  suspend fun reorderUpcoming(order: List<Int>): List<Int>? {
    val c = awaitController() ?: return null
    val base = c.currentMediaItemIndex + 1
    val n = c.mediaItemCount - base
    if (order.size != n || order.sorted() != (0 until n).toList()) return null
    // working[p] = 位置pに今ある曲の、元の位置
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

  /** 今の曲の後ろの曲のうち、[positions] (0始まり) の曲を外す。元に戻すための内容を返す */
  suspend fun removeUpcoming(positions: Set<Int>): List<RemovedQueueItem> {
    val c = awaitController() ?: return emptyList()
    val items = _queue.value.upcoming
    // 外す前に、プレイヤー上の項目も控える
    val removed = positions.sorted().mapNotNull { p -> items.getOrNull(p) }.map { RemovedQueueItem(it, c.getMediaItemAt(it.index)) }
    // プレイヤー上の位置の後ろから消すと、位置がずれない
    removed.sortedByDescending { it.item.index }.forEach { c.removeMediaItem(it.item.index) }
    return removed
  }

  /** [removeUpcoming]で外した曲を元の位置に戻す */
  suspend fun restoreUpcoming(removed: List<RemovedQueueItem>) {
    val c = awaitController() ?: return
    // 前から元の位置に入れ直す。ライブラリの曲はIDから、外部のファイルは (IDがないので) 外した項目そのものから入れる
    removed.sortedBy { it.item.index }.forEach { r ->
      val request = if (r.mediaItem.isExternal) r.mediaItem else mediaItemRequest(r.item.mediaStoreId, r.item.queued)
      c.addMediaItem(r.item.index.coerceAtMost(c.mediaItemCount), request)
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
        // 外部から開いたファイルは、タグを読んだ結果が今の曲の情報 (player.mediaMetadata) にだけ入る
        title = (item.mediaMetadata.title ?: if (i == index) player.mediaMetadata.title else null)?.toString().orEmpty(),
        artist = (item.mediaMetadata.artist ?: if (i == index) player.mediaMetadata.artist else null)?.toString(),
        queued = item.isQueued,
        index = i,
      )
    }
    val count = player.mediaItemCount
    // シャッフル中は、実際に流れる順 (シャッフルの順) で並べる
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
    // スリープタイマーで止まった後は表示を消す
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
      // 曲が変わった直後は、プレイヤーの長さ (player.duration) だけが、題名より先に次の項目のものになる。
      // 題名と同じ時点で届くライブラリの長さを使い、ライブラリに長さがない項目だけ、プレイヤーの長さを使う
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

/** 表示する曲の長さ。[library]は題名と同時に届くライブラリの長さ、[live]はプレイヤーの長さ。ライブラリの長さがなければ[live] */
internal fun settledDuration(live: Long?, library: Long?): Long =
  library?.takeIf { it > 0 } ?: live ?: 0
