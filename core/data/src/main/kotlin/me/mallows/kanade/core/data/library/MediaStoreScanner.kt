package me.mallows.kanade.core.data.library

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.storage.StorageManager
import android.provider.MediaStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import timber.log.Timber
import me.mallows.kanade.core.data.db.MEDIA_TYPE_VIDEO
import me.mallows.kanade.core.data.db.TrackEntity
import me.mallows.kanade.core.domain.folder.ScanFolder
import me.mallows.kanade.core.domain.folder.StoragePaths
import me.mallows.kanade.core.domain.folder.likePrefix
import me.mallows.kanade.core.domain.folder.normalize

/**
 * API 28以下には `RELATIVE_PATH`・`VOLUME_NAME` がないので、絶対パス (`DATA`) で絞り、ボリューム名と相対パスを作る ([StoragePaths])。
 * ボリューム名はどの版でもAPI 29以上の `VOLUME_NAME` と同じ形なので、OSを上げても設定とDBはそのまま使える。
 */
class MediaStoreScanner @Inject constructor(
  @param:ApplicationContext private val context: Context,
  private val storage: StorageVolumes,
) {
  private val audioCollection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
  private val videoCollection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI

  fun volumes(): Set<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) MediaStore.getExternalVolumeNames(context)
    else storage.list().map { it.name }.toSet()

  fun volumeLabels(): Map<String, String> {
    val manager = context.getSystemService(StorageManager::class.java) ?: return emptyMap()
    return manager.storageVolumes.mapNotNull { v ->
      val name = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> v.mediaStoreVolumeName
        v.isPrimary -> ScanFolder.PRIMARY
        else -> v.uuid?.lowercase()
      } ?: return@mapNotNull null
      name to v.getDescription(context)
    }.toMap()
  }

  fun canReadVideo(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
      context.checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED

  /** Recordings/など、印の付かない場所の曲も読めるよう、IS_MUSICでは絞らない */
  fun scan(folders: List<ScanFolder>): List<TrackEntity> {
    val tracks = mutableListOf<TrackEntity>()
    val modern = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    val volumes = if (modern) emptyList() else storage.list()
    val genres = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) null else genresByTrack()
    queryInFolders(audioCollection, projection(), folders, volumes) { c -> c.toTrack(volumes, genres)?.let(tracks::add) }
    if (canReadVideo()) {
      runCatching {
        queryInFolders(videoCollection, videoProjection(), folders, volumes) { c -> c.toVideo(volumes)?.let(tracks::add) }
      }.onFailure { Timber.w(it, "動画を読めませんでした") }
    }
    return tracks.distinctBy { it.mediaStoreId }
  }

  private fun queryInFolders(
    collection: Uri,
    projection: Array<String>,
    folders: List<ScanFolder>,
    volumes: List<StorageVolumes.Volume>,
    onRow: (Cursor) -> Unit,
  ) {
    val modern = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    // 古いSQLiteの変数の上限 (999) を超えないよう、1回の問い合わせのフォルダ数を抑える
    for (chunk in normalize(folders).chunked(FOLDERS_PER_QUERY)) {
      val selection: String
      val args: Array<String>
      if (modern) {
        selection = buildString {
          append("(")
          chunk.indices.forEach { i ->
            if (i > 0) append(" OR ")
            append("(").append(MediaStore.Audio.Media.VOLUME_NAME).append(" = ? AND ")
            append(MediaStore.Audio.Media.RELATIVE_PATH).append(" LIKE ? ESCAPE '\\')")
          }
          append(")")
        }
        args = chunk.flatMap { listOf(it.volume, likePrefix(it.relativePath)) }.toTypedArray()
      } else {
        val prefixes = chunk.mapNotNull { f ->
          volumes.firstOrNull { it.name.equals(f.volume, ignoreCase = true) }?.let { StoragePaths.likePrefix(it.root, f.relativePath) }
        }
        if (prefixes.isEmpty()) continue
        selection = prefixes.joinToString(" OR ", "(", ")") { "$DATA LIKE ? ESCAPE '\\'" }
        args = prefixes.toTypedArray()
      }
      context.contentResolver.query(collection, projection, selection, args, null)?.use { c ->
        while (c.moveToNext()) onRow(c)
      }
    }
  }

  fun existingIds(): Set<Long> {
    val ids = HashSet<Long>()
    for (collection in readableCollections()) {
      context.contentResolver.query(collection, arrayOf(MediaStore.Audio.Media._ID), null, null, null)?.use { c ->
        val i = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
        while (c.moveToNext()) ids += c.getLong(i)
      }
    }
    return ids
  }

  private fun readableCollections(): List<Uri> =
    if (canReadVideo()) listOf(audioCollection, videoCollection) else listOf(audioCollection)

  fun folderCounts(): List<Triple<String, String, Int>> {
    val counts = HashMap<Pair<String, String>, Int>()
    val modern = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    val volumes = if (modern) emptyList() else storage.list()
    for (collection in readableCollections()) {
      if (modern) {
        context.contentResolver.query(
          collection,
          arrayOf(MediaStore.Audio.Media.VOLUME_NAME, MediaStore.Audio.Media.RELATIVE_PATH),
          null, null, null,
        )?.use { c ->
          while (c.moveToNext()) {
            val volume = c.string(MediaStore.Audio.Media.VOLUME_NAME) ?: continue
            val path = ScanFolder.dir(c.string(MediaStore.Audio.Media.RELATIVE_PATH).orEmpty())
            val key = volume to path
            counts[key] = (counts[key] ?: 0) + 1
          }
        }
      } else {
        context.contentResolver.query(collection, arrayOf(DATA), null, null, null)?.use { c ->
          while (c.moveToNext()) {
            val (volume, path) = c.string(DATA)?.let { locate(volumes, it) } ?: continue
            val key = volume to path
            counts[key] = (counts[key] ?: 0) + 1
          }
        }
      }
    }
    return counts.map { (k, n) -> Triple(k.first, k.second, n) }
  }

  private fun locate(volumes: List<StorageVolumes.Volume>, absolutePath: String): Pair<String, String>? {
    val located = StoragePaths.relativePathOf(volumes.map { it.root }, absolutePath) ?: return null
    val volume = volumes.first { it.root.trimEnd('/').equals(located.root, ignoreCase = true) }
    return volume.name to located.relativePath
  }

  private fun genresByTrack(): Map<Long, String> {
    val result = HashMap<Long, String>()
    val resolver = context.contentResolver
    resolver.query(
      MediaStore.Audio.Genres.EXTERNAL_CONTENT_URI,
      arrayOf(MediaStore.Audio.Genres._ID, MediaStore.Audio.Genres.NAME), null, null, null,
    )?.use { genres ->
      while (genres.moveToNext()) {
        val name = genres.getString(1)?.takeUnless { it.isBlank() } ?: continue
        val members = MediaStore.Audio.Genres.Members.getContentUri("external", genres.getLong(0))
        resolver.query(members, arrayOf(MediaStore.Audio.Media._ID), null, null, null)?.use { c ->
          while (c.moveToNext()) {
            result.putIfAbsent(c.getLong(0), name)
          }
        }
      }
    }
    return result
  }

  private fun Cursor.toTrack(volumes: List<StorageVolumes.Volume>, genres: Map<Long, String>?): TrackEntity? {
    val id = long(MediaStore.Audio.Media._ID) ?: return null
    val number = TrackNumber.fromMediaStore(int(MediaStore.Audio.Media.TRACK))
    val modern = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    val located = if (modern) null else string(DATA)?.let { locate(volumes, it) }
    return TrackEntity(
      mediaStoreId = id,
      uri = ContentUris.withAppendedId(audioCollection, id).toString(),
      title = string(MediaStore.Audio.Media.TITLE)
        ?: string(MediaStore.Audio.Media.DISPLAY_NAME)
        ?: id.toString(),
      artist = string(MediaStore.Audio.Media.ARTIST).orUnknownNull(),
      albumArtist = string(ALBUM_ARTIST).orUnknownNull(),
      album = string(MediaStore.Audio.Media.ALBUM).orUnknownNull(),
      albumId = long(MediaStore.Audio.Media.ALBUM_ID),
      year = int(MediaStore.Audio.Media.YEAR)?.takeIf { it > 0 },
      trackNo = number.track,
      discNo = number.disc,
      durationMs = long(MediaStore.Audio.Media.DURATION) ?: 0,
      mime = string(MediaStore.Audio.Media.MIME_TYPE),
      dateAdded = long(MediaStore.Audio.Media.DATE_ADDED) ?: 0,
      dateModified = long(MediaStore.Audio.Media.DATE_MODIFIED) ?: 0,
      relativePath = if (modern) string(MediaStore.Audio.Media.RELATIVE_PATH) else located?.second,
      genre = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) string(MediaStore.Audio.Media.GENRE).orUnknownNull() else genres?.get(id),
      volume = if (modern) string(MediaStore.Audio.Media.VOLUME_NAME) else located?.first,
    )
  }

  private fun Cursor.toVideo(volumes: List<StorageVolumes.Volume>): TrackEntity? {
    val id = long(MediaStore.Video.Media._ID) ?: return null
    val modern = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    val located = if (modern) null else string(DATA)?.let { locate(volumes, it) }
    return TrackEntity(
      mediaStoreId = id,
      uri = ContentUris.withAppendedId(videoCollection, id).toString(),
      title = string(MediaStore.Video.Media.TITLE)
        ?: string(MediaStore.Video.Media.DISPLAY_NAME)
        ?: id.toString(),
      artist = string(MediaStore.Video.Media.ARTIST).orUnknownNull(),
      albumArtist = string(ALBUM_ARTIST).orUnknownNull(),
      album = videoAlbum(string(MediaStore.Video.Media.ALBUM).orUnknownNull(), string(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)),
      albumId = null,
      year = int(YEAR)?.takeIf { it > 0 },
      trackNo = null,
      discNo = null,
      durationMs = long(MediaStore.Video.Media.DURATION) ?: 0,
      mime = string(MediaStore.Video.Media.MIME_TYPE),
      dateAdded = long(MediaStore.Video.Media.DATE_ADDED) ?: 0,
      dateModified = long(MediaStore.Video.Media.DATE_MODIFIED) ?: 0,
      relativePath = if (modern) string(MediaStore.Video.Media.RELATIVE_PATH) else located?.second,
      genre = string(GENRE).orUnknownNull(),
      volume = if (modern) string(MediaStore.Video.Media.VOLUME_NAME) else located?.first,
      mediaType = MEDIA_TYPE_VIDEO,
    )
  }

  /**
   * `album_artist`・`genre`・`year`・`relative_path`・`volume_name` は、OSによっては動画の列にない。
   * 無い列を問い合わせると問い合わせごと失敗するため、端末が持っている列だけを読む。
   */
  private fun videoProjection(): Array<String> {
    val available = context.contentResolver.query(
      videoCollection, null, "${MediaStore.Video.Media._ID} = ?", arrayOf("-1"), null,
    )?.use { it.columnNames.toSet() }.orEmpty()
    return VIDEO_COLUMNS.filter { it == MediaStore.Video.Media._ID || it in available }.toTypedArray()
  }

  private fun Cursor.index(column: String) = getColumnIndex(column).takeIf { it >= 0 && !isNull(it) }
  private fun Cursor.string(column: String) = index(column)?.let(::getString)
  private fun Cursor.long(column: String) = index(column)?.let(::getLong)
  private fun Cursor.int(column: String) = index(column)?.let(::getInt)

  private fun String?.orUnknownNull(): String? = this?.takeUnless { it.isBlank() || it == MediaStore.UNKNOWN_STRING }

  private fun projection(): Array<String> = buildList {
    addAll(BASE_PROJECTION)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      add(MediaStore.Audio.Media.RELATIVE_PATH)
      add(MediaStore.Audio.Media.VOLUME_NAME)
    } else {
      add(DATA)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) add(MediaStore.Audio.Media.GENRE)
  }.toTypedArray()
}

private const val FOLDERS_PER_QUERY = 400

/** 定数の `ALBUM_ARTIST` はAPI 30以上だが、列はAPI 29以下にも同じ名前である (Android 9のエミュレーターで確認) */
private const val ALBUM_ARTIST = "album_artist"

/** API 29で非推奨だが、API 28以下ではこれでしか場所が分からない */
@Suppress("DEPRECATION")
private val DATA = MediaStore.Audio.Media.DATA

/** 動画ではOSによって無い列 (名前は音声と同じ) */
private const val YEAR = "year"
private const val GENRE = "genre"

private val VIDEO_COLUMNS = listOf(
  MediaStore.Video.Media._ID,
  MediaStore.Video.Media.TITLE,
  MediaStore.Video.Media.ARTIST,
  ALBUM_ARTIST,
  MediaStore.Video.Media.ALBUM,
  YEAR,
  GENRE,
  MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
  MediaStore.Video.Media.DURATION,
  MediaStore.Video.Media.MIME_TYPE,
  MediaStore.Video.Media.DISPLAY_NAME,
  MediaStore.Video.Media.DATE_ADDED,
  MediaStore.Video.Media.DATE_MODIFIED,
  MediaStore.Video.Media.RELATIVE_PATH,
  MediaStore.Video.Media.VOLUME_NAME,
  DATA,
)

private val BASE_PROJECTION = listOf(
  MediaStore.Audio.Media._ID,
  MediaStore.Audio.Media.TITLE,
  MediaStore.Audio.Media.ARTIST,
  ALBUM_ARTIST,
  MediaStore.Audio.Media.ALBUM,
  MediaStore.Audio.Media.ALBUM_ID,
  MediaStore.Audio.Media.YEAR,
  MediaStore.Audio.Media.TRACK,
  MediaStore.Audio.Media.DURATION,
  MediaStore.Audio.Media.MIME_TYPE,
  MediaStore.Audio.Media.DISPLAY_NAME,
  MediaStore.Audio.Media.DATE_ADDED,
  MediaStore.Audio.Media.DATE_MODIFIED,
)
