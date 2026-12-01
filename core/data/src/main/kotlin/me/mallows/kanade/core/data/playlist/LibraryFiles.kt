package me.mallows.kanade.core.data.playlist

import android.content.Context
import android.os.Build
import android.os.storage.StorageManager
import android.provider.MediaStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import me.mallows.kanade.core.data.library.StorageVolumes
import me.mallows.kanade.core.domain.folder.StoragePaths

@Singleton
class LibraryFiles @Inject constructor(
  @param:ApplicationContext private val context: Context,
  private val storage: StorageVolumes,
) {

  fun list(ids: List<Long>? = null): List<Pair<Long, String>> {
    if (ids != null && ids.isEmpty()) return emptyList()
    val modern = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    val roots = if (modern) emptyList() else storage.list().map { it.root }
    val projection = arrayOf(
      MediaStore.Audio.Media._ID,
      if (modern) MediaStore.Audio.Media.RELATIVE_PATH else DATA,
      MediaStore.Audio.Media.DISPLAY_NAME,
    )
    val selection = ids?.let { "${MediaStore.Audio.Media._ID} IN (${it.joinToString(",")})" }
    val result = mutableListOf<Pair<Long, String>>()
    context.contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, projection, selection, null, null)?.use { c ->
      while (c.moveToNext()) {
        val name = c.getString(2) ?: continue
        val folder = if (modern) c.getString(1).orEmpty()
        else c.getString(1)?.let { StoragePaths.relativePathOf(roots, it)?.relativePath }.orEmpty()
        result += c.getLong(0) to (folder + name)
      }
    }
    return result
  }

  /** M3Uの書き出しで、ほかのプレイヤーも読めるパスにするために使う */
  fun absolutePaths(ids: List<Long>): Map<Long, String> {
    if (ids.isEmpty()) return emptyMap()
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return absolutePathsFromData(ids)
    val roots = storageRoots()
    val projection = arrayOf(
      MediaStore.Audio.Media._ID,
      MediaStore.Audio.Media.VOLUME_NAME,
      MediaStore.Audio.Media.RELATIVE_PATH,
      MediaStore.Audio.Media.DISPLAY_NAME,
    )
    val result = HashMap<Long, String>()
    for (chunk in ids.distinct().chunked(500)) {
      val selection = "${MediaStore.Audio.Media._ID} IN (${chunk.joinToString(",")})"
      context.contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, projection, selection, null, null)?.use { c ->
        while (c.moveToNext()) {
          val name = c.getString(3) ?: continue
          val volume = c.getString(1).orEmpty()
          val root = roots[volume] ?: fallbackRoot(volume)
          result[c.getLong(0)] = "$root/${c.getString(2).orEmpty()}$name"
        }
      }
    }
    return result
  }

  private fun absolutePathsFromData(ids: List<Long>): Map<Long, String> {
    val result = HashMap<Long, String>()
    for (chunk in ids.distinct().chunked(500)) {
      val selection = "${MediaStore.Audio.Media._ID} IN (${chunk.joinToString(",")})"
      context.contentResolver.query(
        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Audio.Media._ID, DATA), selection, null, null,
      )?.use { c ->
        while (c.moveToNext()) result[c.getLong(0)] = c.getString(1) ?: continue
      }
    }
    return result
  }

  private fun storageRoots(): Map<String, String> {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return storage.list().associate { it.name to it.root }
    val manager = context.getSystemService(StorageManager::class.java) ?: return emptyMap()
    return manager.storageVolumes.mapNotNull { v ->
      val name = v.mediaStoreVolumeName ?: return@mapNotNull null
      val dir = v.directory ?: return@mapNotNull null
      name to dir.absolutePath.trimEnd('/')
    }.toMap()
  }

  /** 外したSDカードなど、根が分からないときの推測 (「/storage/<ボリューム名の大文字>」の形が多い) */
  private fun fallbackRoot(volume: String): String =
    if (volume.isEmpty() || volume == MediaStore.VOLUME_EXTERNAL_PRIMARY) PRIMARY_ROOT else "/storage/${volume.uppercase()}"

  private companion object {
    const val PRIMARY_ROOT = "/storage/emulated/0"

    /** API 29で非推奨だが、API 28以下ではこれでしか場所が分からない */
    @Suppress("DEPRECATION")
    val DATA: String = MediaStore.Audio.Media.DATA
  }
}
