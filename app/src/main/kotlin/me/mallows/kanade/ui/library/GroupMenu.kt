package me.mallows.kanade.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.launch
import me.mallows.kanade.R
import me.mallows.kanade.core.data.db.TrackEntity
import me.mallows.kanade.core.data.library.GroupKind
import me.mallows.kanade.playback.PlaySource
import me.mallows.kanade.ui.common.LocalBottomBarActive
import me.mallows.kanade.ui.common.LocalShowMessage
import me.mallows.kanade.ui.icons.KanadeIcons
import me.mallows.kanade.ui.selection.AnimatedSelectionBar
import me.mallows.kanade.ui.selection.BarAction
import me.mallows.kanade.ui.selection.SelectionBottomBar
import me.mallows.kanade.ui.selection.SelectionTopBar
import me.mallows.kanade.ui.selection.TrackActions

data class GroupTarget(val kind: GroupKind, val key: String?, val title: String)

/** [selected]は一覧の順に並べて渡す (その順に再生する) */
@Composable
fun <T> BoxScope.GroupSelectionBars(
  selected: List<T>,
  allSelected: Boolean,
  onSelectAll: () -> Unit,
  onClear: () -> Unit,
  sourceTitle: String,
  keyOf: (T) -> String,
  load: suspend (T) -> List<TrackEntity>,
  actions: TrackActions,
  distinct: Boolean = true,
  canAddToPlaylist: Boolean = actions.canAddToPlaylist,
  extra: List<BarAction> = emptyList(),
  headerHeight: Dp = 48.dp,
) {
  val barActive = LocalBottomBarActive.current
  val selecting = selected.isNotEmpty()
  // 選択を解いてバーが消えても読み込みを続けるよう、スコープはバーの外で作る
  val scope = rememberCoroutineScope()
  val showMessage = LocalShowMessage.current
  val res = LocalResources.current
  DisposableEffect(selecting) {
    barActive.value = selecting
    onDispose { barActive.value = false }
  }
  BackHandler(enabled = selecting) { onClear() }

  val source = PlaySource("selection:" + selected.joinToString(",", transform = keyOf), sourceTitle)
  fun withTracks(block: (List<TrackEntity>) -> Unit) {
    val targets = selected
    onClear()
    scope.launch {
      val tracks = targets.flatMap { load(it) }.let { if (distinct) it.distinctBy { t -> t.id } else it }
      if (tracks.isNotEmpty()) block(tracks)
    }
  }
  if (selecting) {
    SelectionTopBar(
      count = selected.size,
      allSelected = allSelected,
      onSelectAll = onSelectAll,
      onClose = onClear,
      text = stringResource(R.string.selection_count_items, selected.size),
      height = headerHeight,
      modifier = Modifier.align(Alignment.TopCenter).background(MaterialTheme.colorScheme.background),
    )
  }
  AnimatedSelectionBar(visible = selecting, modifier = Modifier.align(Alignment.BottomCenter)) {
  SelectionBottomBar(
    actions = listOfNotNull(
      BarAction(KanadeIcons.Play, stringResource(R.string.action_play)) { withTracks { actions.play(it, 0, source) } },
      BarAction(KanadeIcons.Shuffle, stringResource(R.string.action_shuffle)) { withTracks { actions.shufflePlay(it, source) } },
      BarAction(KanadeIcons.PlayNext, stringResource(R.string.action_play_next)) {
        withTracks { actions.playNext(it); showMessage(res.getString(R.string.message_play_next, it.size)) }
      },
      BarAction(KanadeIcons.AddToQueue, stringResource(R.string.action_add_to_queue)) {
        withTracks { actions.addToQueue(it); showMessage(res.getString(R.string.message_added_to_queue, it.size)) }
      },
      if (canAddToPlaylist) {
        BarAction(KanadeIcons.AddToPlaylist, stringResource(R.string.action_add_to_playlist)) { withTracks { actions.addToPlaylist(it) } }
      } else null,
    ) + extra,
  )
  }
}
