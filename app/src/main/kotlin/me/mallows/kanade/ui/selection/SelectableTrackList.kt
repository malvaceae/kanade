package me.mallows.kanade.ui.selection

import me.mallows.kanade.ui.common.rememberQuickReturnState
import me.mallows.kanade.ui.common.QuickReturnHeader
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.WindowInsets
import me.mallows.kanade.ui.common.LocalPlaySource
import me.mallows.kanade.playback.PlaySource
import androidx.compose.foundation.gestures.scrollBy
import kotlinx.coroutines.isActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Job
import me.mallows.kanade.ui.common.initialOf
import me.mallows.kanade.ui.common.FastScroller
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.mallows.kanade.R
import me.mallows.kanade.core.data.db.TrackEntity
import me.mallows.kanade.ui.common.LocalBottomBarActive
import me.mallows.kanade.ui.common.LocalSnackbarHost
import me.mallows.kanade.ui.common.TrackRow
import me.mallows.kanade.ui.common.showMessage
import me.mallows.kanade.ui.icons.KanadeIcons

interface TrackActions {
  fun play(tracks: List<TrackEntity>, index: Int, source: PlaySource? = null)
  fun resume()
  fun shufflePlay(tracks: List<TrackEntity>, source: PlaySource? = null)
  fun openPlayer()
  fun playNext(tracks: List<TrackEntity>)
  fun addToQueue(tracks: List<TrackEntity>)
  fun addToPlaylist(tracks: List<TrackEntity>)
  val canAddToPlaylist: Boolean get() = true
}

@Composable
fun SelectableTrackList(
  tracks: List<TrackEntity>,
  playingMediaStoreId: Long?,
  actions: TrackActions,
  bottomPadding: Dp,
  source: PlaySource,
  modifier: Modifier = Modifier,
  header: (@Composable () -> Unit)? = null,
) {
  var selected by rememberSaveable { mutableStateOf(setOf<Long>()) }
  val selecting = selected.isNotEmpty()
  val listState = rememberLazyListState()
  val haptic = LocalHapticFeedback.current
  val snackbar = LocalSnackbarHost.current
  val scope = rememberCoroutineScope()
  val barActive = LocalBottomBarActive.current
  var headerHeight by remember { mutableIntStateOf(0) }
  val density = LocalDensity.current

  val ids = remember(tracks) { tracks.map { it.id }.toSet() }
  if (!ids.containsAll(selected)) selected = selected intersect ids

  DisposableEffect(selecting) {
    barActive.value = selecting
    onDispose { barActive.value = false }
  }
  BackHandler(enabled = selecting) { selected = emptySet() }

  val selectedTracks = { tracks.filter { it.id in selected } }
  val clear = { selected = emptySet() }

  val playingId = if (LocalPlaySource.current?.key == source.key) playingMediaStoreId else null

  val quickReturn = rememberQuickReturnState(listState)

  Box(modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().nestedScroll(quickReturn.connection)) {
      LazyColumn(
        state = listState,
        contentPadding = PaddingValues(bottom = maxOf(bottomPadding, SelectionBottomBarClearance + navigationBarHeight())),
        modifier = Modifier
          .weight(1f)
          .dragToSelect(
            state = listState,
            keys = tracks.map { it.id },
            currentSelection = { selected },
            onStart = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
            onChange = { selected = it },
          ),
      ) {
        // 選択中も見出しを残す (消すと一覧がずれる)
        if (header != null) item(key = "header") { Box(Modifier.onSizeChanged { headerHeight = it.height }) { header() } }
        itemsIndexed(tracks, key = { _, t -> t.id }) { index, track ->
          val isSelected = track.id in selected
          TrackRow(
            track = track,
            number = index + 1,
            playing = track.mediaStoreId == playingId,
            selectionMode = selecting,
            selected = isSelected,
            onClick = {
              if (selecting) {
                selected = if (isSelected) selected - track.id else selected + track.id
              } else {
                if (track.mediaStoreId != playingId) actions.play(tracks, index, source) else actions.resume()
                actions.openPlayer()
              }
            },
            onLongClick = null,
          )
        }
      }
    }
    if (header != null) QuickReturnHeader(quickReturn, enabled = !selecting, content = header)
    if (!selecting) {
      val offset = if (header != null) 1 else 0
      FastScroller(
        state = listState,
        label = { i -> initialOf(tracks.getOrNull(i - offset)?.title) },
        modifier = Modifier.align(Alignment.TopEnd),
        bottomPadding = bottomPadding,
      )
    }
    if (selecting) {
      SelectionTopBar(
        count = selected.size,
        allSelected = selected.size == tracks.size,
        onSelectAll = { selected = if (selected.size == tracks.size) emptySet() else ids },
        onClose = clear,
        height = with(density) { headerHeight.toDp() }.coerceAtLeast(48.dp),
        modifier = Modifier.align(Alignment.TopCenter).background(MaterialTheme.colorScheme.background),
      )
    }
    AnimatedSelectionBar(visible = selecting, modifier = Modifier.align(Alignment.BottomCenter)) {
      val n = selected.size
      val playNextDone = stringResource(R.string.message_play_next, n)
      val queueDone = stringResource(R.string.message_added_to_queue, n)
      SelectionBottomBar(
        actions = listOfNotNull(
          BarAction(KanadeIcons.Play, stringResource(R.string.action_play)) {
            actions.play(selectedTracks(), 0, PlaySource("selection:${source.key}", source.title)); clear()
          },
          BarAction(KanadeIcons.Shuffle, stringResource(R.string.action_shuffle)) {
            actions.shufflePlay(selectedTracks(), PlaySource("selection:${source.key}", source.title)); clear()
          },
          BarAction(KanadeIcons.PlayNext, stringResource(R.string.action_play_next)) {
            actions.playNext(selectedTracks()); clear()
            scope.launch { snackbar.showMessage(playNextDone) }
          },
          BarAction(KanadeIcons.AddToQueue, stringResource(R.string.action_add_to_queue)) {
            actions.addToQueue(selectedTracks()); clear()
            scope.launch { snackbar.showMessage(queueDone) }
          },
          if (actions.canAddToPlaylist) {
            BarAction(KanadeIcons.AddToPlaylist, stringResource(R.string.action_add_to_playlist)) {
              actions.addToPlaylist(selectedTracks()); clear()
            }
          } else null,
        ),
      )
    }
  }
}

/** [keys]は一覧の順に並べ、一覧の項目のkeyと同じ値にする */
fun <K> Modifier.dragToSelect(
  state: LazyListState,
  keys: List<K>,
  currentSelection: () -> Set<K>,
  onStart: () -> Unit,
  onChange: (Set<K>) -> Unit,
  excludeEnd: Dp = 0.dp,
): Modifier = dragToSelect(
  keys = keys,
  keyAt = { o -> state.layoutInfo.visibleItemsInfo.firstOrNull { o.y.toInt() in it.offset until it.offset + it.size }?.key },
  scrollBy = { state.scrollBy(it) },
  currentSelection = currentSelection,
  onStart = onStart,
  onChange = onChange,
  excludeEnd = excludeEnd,
)

fun <K> Modifier.dragToSelect(
  state: LazyGridState,
  keys: List<K>,
  currentSelection: () -> Set<K>,
  onStart: () -> Unit,
  onChange: (Set<K>) -> Unit,
): Modifier = dragToSelect(
  keys = keys,
  keyAt = { o ->
    state.layoutInfo.visibleItemsInfo.firstOrNull {
      o.x.toInt() in it.offset.x until it.offset.x + it.size.width && o.y.toInt() in it.offset.y until it.offset.y + it.size.height
    }?.key
  },
  scrollBy = { state.scrollBy(it) },
  currentSelection = currentSelection,
  onStart = onStart,
  onChange = onChange,
  excludeEnd = 0.dp,
)

private fun <K> Modifier.dragToSelect(
  keys: List<K>,
  keyAt: (Offset) -> Any?,
  scrollBy: suspend (Float) -> Unit,
  currentSelection: () -> Set<K>,
  onStart: () -> Unit,
  onChange: (Set<K>) -> Unit,
  excludeEnd: Dp,
): Modifier = pointerInput(keys) {
  val pointer = this
  coroutineScope {
    val scope = this
    var anchor = -1
    var base = emptySet<K>()
    var adding = true
    var lastPosition = Offset.Zero
    var autoScroll: Job? = null
    val edge = 64.dp.toPx()

    fun indexAt(offset: Offset): Int? {
      val key = keyAt(offset) ?: return null
      return keys.indexOfFirst { it == key }.takeIf { it >= 0 }
    }

    fun select(position: Offset) {
      indexAt(position)?.let { j ->
        val range = keys.subList(minOf(anchor, j), maxOf(anchor, j) + 1).toSet()
        onChange(if (adding) base + range else base - range)
      }
    }

    fun speedAt(y: Float): Float = when {
      y < edge -> -(edge - y.coerceAtLeast(0f)) / edge * 40f
      y > pointer.size.height - edge -> (y.coerceAtMost(pointer.size.height.toFloat()) - (pointer.size.height - edge)) / edge * 40f
      else -> 0f
    }

    pointer.awaitEachGesture {
      val down = awaitFirstDown(requireUnconsumed = false)
      if (down.position.x > size.width - excludeEnd.toPx()) return@awaitEachGesture
      val longPress = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
      val i = indexAt(longPress.position) ?: return@awaitEachGesture
      anchor = i
      onStart()
      val id = keys[i]
      base = currentSelection()
      adding = id !in base
      onChange(if (adding) base + id else base - id)
      longPress.consume()

      // 一覧のスクロールより先に受け取るため、Initialで待つ
      while (true) {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        val change = event.changes.firstOrNull { it.id == down.id } ?: break
        if (!change.pressed) {
          change.consume()
          break
        }
        lastPosition = change.position
        select(lastPosition)
        change.consume()
        if (speedAt(lastPosition.y) != 0f && autoScroll?.isActive != true) {
          autoScroll = scope.launch {
            val started = System.currentTimeMillis()
            while (isActive) {
              val speed = speedAt(lastPosition.y)
              if (speed == 0f) break
              val boost = (1f + (System.currentTimeMillis() - started) / AUTO_SCROLL_RAMP_MS).coerceAtMost(AUTO_SCROLL_MAX_BOOST)
              scrollBy(speed * boost)
              select(lastPosition)
              delay(16)
            }
          }
        }
      }
      autoScroll?.cancel()
      anchor = -1
    }
  }
}

private const val AUTO_SCROLL_RAMP_MS = 800f

private const val AUTO_SCROLL_MAX_BOOST = 6f

@Composable
fun navigationBarHeight(): Dp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
