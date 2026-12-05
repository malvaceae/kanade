package me.mallows.kanade.core.data.library

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import me.mallows.kanade.core.data.db.AlbumSummary
import me.mallows.kanade.core.data.db.GroupSummary
import me.mallows.kanade.core.data.db.PlayStatsDao
import me.mallows.kanade.core.data.db.PlaylistDao
import me.mallows.kanade.core.data.db.TrackDao
import me.mallows.kanade.core.data.db.KanadeDatabase
import me.mallows.kanade.core.data.db.SyncResult
import me.mallows.kanade.core.data.db.TrackEntity
import me.mallows.kanade.core.data.settings.SettingsRepository
import me.mallows.kanade.core.domain.folder.ScanFolder
import me.mallows.kanade.core.domain.text.TextSearch
import timber.log.Timber

enum class GroupKind {
  ALBUM, ARTIST, FOLDER, GENRE,
  RECENTLY_ADDED, RECENTLY_PLAYED, MOST_PLAYED,
}

@Singleton
class LibraryRepository @Inject constructor(
  private val db: KanadeDatabase,
  private val trackDao: TrackDao,
  private val playlistDao: PlaylistDao,
  private val playStatsDao: PlayStatsDao,
  private val scanner: MediaStoreScanner,
  private val settings: SettingsRepository,
) {
  private val scanLock = Mutex()
  private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

  /** スキャンの途中で画面を離れても読み直しを最後まで行うよう、画面のスコープとは別に走らせる */
  fun launchInBackground(block: suspend () -> Unit) {
    appScope.launch { block() }
  }
  private val _scanning = MutableStateFlow(false)
  val scanning: StateFlow<Boolean> = _scanning.asStateFlow()
  private val _scanResults = MutableSharedFlow<SyncResult>(extraBufferCapacity = 1)
  val scanResults: SharedFlow<SyncResult> = _scanResults.asSharedFlow()

  val tracks: Flow<List<TrackEntity>> = trackDao.observeAll()
  val albums: Flow<List<AlbumSummary>> = trackDao.observeAlbums()

  fun groups(kind: GroupKind): Flow<List<GroupSummary>> = when (kind) {
    GroupKind.ARTIST -> trackDao.observeArtists()
    GroupKind.FOLDER -> trackDao.observeFolders()
    GroupKind.GENRE -> trackDao.observeGenres()
    GroupKind.ALBUM -> error("アルバムは albums を使う")
    GroupKind.RECENTLY_ADDED, GroupKind.RECENTLY_PLAYED, GroupKind.MOST_PLAYED -> error("自動のリストは groupTracks を使う")
  }

  fun albumTracks(albumId: Long?): Flow<List<TrackEntity>> = trackDao.observeAlbumTracks(albumId)

  fun artistAlbums(name: String?): Flow<List<AlbumSummary>> = trackDao.observeArtistAlbums(name)

  fun groupTracks(kind: GroupKind, name: String?): Flow<List<TrackEntity>> = when (kind) {
    GroupKind.ARTIST -> trackDao.observeArtistTracks(name)
    GroupKind.FOLDER -> {
      // nameは「ボリューム名:フォルダ」 (observeFoldersで作る)
      val key = name.orEmpty()
      trackDao.observeFolderTracks(key.substringBefore(':'), key.substringAfter(':'))
    }
    GroupKind.GENRE -> trackDao.observeGenreTracks(name)
    GroupKind.ALBUM -> trackDao.observeAlbumTracks(name?.toLongOrNull())
    GroupKind.RECENTLY_ADDED -> trackDao.observeRecentlyAdded(SMART_LIMIT)
    GroupKind.RECENTLY_PLAYED -> playStatsDao.observeRecentlyPlayed(SMART_LIMIT)
    GroupKind.MOST_PLAYED -> playStatsDao.observeMostPlayed(SMART_LIMIT)
  }

  private val searchIndex: Flow<TextSearch<TrackEntity>> = tracks
    .map { list -> TextSearch(list, { it.title }, { listOf(it.artist, it.albumArtist, it.album) }) }
    .flowOn(Dispatchers.Default)
    .shareIn(appScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

  fun search(query: String): Flow<List<TrackEntity>> =
    searchIndex.map { it.find(query, SEARCH_LIMIT) }.flowOn(Dispatchers.Default)

  suspend fun tracksByIds(ids: List<Long>): List<TrackEntity> {
    val byId = trackDao.getByIds(ids).associateBy { it.id }
    return ids.mapNotNull(byId::get)
  }

  suspend fun scanFolders(): List<ScanFolder> =
    settings.scanFolders.first() ?: ScanFolder.defaults(withContext(Dispatchers.IO) { scanner.volumes() })

  /** 音楽ファイルの読み取り権限が必要 */
  suspend fun rescan(): SyncResult = scanLock.withLock {
    _scanning.value = true
    try {
      val folders = scanFolders()
      val result = withContext(Dispatchers.IO) {
        // MediaStoreの問い合わせはトランザクションの外で行い、DBへの書き込みだけをまとめる
        val included = scanner.scan(folders)
        // 動画を読む権限がないときは、消えたのではなく読めないだけなので、消さずに残す
        val existing = if (scanner.canReadVideo()) scanner.existingIds() else scanner.existingIds() + trackDao.videoIds()
        db.withTransaction {
          trackDao.sync(included, existing).also { playlistDao.deleteOrphans() }
        }
      }
      settings.setInitialScanDone()
      Timber.d("ライブラリを更新: 対象 %d曲、対象外 %d曲、削除 %d曲", result.included, result.excluded, result.deleted)
      _scanResults.tryEmit(result)
      result
    } finally {
      _scanning.value = false
    }
  }

  suspend fun rescanIfFirstTime() {
    if (!settings.initialScanDone.first()) rescan()
  }

  suspend fun setScanFolders(folders: List<ScanFolder>) {
    settings.setScanFolders(folders)
    rescan()
  }


  suspend fun trackCounts(folders: List<ScanFolder>): Map<ScanFolder, Int> = withContext(Dispatchers.IO) {
    val counts = scanner.folderCounts()
    folders.associateWith { f -> counts.filter { (volume, path, _) -> f.contains(volume, path) }.sumOf { it.third } }
  }


  fun volumeLabels(): Map<String, String> = scanner.volumeLabels()

  val excludedIds: Flow<Set<Long>> = trackDao.observeExcludedIds().map { it.toSet() }

}

private const val SMART_LIMIT = 100
private const val SEARCH_LIMIT = 500
