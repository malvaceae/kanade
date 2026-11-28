package me.mallows.kanade.ui.common

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * 画面の左右の、システムが使う範囲 (ノッチなどの切り欠き、横向きで右か左に出るナビゲーションバー)。
 * 縦向きの普通の端末では0になる。横向きで、一覧や操作がこの下に潜らないよう、画面の左右に当てる
 */
val WindowInsets.Companion.horizontalSafe: WindowInsets
  @Composable get() = safeDrawing.only(WindowInsetsSides.Horizontal)

/**
 * シート (別のウィンドウに出る) の中身の下に、ナビゲーションバーの分だけ余白を空ける。
 * `navigationBarsPadding`は、横向きで左右に出るバーの分まで空けるが、シートは画面の中央に出て、その左右のバーには届かない。
 * 空けると、中身が、バーのある側と反対へ寄って見える (3ボタンのナビゲーションの端末の、横向き)
 */
@Composable
fun Modifier.sheetBottomInset(): Modifier = windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
