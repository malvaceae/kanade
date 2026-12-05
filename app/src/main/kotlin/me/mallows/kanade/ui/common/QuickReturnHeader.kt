package me.mallows.kanade.ui.common

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

@Stable
class QuickReturnState internal constructor(private val isAtTop: () -> Boolean, private val thresholdPx: Float) {
  var shown by mutableStateOf(false)

  val atTop: Boolean by derivedStateOf { isAtTop() }

  private var travelled = 0f

  val connection: NestedScrollConnection = object : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
      val dy = available.y
      if (dy == 0f) return Offset.Zero
      if (travelled != 0f && (dy > 0f) != (travelled > 0f)) travelled = 0f
      travelled += dy
      if (travelled > thresholdPx) shown = true else if (travelled < -thresholdPx) shown = false
      return Offset.Zero
    }
  }

  companion object {
    /** 指のわずかなぶれでは出し入れしない量 */
    val THRESHOLD = 16.dp
  }
}

@Composable
fun rememberQuickReturnState(listState: LazyListState): QuickReturnState {
  val thresholdPx = with(LocalDensity.current) { QuickReturnState.THRESHOLD.toPx() }
  return remember(listState, thresholdPx) {
    QuickReturnState({ listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0 }, thresholdPx)
  }
}

@Composable
fun rememberQuickReturnState(gridState: LazyGridState): QuickReturnState {
  val thresholdPx = with(LocalDensity.current) { QuickReturnState.THRESHOLD.toPx() }
  return remember(gridState, thresholdPx) {
    QuickReturnState({ gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset == 0 }, thresholdPx)
  }
}

/** 固定のメニューや選択のバーの出し入れと同じくらい */
private const val QUICK_RETURN_MS = 200

@Composable
fun BoxScope.QuickReturnHeader(state: QuickReturnState, enabled: Boolean = true, content: @Composable () -> Unit) {
  // 先頭では本物の見出しと同じ位置になるので、アニメーションなしですぐ消し、入れ替わりを見せない
  LaunchedEffect(state.atTop) { if (state.atTop) state.shown = false }
  if (state.atTop) return
  AnimatedVisibility(
    visible = state.shown && enabled,
    // 切らないと、上から入る間、一覧の上にある見出しに重なって描かれる
    modifier = Modifier.align(Alignment.TopCenter).clipToBounds(),
    enter = slideInVertically(tween(QUICK_RETURN_MS)) { -it } + fadeIn(tween(QUICK_RETURN_MS)),
    exit = slideOutVertically(tween(QUICK_RETURN_MS)) { -it } + fadeOut(tween(QUICK_RETURN_MS)),
  ) {
    Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) { content() }
  }
}
