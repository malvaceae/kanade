package me.mallows.kanade.core.domain.folder

/** フォルダの比較は英字の大小を区別しない (Androidのストレージも、MediaStoreへのLIKEも区別しないため) */
data class ScanFolder(
  val volume: String,
  val relativePath: String,
) {
  init {
    require(relativePath.isEmpty() || relativePath.endsWith("/")) { "relativePathは空 (ストレージ全体) か、/で終わる: $relativePath" }
  }

  fun contains(volume: String, path: String): Boolean =
    this.volume.equals(volume, ignoreCase = true) && dir(path).startsWith(relativePath, ignoreCase = true)

  fun encode(): String = volume + SEPARATOR + relativePath

  companion object {
    const val PRIMARY = "external_primary"
    const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"
    private const val SEPARATOR = '\u0000'

    fun decode(text: String): ScanFolder? {
      val i = text.indexOf(SEPARATOR)
      if (i <= 0) return null
      val path = dir(text.substring(i + 1))
      return ScanFolder(text.substring(0, i), path)
    }

    fun dir(path: String): String {
      val trimmed = path.trim('/')
      return if (trimmed.isEmpty()) "" else "$trimmed/"
    }

    /** 外部ストレージの文書IDは「primary:Music/Artist」 (内部ストレージ) や「1234-ABCD:Music」 (SDカード) の形 */
    fun fromTree(authority: String?, documentId: String): ScanFolder? {
      if (authority != EXTERNAL_STORAGE_AUTHORITY) return null
      val i = documentId.indexOf(':')
      if (i <= 0) return null
      val root = documentId.substring(0, i)
      val volume = if (root.equals("primary", ignoreCase = true)) PRIMARY else root.lowercase()
      return ScanFolder(volume, dir(documentId.substring(i + 1)))
    }

    fun defaults(volumes: Collection<String>): List<ScanFolder> =
      volumes.flatMap { v -> DEFAULT_DIRS.map { ScanFolder(v, it) } }

    private val DEFAULT_DIRS = listOf("Music/", "Movies/")
  }
}

fun normalize(folders: Collection<ScanFolder>): List<ScanFolder> {
  val sorted = folders
    .distinctBy { it.volume.lowercase() to it.relativePath.lowercase() }
    .sortedWith(compareBy({ it.volume.lowercase() }, { it.relativePath.length }, { it.relativePath.lowercase() }))
  val result = mutableListOf<ScanFolder>()
  for (f in sorted) {
    if (result.none { it.contains(f.volume, f.relativePath) }) result += f
  }
  return result
}

/** `ESCAPE '\'` と組み合わせて使う */
fun escapeLike(text: String): String = buildString {
  for (c in text) {
    if (c == '\\' || c == '%' || c == '_') append('\\')
    append(c)
  }
}

/** 末尾の"/"があるので"Music/"は"MusicBackup/"に当たらない */
fun likePrefix(relativePath: String): String = escapeLike(ScanFolder.dir(relativePath)) + "%"

data class SyncPlan(
  val excluded: Set<Long>,
  val deleted: Set<Long>,
)

fun classify(stored: Set<Long>, included: Set<Long>, existing: Set<Long>): SyncPlan {
  val outside = stored - included
  return SyncPlan(excluded = outside intersect existing, deleted = outside - existing)
}
