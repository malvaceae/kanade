package me.mallows.kanade.ui.player

import android.view.SurfaceView
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import me.mallows.kanade.core.data.db.TrackEntity
import me.mallows.kanade.playback.CurrentLyrics
import me.mallows.kanade.playback.LyricsMonitor
import me.mallows.kanade.playback.VideoFrame
import me.mallows.kanade.playback.VideoFrameMonitor
import me.mallows.kanade.playback.PlaybackEvent
import me.mallows.kanade.playback.PlaybackEvents
import me.mallows.kanade.playback.PlayerConnection
import me.mallows.kanade.playback.PlaySource
import me.mallows.kanade.playback.QueueState
import me.mallows.kanade.playback.PlayerState

@HiltViewModel
class PlayerViewModel @Inject constructor(
  private val connection: PlayerConnection,
  lyricsMonitor: LyricsMonitor,
  videoFrameMonitor: VideoFrameMonitor,
  playbackEvents: PlaybackEvents,
) : ViewModel() {

  val lyrics: StateFlow<CurrentLyrics?> = lyricsMonitor.current

  val videoFrame: StateFlow<VideoFrame> = videoFrameMonitor.frame


  val state: StateFlow<PlayerState> = connection.state
  val sleep: StateFlow<PlayerConnection.Sleep> = connection.sleep
  val queue: StateFlow<QueueState> = connection.queue

  fun setSleepTimer(minutes: Int, endOfTrack: Boolean) = connection.setSleepTimer(minutes, endOfTrack)

  init {
    connection.connect()
  }

  val source: StateFlow<PlaySource?> = connection.source

  val events: SharedFlow<PlaybackEvent> = playbackEvents.flow

  fun play(tracks: List<TrackEntity>, index: Int, source: PlaySource?) {
    val first = (index until tracks.size).firstOrNull { !tracks[it].excluded } ?: return
    val playable = tracks.filterNot { it.excluded }
    val start = first - tracks.take(first).count { it.excluded }
    connection.playTracks(playable.map { it.mediaStoreId }, start, source = source)
  }

  fun shufflePlay(tracks: List<TrackEntity>, source: PlaySource?) {
    val playable = tracks.filterNot { it.excluded }
    if (playable.isEmpty()) return
    connection.playTracks(playable.map { it.mediaStoreId }, playable.indices.random(), shuffle = true, source = source)
  }

  fun playNext(tracks: List<TrackEntity>) = connection.playNext(tracks.filterNot { it.excluded }.map { it.mediaStoreId })
  fun addToQueue(tracks: List<TrackEntity>) = connection.addToQueue(tracks.filterNot { it.excluded }.map { it.mediaStoreId })
  fun attachVideo(view: SurfaceView) = connection.attachVideo(view)
  fun detachVideo(view: SurfaceView) = connection.detachVideo(view)
  fun togglePlayPause() = connection.togglePlayPause()
  fun resume() = connection.resume()
  fun next() = connection.next()
  fun previous() = connection.previous()
  fun previousTrack() = connection.previousTrack()
  fun seekTo(positionMs: Long) = connection.seekTo(positionMs)

  fun currentPosition(mediaId: String?): Long? = connection.currentPosition(mediaId)
  fun setSpeed(speed: Float) = connection.setSpeed(speed)
  fun toggleShuffle() = connection.toggleShuffle()
  fun cycleRepeat() = connection.cycleRepeat()
}
