package me.mallows.kanade.core.domain.folder

/**
 * API 28以下にはMediaStoreの `RELATIVE_PATH`・`VOLUME_NAME` がないので、曲の絶対パスから作る。
 * OSを上げても設定とDBがそのまま使えるよう、API 29以上と同じ形にそろえる。
 */
object StoragePaths {

  data class Located(val root: String, val relativePath: String)

  fun rootOfFilesDir(filesDir: String): String? {
    val i = filesDir.indexOf(ANDROID_DATA)
    return if (i > 0) filesDir.substring(0, i) else null
  }

  fun volumeName(root: String, primary: Boolean): String =
    if (primary) ScanFolder.PRIMARY else root.trimEnd('/').substringAfterLast('/').lowercase()

  /** 根の比較は英字の大小を区別しない (ストレージも区別しないため) */
  fun relativePathOf(roots: Collection<String>, absolutePath: String): Located? {
    val root = roots
      .map { it.trimEnd('/') }
      .filter { absolutePath.length > it.length && absolutePath[it.length] == '/' && absolutePath.startsWith(it, ignoreCase = true) }
      .maxByOrNull { it.length }
      ?: return null
    val inside = absolutePath.substring(root.length + 1)
    val slash = inside.lastIndexOf('/')
    return Located(root, if (slash < 0) "" else ScanFolder.dir(inside.substring(0, slash)))
  }

  /** `ESCAPE '\'` と組み合わせて使う。末尾の"/"があるので"Music/"は"MusicBackup/"に当たらない */
  fun likePrefix(root: String, relativePath: String): String =
    escapeLike(root.trimEnd('/') + "/" + ScanFolder.dir(relativePath)) + "%"

  private const val ANDROID_DATA = "/Android/data/"
}
