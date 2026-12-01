package me.mallows.kanade.ui.common

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput

/**
 * 背後の画面へ操作を届かせない。操作は消費しない (消費すると、中のボタンが動いた指を「他に取られた」と見て、タップを取り消す)。
 * 入力を受ける要素があると、その下の兄弟には操作が渡らない、というComposeの決まりで塞ぐ。
 * 色の付いた余白も塞ぐため、`navigationBarsPadding` や背景より前に付ける
 */
fun Modifier.blockTouches(): Modifier = pointerInput(Unit) {}
