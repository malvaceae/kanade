package me.mallows.kanade.core.data.library

/** タグのない動画には、MediaStoreがアルバム名として置き場所のフォルダ名を入れるので、それと同じならアルバムなしにする */
internal fun videoAlbum(album: String?, folderName: String?): String? {
  if (album.isNullOrBlank()) return null
  return album.takeUnless { it == folderName }
}
