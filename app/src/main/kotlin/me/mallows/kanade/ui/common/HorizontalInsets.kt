package me.mallows.kanade.ui.common

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable

/**
 * 画面の左右の、システムが使う範囲 (ノッチなどの切り欠き、横向きで右か左に出るナビゲーションバー)。
 * 縦向きの普通の端末では0になる。横向きで、一覧や操作がこの下に潜らないよう、画面の左右に当てる
 */
val WindowInsets.Companion.horizontalSafe: WindowInsets
  @Composable get() = safeDrawing.only(WindowInsetsSides.Horizontal)
