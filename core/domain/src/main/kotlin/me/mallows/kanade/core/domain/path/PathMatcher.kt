package me.mallows.kanade.core.domain.path

import java.net.URLDecoder

/** 書き出した端末とフォルダの位置が違ってもよいよう、ファイル名で探し、同名ならフォルダが後ろから最も長く一致するものを選ぶ */
class PathMatcher<T>(files: List<Pair<T, String>>) {

  private val byName: Map<String, List<Pair<T, List<String>>>> = files
    .map { (id, path) -> id to segments(path) }
    .filter { it.second.isNotEmpty() }
    .groupBy { it.second.last() }

  fun match(path: String): T? {
    val wanted = segments(path)
    val name = wanted.lastOrNull() ?: return null
    val candidates = byName[name] ?: return null
    if (candidates.size == 1) return candidates.first().first
    return candidates.maxByOrNull { (_, segs) -> commonSuffix(segs, wanted) }?.first
  }

  private fun commonSuffix(a: List<String>, b: List<String>): Int {
    var n = 0
    while (n < a.size && n < b.size && a[a.size - 1 - n] == b[b.size - 1 - n]) n++
    return n
  }

  companion object {
    fun segments(path: String): List<String> {
      var p = path.trim().removePrefix("file://")
      if ('%' in p) p = runCatching { URLDecoder.decode(p.replace("+", "%2B"), "UTF-8") }.getOrDefault(p)
      return p.replace('\\', '/').split('/').filter { it.isNotEmpty() && it != "." }.map { it.lowercase() }
    }
  }
}
