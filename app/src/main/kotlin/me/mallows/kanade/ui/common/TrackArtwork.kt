package me.mallows.kanade.ui.common

import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.scale
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.mallows.kanade.ui.icons.KanadeIcons

private object ThumbnailCache {
  // 大きさは画像のバイト数で数える。上限は、Androidの案内にならって、アプリが使えるメモリーの1/8
  private val bitmaps = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8).toInt()) {
    override fun sizeOf(key: String, value: Bitmap) = value.byteCount
  }
  private val missing = mutableSetOf<String>()

  fun get(key: String): Bitmap? = bitmaps.get(key)
  fun isMissing(key: String) = synchronized(missing) { key in missing }
  fun put(key: String, bitmap: Bitmap?) {
    if (bitmap == null) synchronized(missing) { missing += key } else bitmaps.put(key, bitmap)
  }
}

private class Loaded(val bitmap: Bitmap?)

@Composable
fun TrackArtwork(uri: String, size: Dp, modifier: Modifier = Modifier, cornerRadius: Dp = 6.dp, video: Boolean = false) {
  val context = LocalContext.current
  val px = with(LocalDensity.current) { size.roundToPx() }
  val key = "$uri@$px"
  // 読み込み中はnullにして、絵がない状態と分ける。読み込み中に音符を出すと、本物の絵が出る前に一瞬ちらつく
  val loaded by produceState<Loaded?>(
    initialValue = ThumbnailCache.get(key)?.let(::Loaded) ?: if (ThumbnailCache.isMissing(key)) Loaded(null) else null,
    key,
  ) {
    // 同じ場所で絵が変わったとき (カバーを変えたなど) に、前の絵のまま止まらないよう探し直す
    val cached = ThumbnailCache.get(key)
    if (cached != null || ThumbnailCache.isMissing(key)) {
      value = Loaded(cached)
      return@produceState
    }
    value = Loaded(withContext(Dispatchers.IO) {
      runCatching {
        if (uri.startsWith("file://")) decodeFile(uri.removePrefix("file://"), px)
        // MediaStoreにないファイル (外部のアプリから開いたもの) は縮小画像がないので、埋め込み画像を直接読む
        else if (uri.toUri().authority != MediaStore.AUTHORITY) decodeEmbedded(context, uri.toUri(), px)
        else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) context.contentResolver.loadThumbnail(uri.toUri(), Size(px, px), null)
        else if (video) decodeVideoFrame(context, uri.toUri(), px)
        else decodeEmbedded(context, uri.toUri(), px)
      }
        .getOrNull()
        .also { ThumbnailCache.put(key, it) }
    })
  }
  Box(
    modifier = modifier
      .size(size)
      .clip(RoundedCornerShape(cornerRadius))
      .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    contentAlignment = Alignment.Center,
  ) {
    val result = loaded
    val image = result?.bitmap
    if (image != null) {
      Image(
        bitmap = image.asImageBitmap(),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
    } else if (result != null) {
      Icon(
        imageVector = if (video) KanadeIcons.Video else KanadeIcons.MusicNote,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(size * 0.45f),
      )
    }
    if (video && size >= 36.dp) {
      Box(
        modifier = Modifier
          .align(Alignment.BottomEnd)
          .padding(3.dp)
          .size(size * 0.34f)
          .clip(CircleShape)
          .background(Color.Black.copy(alpha = 0.65f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(KanadeIcons.Play, contentDescription = null, tint = Color.White, modifier = Modifier.size(size * 0.2f))
      }
    }
  }
}

private fun decodeFile(path: String, px: Int): android.graphics.Bitmap? {
  val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
  android.graphics.BitmapFactory.decodeFile(path, bounds)
  var sample = 1
  while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= px) sample *= 2
  return android.graphics.BitmapFactory.decodeFile(path, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
}

private fun decodeEmbedded(context: android.content.Context, uri: android.net.Uri, px: Int): android.graphics.Bitmap? {
  val retriever = android.media.MediaMetadataRetriever()
  try {
    retriever.setDataSource(context, uri)
    val bytes = retriever.embeddedPicture ?: return null
    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= px) sample *= 2
    return android.graphics.BitmapFactory.decodeByteArray(
      bytes, 0, bytes.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample },
    )
  } finally {
    retriever.release()
  }
}

private fun decodeVideoFrame(context: android.content.Context, uri: android.net.Uri, px: Int): android.graphics.Bitmap? {
  val retriever = android.media.MediaMetadataRetriever()
  try {
    retriever.setDataSource(context, uri)
    // 先頭は真っ黒なことが多いので、1秒付近のフレームを使う
    val frame = retriever.getFrameAtTime(1_000_000, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: return null
    val scale = px.toFloat() / minOf(frame.width, frame.height)
    if (scale >= 1f) return frame
    return frame.scale((frame.width * scale).toInt().coerceAtLeast(1), (frame.height * scale).toInt().coerceAtLeast(1))
  } finally {
    retriever.release()
  }
}
