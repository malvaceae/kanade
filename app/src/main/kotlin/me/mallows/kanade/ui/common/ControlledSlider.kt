package me.mallows.kanade.ui.common

import androidx.compose.material3.Slider
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier

/**
 * 非推奨の `Slider(value, onValueChange, ...)` と同じく、外から変わる値を追う。
 * 公式の置き換え例の `rememberSliderState(value)` は値を初期値にしか使わないので、組み直すたびに値を状態へ入れる
 */
@Composable
fun ControlledSlider(
  value: Float,
  onValueChange: (Float) -> Unit,
  modifier: Modifier = Modifier,
  valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
  onValueChangeFinished: (() -> Unit)? = null,
  colors: SliderColors = SliderDefaults.colors(),
) {
  val state = remember(valueRange) { SliderState(value = value, trackRange = valueRange) }
  state.value = value
  Slider(
    state = state,
    onValueChange = onValueChange,
    modifier = modifier,
    onValueChangeFinished = onValueChangeFinished,
    colors = colors,
  )
}
