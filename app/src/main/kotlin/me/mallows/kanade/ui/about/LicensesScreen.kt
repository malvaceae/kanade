package me.mallows.kanade.ui.about

import androidx.annotation.RawRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.mallows.kanade.R
import me.mallows.kanade.ui.selection.navigationBarHeight

enum class License(val title: String, @param:RawRes val text: Int) {
  APACHE("Apache License 2.0", R.raw.apache_license_2_0),
  BSD("BSD 3-Clause License", R.raw.libflac_license),
}

private class Library(val name: String, val author: String, val license: License)

private val LIBRARIES = listOf(
  Library("Kotlin, kotlinx.coroutines, kotlinx.serialization", "JetBrains s.r.o.", License.APACHE),
  Library("AndroidX (Activity, Compose, Core, DataStore, Lifecycle, Navigation 3, Palette, Room)", "The Android Open Source Project", License.APACHE),
  Library("AndroidX Media3 (ExoPlayer, Session, FLAC decoder)", "The Android Open Source Project", License.APACHE),
  Library("Dagger / Hilt", "The Dagger Authors", License.APACHE),
  Library("Guava", "The Guava Authors", License.APACHE),
  Library("libFLAC", "Josh Coalson, Xiph.Org Foundation", License.BSD),
  Library("Reorderable", "Calvin Liang", License.APACHE),
  Library("Timber", "Jake Wharton", License.APACHE),
)

@Composable
fun LicensesScreen(onBack: () -> Unit, onOpen: (License) -> Unit) {
  Column(Modifier.fillMaxSize().statusBarsPadding()) {
    AboutHeader(stringResource(R.string.licenses_title), onBack)
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp + navigationBarHeight())) {
      item {
        Text(
          stringResource(R.string.licenses_intro),
          style = MaterialTheme.typography.bodyMedium,
          modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
      }
      items(LIBRARIES) { library ->
        Column(Modifier.fillMaxWidth().clickable { onOpen(library.license) }.padding(horizontal = 20.dp, vertical = 10.dp)) {
          Text(library.name, style = MaterialTheme.typography.bodyLarge)
          Text(
            "${library.author} · ${library.license.title}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
fun LicenseTextScreen(license: License, onBack: () -> Unit) {
  val res = LocalResources.current
  val paragraphs = remember(license) { reflow(res.openRawResource(license.text).bufferedReader().use { it.readText() }) }
  Column(Modifier.fillMaxSize().statusBarsPadding()) {
    AboutHeader(license.title, onBack)
    LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp + navigationBarHeight())) {
      items(paragraphs) { Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 12.dp)) }
    }
  }
}

/** 原文は80桁ほどで折り返してある。50文字に満たない行は見出しや著作権の表示なので、改行を残す */
private fun reflow(text: String): List<String> =
  text.trim().split(Regex("\\n\\s*\\n")).map { paragraph ->
    val lines = paragraph.lines().map { it.trim() }.filter { it.isNotEmpty() }
    buildString {
      lines.forEachIndexed { i, line ->
        append(line)
        if (i < lines.lastIndex) append(if (line.length < 50) '\n' else ' ')
      }
    }.replace(Regex(" {2,}"), " ")
  }
