package me.mallows.kanade.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class FadeTest {
  @Test fun 下げきるまでの長さは決まった長さ() = assertEquals(FADE_MS, fadeDuration(1f, 0f))

  @Test fun 途中で向きを変えたときは残りの分だけかける() = assertEquals(FADE_MS / 2, fadeDuration(0.5f, 1f))

  @Test fun 同じ音量なら時間をかけない() = assertEquals(0L, fadeDuration(1f, 1f))

  @Test fun 半分の時間で半分まで下がる() = assertEquals(0.5f, fadeLevel(1f, 0f, FADE_MS / 2, FADE_MS), 1e-6f)

  @Test fun 時間を過ぎたら行き先で止まる() = assertEquals(0f, fadeLevel(1f, 0f, FADE_MS * 2, FADE_MS), 0f)

  @Test fun 長さが0ならすぐ行き先にする() = assertEquals(1f, fadeLevel(0.3f, 1f, 0, 0), 0f)
}
