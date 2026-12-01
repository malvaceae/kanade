package me.mallows.kanade.core.data.playlist

import me.mallows.kanade.core.data.db.TrackEntity

/** 同じ曲の別のファイルや別の形式で入れたものも、重複とみなす */
data class DuplicateKey(val artist: String, val title: String, val seconds: Long)

val TrackEntity.duplicateKey: DuplicateKey get() = DuplicateKey(artist.orEmpty(), title, durationMs / 1000)
