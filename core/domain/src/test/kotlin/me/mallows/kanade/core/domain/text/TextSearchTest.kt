package me.mallows.kanade.core.domain.text

import org.junit.Assert.assertEquals
import org.junit.Test

class TextSearchTest {

  private data class Track(val title: String, val artist: String? = null, val album: String? = null)

  private fun search(vararg tracks: Track) = TextSearch(tracks.toList(), { it.title }, { listOf(it.artist, it.album) })

  private fun TextSearch<Track>.titles(query: String) = find(query, 500).map { it.title }

  @Test
  fun 全角と半角とかなとカナと英字の大小は区別しない() {
    val s = search(Track("ボカロの歌"), Track("Ｈｅｌｌｏ Ｗｏｒｌｄ"), Track("別の曲"))
    assertEquals(listOf("ボカロの歌"), s.titles("ﾎﾞｶﾛ"))
    assertEquals(listOf("ボカロの歌"), s.titles("ぼかろ"))
    assertEquals(listOf("Ｈｅｌｌｏ Ｗｏｒｌｄ"), s.titles("hello"))
  }

  @Test
  fun 空白で区切った語をすべて含むものだけを返す() {
    val s = search(Track("夜明け", artist = "歌手A"), Track("夜明け前", artist = "歌手B"), Track("朝", artist = "歌手A"))
    assertEquals(listOf("夜明け"), s.titles("歌手a　夜明け"))
  }

  @Test
  fun 語は欄をまたいで一致しない() {
    val s = search(Track("ab", artist = "cd"))
    assertEquals(emptyList<String>(), s.titles("bc"))
  }

  @Test
  fun 記号はそのままの文字として探す() {
    val s = search(Track("100% Orange"), Track("1000"), Track("a_b"), Track("axb"))
    assertEquals(listOf("100% Orange"), s.titles("100%"))
    assertEquals(listOf("a_b"), s.titles("a_b"))
  }

  @Test
  fun 題名が同じもの_始まるもの_含むものの順に並ぶ() {
    val s = search(Track("なつのあめ"), Track("あめのひ"), Track("アメ"), Track("きりのあめ"), Track("あめおと"))
    assertEquals(listOf("アメ", "あめおと", "あめのひ", "きりのあめ", "なつのあめ"), s.titles("あめ"))
  }

  @Test
  fun 空の入力では何も返さない() {
    assertEquals(emptyList<String>(), search(Track("曲")).titles("  "))
  }
}
