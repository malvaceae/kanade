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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/**
 * 一覧の先頭の見出し (曲数とシャッフル・再生のボタンなど) を、読み進めたあとでも、少し上へ戻すだけで呼び出せるようにする。
 * 見出しは一覧の先頭の項目なので、読み進めると画面の外へ出る。長い一覧の途中でボタンを押すために、先頭まで戻らなくて済むようにする。
 * 上へ戻す向きに[THRESHOLD]だけ動かすと現れ、下へ読み進めると、また隠れる。
 */
@Stable
class QuickReturnState internal constructor(private val isAtTop: () -> Boolean, private val thresholdPx: Float) {
  /** 上へ戻した向きの動きがあり、まだ下へ読み進めていないか */
  var shown by mutableStateOf(false)

  /** 一覧が先頭 (本物の見出しが全部見えている位置) にあるか */
  val atTop: Boolean by derivedStateOf { isAtTop() }

  /** 今の向きに、続けて動いた量 (正は上へ戻す向き、負は下へ読み進める向き)。向きが変わったら数え直す */
  private var travelled = 0f

  /** 一覧のスクロールを見て、向きを調べる。何も消費しないので、一覧の動きには影響しない */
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
    /** 向きを決めるまでに動かす量。指のわずかなぶれでは、出し入れしない */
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

/** 格子の一覧用 */
@Composable
fun rememberQuickReturnState(gridState: LazyGridState): QuickReturnState {
  val thresholdPx = with(LocalDensity.current) { QuickReturnState.THRESHOLD.toPx() }
  return remember(gridState, thresholdPx) {
    QuickReturnState({ gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset == 0 }, thresholdPx)
  }
}

/** 出し入れの時間 (固定のメニューや選択のバーと同じくらい) */
private const val QUICK_RETURN_MS = 200

/**
 * [QuickReturnState]に従って、一覧の上に重ねる見出し。[content]は、一覧の先頭の見出しと同じものを渡す。
 * [enabled]がfalseの間 (複数選択中など、別のバーが上に出るとき) は出さない。一覧を入れた[Box]の中に置く
 */
@Composable
fun BoxScope.QuickReturnHeader(state: QuickReturnState, enabled: Boolean = true, content: @Composable () -> Unit) {
  // 先頭まで戻ると、一覧の本物の見出しと同じ位置になる。そこでは重ねたものを、アニメーションなしですぐ消し、入れ替わりを見せない
  LaunchedEffect(state.atTop) { if (state.atTop) state.shown = false }
  if (state.atTop) return
  AnimatedVisibility(
    visible = state.shown && enabled,
    modifier = Modifier.align(Alignment.TopCenter),
    enter = slideInVertically(tween(QUICK_RETURN_MS)) { -it } + fadeIn(tween(QUICK_RETURN_MS)),
    exit = slideOutVertically(tween(QUICK_RETURN_MS)) { -it } + fadeOut(tween(QUICK_RETURN_MS)),
  ) {
    // 背後の曲が透けて見えないよう、画面の背景色で塗る
    Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) { content() }
  }
}
