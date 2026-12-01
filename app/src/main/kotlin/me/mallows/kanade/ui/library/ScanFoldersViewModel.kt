package me.mallows.kanade.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import me.mallows.kanade.core.data.library.LibraryRepository
import me.mallows.kanade.core.domain.folder.ScanFolder
import me.mallows.kanade.core.domain.folder.normalize

@HiltViewModel
class ScanFoldersViewModel @Inject constructor(
  private val library: LibraryRepository,
) : ViewModel() {

  private val _selected = MutableStateFlow<List<ScanFolder>?>(null)
  val selected: StateFlow<List<ScanFolder>?> = _selected.asStateFlow()

  private val _counts = MutableStateFlow<Map<ScanFolder, Int>>(emptyMap())
  val counts: StateFlow<Map<ScanFolder, Int>> = _counts.asStateFlow()

  val volumeLabels: Map<String, String> by lazy { library.volumeLabels() }

  init {
    viewModelScope.launch {
      set(normalize(library.scanFolders()))
    }
  }

  private fun set(folders: List<ScanFolder>) {
    _selected.value = folders.sortedWith(
      compareBy<ScanFolder>({ it.volume != ScanFolder.PRIMARY }, { it.volume.lowercase() }, { it.relativePath.lowercase() }),
    )
    viewModelScope.launch { _counts.value = library.trackCounts(folders) }
  }

  enum class AddResult { ADDED, ALREADY_INCLUDED }

  fun add(folder: ScanFolder): AddResult {
    val current = _selected.value.orEmpty()
    if (current.any { it.contains(folder.volume, folder.relativePath) }) return AddResult.ALREADY_INCLUDED
    set(normalize(current + folder))
    return AddResult.ADDED
  }

  fun remove(folder: ScanFolder) {
    set(_selected.value.orEmpty() - folder)
  }

  fun save() {
    val folders = _selected.value ?: return
    library.launchInBackground { library.setScanFolders(folders) }
  }
}
