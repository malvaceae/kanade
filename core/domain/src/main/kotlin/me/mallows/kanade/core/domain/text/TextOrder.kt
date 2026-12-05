package me.mallows.kanade.core.domain.text

import java.text.CollationKey
import java.text.Collator
import java.text.Normalizer
import java.util.Locale

object TextOrder : Comparator<String> {

  private val collator: Collator = Collator.getInstance(Locale.JAPANESE).apply {
    strength = Collator.SECONDARY
    // Androidでは `FULL_DECOMPOSITION` が使えないので、全角・半角は比べる前にNFKCでそろえる
    decomposition = Collator.CANONICAL_DECOMPOSITION
  }

  private fun normalize(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFKC)

  fun groupOf(text: String): Int {
    val c = text.trimStart().firstOrNull() ?: return 0
    val block = Character.UnicodeBlock.of(c)
    return when {
      c.isLetter() && isLatin(c) -> 1
      block == Character.UnicodeBlock.HIRAGANA ||
        block == Character.UnicodeBlock.KATAKANA ||
        block == Character.UnicodeBlock.KATAKANA_PHONETIC_EXTENSIONS ||
        (block == Character.UnicodeBlock.HALFWIDTH_AND_FULLWIDTH_FORMS && c in 'ｦ'..'ﾟ') -> 2
      block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS ||
        block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A ||
        block == Character.UnicodeBlock.CJK_COMPATIBILITY_IDEOGRAPHS -> 3
      c.isLetter() -> 4
      else -> 0
    }
  }

  private fun isLatin(c: Char): Boolean = Character.UnicodeScript.of(c.code) == Character.UnicodeScript.LATIN

  override fun compare(a: String, b: String): Int {
    val g = groupOf(a).compareTo(groupOf(b))
    if (g != 0) return g
    val c = collator.compare(normalize(a), normalize(b))
    return if (c != 0) c else a.compareTo(b)
  }

  /** [compare] と同じ順になる。多くの文字列を並べるときは、毎回そろえ直さずに済むこちらを使う */
  fun keyOf(text: String): Key = Key(groupOf(text), collator.getCollationKey(normalize(text)), text)

  class Key internal constructor(
    private val group: Int,
    private val collation: CollationKey,
    private val text: String,
  ) : Comparable<Key> {
    override fun compareTo(other: Key): Int {
      val g = group.compareTo(other.group)
      if (g != 0) return g
      val c = collation.compareTo(other.collation)
      return if (c != 0) c else text.compareTo(other.text)
    }
  }
}
