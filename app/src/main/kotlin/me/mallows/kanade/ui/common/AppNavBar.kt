package me.mallows.kanade.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import me.mallows.kanade.R
import me.mallows.kanade.ui.icons.KanadeIcons

/** 画面下の固定のメニューの行き先 */
enum class NavItem(val icon: ImageVector, val label: Int) {
  LIBRARY(KanadeIcons.Grid, R.string.library_title),
  EQUALIZER(KanadeIcons.Equalizer, R.string.eq_title),
  SEARCH(KanadeIcons.Search, R.string.action_search),
  QUEUE(KanadeIcons.Queue, R.string.queue_title),
}

/** 画面下の固定のメニューの高さ (ナビゲーションバーの分は含まない) */
val AppNavBarHeight = 56.dp

/** 横向きのときに画面の左に出す縦のメニューの幅 (切り欠きやナビゲーションバーの分は含まない) */
val AppNavRailWidth = 72.dp

/**
 * 画面下の固定のメニュー。どの画面からでもライブラリ・EQ・検索・再生キューへ移れる。
 * Powerampと同じく、アイコンだけを並べる (名前は読み上げ用)
 */
@Composable
fun AppNavBar(selected: NavItem?, onSelect: (NavItem) -> Unit, modifier: Modifier = Modifier) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      // 背景の色が付いている下の余白 (ナビゲーションバーの分) を押しても、背後の画面が反応しないようにする
      .blockTouches()
      .background(MaterialTheme.colorScheme.surfaceContainer)
      .navigationBarsPadding()
      // 横向きの切り欠きを避ける (背景は画面の幅いっぱいのまま、アイコンだけ内側に寄せる)
      .windowInsetsPadding(WindowInsets.horizontalSafe)
      .height(AppNavBarHeight)
      .padding(horizontal = 8.dp)
      .selectableGroup(),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    NavItem.entries.forEach { item ->
      NavItemButton(item, selected = item == selected, onSelect = onSelect, modifier = Modifier.weight(1f).fillMaxHeight())
    }
  }
}

/**
 * 横向きのときに、画面の左に出す固定のメニュー (下のメニューと同じ行き先を、縦に並べる)。
 * 横向きは縦の高さが足りないので、下のメニューの代わりに、横の余裕を使う。
 * 背景は画面の左端 (切り欠きの下) まで塗り、アイコンだけを切り欠きやナビゲーションバーの内側に置く
 */
@Composable
fun AppNavRail(selected: NavItem?, onSelect: (NavItem) -> Unit, modifier: Modifier = Modifier) {
  Column(
    modifier = modifier
      .fillMaxHeight()
      // 背景の色が付いている余白 (切り欠きの分など) を押しても、背後の画面が反応しないようにする
      .blockTouches()
      .background(MaterialTheme.colorScheme.surfaceContainer)
      .windowInsetsPadding(WindowInsets.horizontalSafe.only(WindowInsetsSides.Start))
      // 上下はシステムバーだけを避ける (キーボードの分は避けない。縦向きの下のメニューと同じく、キーボードが重なって隠す)
      .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Vertical))
      .width(AppNavRailWidth)
      .selectableGroup(),
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    NavItem.entries.forEach { item ->
      NavItemButton(item, selected = item == selected, onSelect = onSelect, modifier = Modifier.fillMaxWidth().height(AppNavBarHeight))
    }
  }
}

/** 固定のメニューのアイコン1つ。下のメニューと縦のメニューで共通 */
@Composable
private fun NavItemButton(item: NavItem, selected: Boolean, onSelect: (NavItem) -> Unit, modifier: Modifier = Modifier) {
  val label = stringResource(item.label)
  Box(
    modifier = modifier
      .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(item) })
      .semantics { contentDescription = label },
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      item.icon,
      contentDescription = null,
      tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.size(26.dp),
    )
  }
}
