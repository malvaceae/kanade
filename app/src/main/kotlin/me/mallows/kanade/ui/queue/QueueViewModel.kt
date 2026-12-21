package me.mallows.kanade.ui.queue

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import me.mallows.kanade.core.data.library.LibraryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow
import me.mallows.kanade.core.domain.reorder.IndexReorder
import me.mallows.kanade.playback.PlayerConnection
import me.mallows.kanade.playback.QueueState
import me.mallows.kanade.ui.playlist.Undo

/** 位置は今の曲の後ろでの0始まり */
@HiltViewModel
class QueueViewModel @Inject constructor(
  private val connection: PlayerConnection,
  library: LibraryRepository,
) : ViewModel() {

  val excluded: StateFlow<Set<Long>> = library.excludedIds.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

  val queue: StateFlow<QueueState> = connection.queue

  fun playAt(position: Int) {
    val item = queue.value.upcoming.getOrNull(position) ?: return
    connection.playAt(item.index)
  }

  fun resume() = connection.resume()

  private suspend fun apply(order: List<Int>): Undo? {
    if (IndexReorder.isIdentity(order)) return null
    val inverse = connection.reorderUpcoming(order) ?: return null
    return { connection.reorderUpcoming(inverse) }
  }

  private val size get() = queue.value.upcoming.size

  suspend fun moveBlock(selected: Set<Int>, slot: Int): Undo? = apply(IndexReorder.moveBlock(size, selected, slot))
  suspend fun moveToTop(selected: Set<Int>): Undo? = apply(IndexReorder.moveToTop(size, selected))
  suspend fun moveToBottom(selected: Set<Int>): Undo? = apply(IndexReorder.moveToBottom(size, selected))

  fun clear(onCleared: (Undo) -> Unit) = connection.clearQueue(onCleared)

  suspend fun remove(selected: Set<Int>): Undo {
    val removed = connection.removeUpcoming(selected)
    return { connection.restoreUpcoming(removed) }
  }
}
