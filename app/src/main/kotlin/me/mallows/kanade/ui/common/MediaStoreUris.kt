package me.mallows.kanade.ui.common

import android.content.ContentUris
import android.provider.MediaStore

fun audioUri(mediaStoreId: Long): String =
  ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, mediaStoreId).toString()
