package me.mallows.kanade.ui.library

import me.mallows.kanade.ui.selection.SelectionBottomBarClearance
import me.mallows.kanade.ui.common.rememberQuickReturnState
import me.mallows.kanade.ui.common.QuickReturnHeader
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.mallows.kanade.R
import me.mallows.kanade.core.data.db.AlbumSummary
import me.mallows.kanade.core.data.db.TrackEntity
import me.mallows.kanade.core.data.library.GroupKind
import me.mallows.kanade.ui.common.GroupRow
import me.mallows.kanade.ui.common.SelectionCheck
import me.mallows.kanade.ui.common.TrackArtwork
import me.mallows.kanade.ui.selection.TrackActions
import me.mallows.kanade.ui.selection.dragToSelect
import me.mallows.kanade.ui.selection.navigationBarHeight

val GRID_SIDE_PADDING = 12.dp

@Composable
fun AlbumCollection(
  albums: List<AlbumSummary>,
  grid: Boolean,
  secondLine: @Composable (AlbumSummary) -> String?,
  header: @Composable (Modifier) -> Unit,
  onOpen: (albumId: String?, title: String) -> Unit,
  sourceTitle: String,
  load: suspend (GroupTarget) -> List<TrackEntity>,
  actions: TrackActions,
  bottomPadding: Dp,
) {
  var selectedKeys by rememberSaveable { mutableStateOf(setOf<String>()) }
  var headerHeight by remember { mutableIntStateOf(0) }
  val density = LocalDensity.current
  val unknown = stringResource(R.string.unknown_album)
  val keyOf = { a: AlbumSummary -> a.albumId?.toString() ?: "" }
  val titleOf = { a: AlbumSummary -> a.album ?: unknown }
  val selecting = selectedKeys.isNotEmpty()
  val toggle = { a: AlbumSummary -> val k = keyOf(a); selectedKeys = if (k in selectedKeys) selectedKeys - k else selectedKeys + k }
  val click = { a: AlbumSummary -> if (selecting) toggle(a) else onOpen(a.albumId?.toString(), titleOf(a)) }
  val padding = maxOf(bottomPadding, SelectionBottomBarClearance + navigationBarHeight())
  val haptic = LocalHapticFeedback.current
  val keys = albums.map(keyOf)
  val gridState = rememberLazyGridState()
  val listState = rememberLazyListState()
  val measuredHeader = Modifier.onSizeChanged { headerHeight = it.height }
  // 格子と一覧で動かす状態が別なので、それぞれ持つ
  val quickReturnGrid = rememberQuickReturnState(gridState)
  val quickReturnList = rememberQuickReturnState(listState)
  val quickReturn = if (grid) quickReturnGrid else quickReturnList
  Box(Modifier.fillMaxSize().nestedScroll(quickReturn.connection)) {
    if (grid) {
      LazyVerticalGrid(
        state = gridState,
        modifier = Modifier.dragToSelect(
          state = gridState,
          keys = keys,
          currentSelection = { selectedKeys },
          onStart = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
          onChange = { selectedKeys = it },
        ),
        columns = GridCells.Adaptive(150.dp),
        contentPadding = PaddingValues(start = GRID_SIDE_PADDING, end = GRID_SIDE_PADDING, bottom = padding),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        // 見出しは格子の左右の余白の外まで広げ、ほかの画面と同じ位置にボタンを置く
        item(span = { GridItemSpan(maxLineSpan) }) {
          header(
            Modifier
              .layout { measurable, constraints ->
                val extra = (GRID_SIDE_PADDING * 2).roundToPx()
                val width = constraints.maxWidth + extra
                val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
                layout(constraints.maxWidth, placeable.height) { placeable.place(-extra / 2, 0) }
              }
              .then(measuredHeader),
          )
        }
        gridItems(albums, key = keyOf) { album ->
          val isSelected = keyOf(album) in selectedKeys
          Column(Modifier.clickable { click(album) }) {
            BoxWithConstraints {
              TrackArtwork(uri = album.artUri, size = maxWidth, cornerRadius = 10.dp)
              if (selecting) {
                if (isSelected) {
                  Box(Modifier.matchParentSize().clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)))
                }
                SelectionCheck(
                  isSelected,
                  Modifier.align(Alignment.TopEnd).padding(8.dp)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f), CircleShape),
                )
              }
            }
            Spacer(Modifier.height(6.dp))
            Text(titleOf(album), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            // 2行目がなくても曲数を出して、格子の高さをそろえる
            Text(
              secondLine(album) ?: pluralStringResource(R.plurals.track_count, album.trackCount, album.trackCount),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    } else {
      LazyColumn(
        state = listState,
        contentPadding = PaddingValues(bottom = padding),
        modifier = Modifier.dragToSelect(
          state = listState,
          keys = keys,
          currentSelection = { selectedKeys },
          onStart = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
          onChange = { selectedKeys = it },
        ),
      ) {
        item { header(measuredHeader) }
        items(albums, key = keyOf) { album ->
          GroupRow(
            title = titleOf(album),
            subtitle = listOfNotNull(
              secondLine(album),
              pluralStringResource(R.plurals.track_count, album.trackCount, album.trackCount),
            ).joinToString(" · "),
            artUri = album.artUri,
            onClick = { click(album) },
            selected = if (selecting) keyOf(album) in selectedKeys else null,
          )
        }
      }
    }
    // 選択中は上のバーがこの位置に出るので出さない。格子の見出しは画面の幅で出す作りなので、Modifierはそのまま渡す
    QuickReturnHeader(quickReturn, enabled = !selecting) { header(Modifier) }
    GroupSelectionBars(
      selected = albums.filter { keyOf(it) in selectedKeys }.map { GroupTarget(GroupKind.ALBUM, it.albumId?.toString(), titleOf(it)) },
      allSelected = selectedKeys.size == albums.size,
      onSelectAll = { selectedKeys = if (selectedKeys.size == albums.size) emptySet() else keys.toSet() },
      onClear = { selectedKeys = emptySet() },
      sourceTitle = sourceTitle,
      headerHeight = with(density) { headerHeight.toDp() }.coerceAtLeast(48.dp),
      keyOf = { "${it.kind}:${it.key}" },
      load = load,
      actions = actions,
    )
  }
}
