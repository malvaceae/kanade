package me.mallows.kanade.core.domain.text

import java.text.Normalizer
import java.util.Locale

/**
 * 全角と半角、ひらがなとカタカナ、英字の大文字と小文字を区別せずに探す。
 * 空白で区切った語をすべて含むものを、題名が入力と同じもの、入力で始まるもの、含むものの順に返す。
 */
class TextSearch<T>(items: List<T>, title: (T) -> String, others: (T) -> List<String?>) {

  private class Entry<T>(val item: T, val title: String, val text: String)

  private val entries: List<Entry<T>> = items.map { it to TextOrder.keyOf(title(it)) }.sortedBy { it.second }.map { (item) ->
    val normalizedTitle = normalize(title(item))
    // 語が欄をまたいで一致しないよう、語に含まれない改行でつなぐ
    val text = (listOf(normalizedTitle) + others(item).mapNotNull { it?.let(::normalize) }).joinToString("\n")
    Entry(item, normalizedTitle, text)
  }

  fun find(query: String, limit: Int): List<T> {
    val terms = normalize(query).split(WHITESPACE).filter { it.isNotEmpty() }
    if (terms.isEmpty()) return emptyList()
    val whole = terms.joinToString(" ")
    return entries
      .filter { entry -> terms.all { it in entry.text } }
      .sortedBy { rank(it.title, whole) }
      .take(limit)
      .map { it.item }
  }

  private fun rank(title: String, query: String): Int = when {
    title == query -> 0
    title.startsWith(query) -> 1
    else -> 2
  }

  companion object {
    private val WHITESPACE = Regex("\\s+")

    fun normalize(text: String): String {
      val folded = Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase(Locale.ROOT)
      return String(CharArray(folded.length) { i -> toHiragana(folded[i]) })
    }

    // ァ ~ ヶ とヽヾは、0x60を引くと同じ音のひらがなになる
    private fun toHiragana(c: Char): Char = if (c in 'ァ'..'ヶ' || c in 'ヽ'..'ヾ') c - 0x60 else c
  }
}
