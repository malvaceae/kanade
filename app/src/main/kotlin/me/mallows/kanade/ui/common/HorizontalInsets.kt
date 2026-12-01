package me.mallows.kanade.ui.common

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

val WindowInsets.Companion.horizontalSafe: WindowInsets
  @Composable get() = safeDrawing.only(WindowInsetsSides.Horizontal)

/** `navigationBarsPadding` は横向きで左右のバーの分も空けるが、シートの左右はバーに届かず、中身が片側へ寄るため、下だけ空ける */
@Composable
fun Modifier.sheetBottomInset(): Modifier = windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
