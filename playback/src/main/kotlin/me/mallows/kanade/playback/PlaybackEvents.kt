package me.mallows.kanade.playback

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

enum class PlaybackEvent {
  FILE_NOT_FOUND,
  UNPLAYABLE,
  EXTERNAL_UNPLAYABLE,
  ERROR,
}

@Singleton
class PlaybackEvents @Inject constructor() {
  private val events = MutableSharedFlow<PlaybackEvent>(extraBufferCapacity = 8)
  val flow: SharedFlow<PlaybackEvent> = events.asSharedFlow()

  fun emit(event: PlaybackEvent) {
    events.tryEmit(event)
  }
}
