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

enum class NavItem(val icon: ImageVector, val label: Int) {
  LIBRARY(KanadeIcons.Grid, R.string.library_title),
  EQUALIZER(KanadeIcons.Equalizer, R.string.eq_title),
  SEARCH(KanadeIcons.Search, R.string.action_search),
  QUEUE(KanadeIcons.Queue, R.string.queue_title),
}

val AppNavBarHeight = 56.dp

val AppNavRailWidth = 72.dp

@Composable
fun AppNavBar(selected: NavItem?, onSelect: (NavItem) -> Unit, modifier: Modifier = Modifier) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .blockTouches()
      .background(MaterialTheme.colorScheme.surfaceContainer)
      .navigationBarsPadding()
      // 背景は幅いっぱいのまま、アイコンだけ切り欠きを避ける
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

@Composable
fun AppNavRail(selected: NavItem?, onSelect: (NavItem) -> Unit, modifier: Modifier = Modifier) {
  Column(
    modifier = modifier
      .fillMaxHeight()
      .blockTouches()
      .background(MaterialTheme.colorScheme.surfaceContainer)
      .windowInsetsPadding(WindowInsets.horizontalSafe.only(WindowInsetsSides.Start))
      // キーボードの分は避けない (下のメニューと同じく、キーボードの下に隠す)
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
