package me.mallows.kanade.core.domain.path

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PathMatcherTest {

  @Test
  fun ファイル名で照合し同名はフォルダで区別する() {
    val m = PathMatcher(
      listOf(
        1L to "Music/AlbumA/01 Intro.flac",
        2L to "Music/AlbumB/01 Intro.flac",
        3L to "Music/Other/Song.mp3",
      ),
    )
    assertEquals(2L, m.match("D:\\Music\\AlbumB\\01 Intro.flac"))
    assertEquals(1L, m.match("/storage/emulated/0/Music/AlbumA/01%20Intro.flac"))
    assertEquals(3L, m.match("../other/SONG.MP3"))
    assertNull(m.match("Missing.mp3"))
  }
}
