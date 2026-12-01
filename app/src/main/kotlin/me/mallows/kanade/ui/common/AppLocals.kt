package me.mallows.kanade.ui.common

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.withTimeoutOrNull

val LocalSnackbarHost = compositionLocalOf { SnackbarHostState() }

val LocalBottomBarActive = compositionLocalOf<MutableState<Boolean>> { mutableStateOf(false) }

/** シートを閉じた後も出せるよう、画面全体の処理として出す */
val LocalShowMessage = compositionLocalOf<(String) -> Unit> { {} }

/** 画面を離れても出し続けられるよう、画面全体の処理として出す */
val LocalShowUndo = compositionLocalOf<(message: String, onUndo: suspend () -> Unit, onExpire: suspend () -> Unit) -> Unit> { { _, _, _ -> } }

/** 「元に戻す」付きも普通の知らせも同じ長さにする (標準は10秒と4秒でそろわない) */
private const val MESSAGE_DURATION_MS = 5_000L

suspend fun SnackbarHostState.showUndo(message: String, undoLabel: String, onUndo: () -> Unit) {
  currentSnackbarData?.dismiss()
  // 待つのをやめると、出ているメッセージも閉じる
  val result = withTimeoutOrNull(MESSAGE_DURATION_MS) {
    showSnackbar(message, actionLabel = undoLabel, duration = SnackbarDuration.Indefinite)
  }
  if (result == SnackbarResult.ActionPerformed) onUndo()
}

suspend fun SnackbarHostState.showMessage(message: String) {
  currentSnackbarData?.dismiss()
  withTimeoutOrNull(MESSAGE_DURATION_MS) { showSnackbar(message, duration = SnackbarDuration.Indefinite) }
}
