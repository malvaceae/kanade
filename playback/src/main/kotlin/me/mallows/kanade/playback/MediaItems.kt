package me.mallows.kanade.playback

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import me.mallows.kanade.core.data.db.TrackEntity

const val EXTRA_QUEUED = "me.mallows.kanade.QUEUED"

fun TrackEntity.toMediaItem(queued: Boolean = false): MediaItem =
  MediaItem.Builder()
    .setMediaId(mediaStoreId.toString())
    .setUri(uri)
    .setMimeType(mime)
    .setMediaMetadata(
      MediaMetadata.Builder()
        .setTitle(title)
        .setArtist(artist)
        .setAlbumTitle(album)
        .setAlbumArtist(albumArtist)
        .setTrackNumber(trackNo)
        .setDiscNumber(discNo)
        .setDurationMs(durationMs)
        .setIsBrowsable(false)
        .setIsPlayable(true)
        .apply { if (queued) setExtras(Bundle().apply { putBoolean(EXTRA_QUEUED, true) }) }
        .build()
    )
    .build()

/** IDだけの要求。再生サービス側で[toMediaItem]に置き換える */
fun mediaItemRequest(mediaStoreId: Long, queued: Boolean = false): MediaItem =
  MediaItem.Builder()
    .setMediaId(mediaStoreId.toString())
    .apply {
      if (queued) {
        setRequestMetadata(
          MediaItem.RequestMetadata.Builder().setExtras(Bundle().apply { putBoolean(EXTRA_QUEUED, true) }).build()
        )
      }
    }
    .build()

val MediaItem.isQueuedRequest: Boolean get() = requestMetadata.extras?.getBoolean(EXTRA_QUEUED) == true

val MediaItem.isQueued: Boolean get() = mediaMetadata.extras?.getBoolean(EXTRA_QUEUED) == true

/** 数字にならないので、mediaIdを数字として読む処理 (対象外の曲を飛ばす・再生回数を数える) の対象にならない */
const val EXTERNAL_ID_PREFIX = "ext:"

val MediaItem.isExternal: Boolean get() = mediaId.startsWith(EXTERNAL_ID_PREFIX)

fun externalMediaItem(uri: Uri, displayName: String?, mimeType: String?): MediaItem =
  MediaItem.Builder()
    .setMediaId(EXTERNAL_ID_PREFIX + uri)
    .setUri(uri)
    .setMimeType(mimeType?.takeUnless { it == "application/octet-stream" || it.endsWith("/*") })
    .setMediaMetadata(
      MediaMetadata.Builder()
        .setTitle(displayName?.substringBeforeLast('.', displayName)?.takeIf { it.isNotBlank() } ?: displayName ?: uri.lastPathSegment)
        .setIsBrowsable(false)
        .setIsPlayable(true)
        .build()
    )
    .build()
