package me.mallows.kanade.core.data.playlist

import android.content.Context
import android.os.Build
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

  private companion object {
    @Suppress("DEPRECATION")
    val DATA: String = MediaStore.Audio.Media.DATA
  }
}
