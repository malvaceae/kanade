package me.mallows.kanade.ui.about

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.mallows.kanade.R
import me.mallows.kanade.ui.selection.navigationBarHeight

private const val APACHE = "Apache License 2.0"
private const val BSD = "BSD 3-Clause License"

private val LIBRARIES = listOf(
  Triple("Kotlin, kotlinx.coroutines, kotlinx.serialization", "JetBrains s.r.o.", APACHE),
  Triple("AndroidX (Activity, Compose, Core, DataStore, Lifecycle, Navigation 3, Palette, Room)", "The Android Open Source Project", APACHE),
  Triple("AndroidX Media3 (ExoPlayer, Session, FLAC decoder)", "The Android Open Source Project", APACHE),
  Triple("Dagger / Hilt", "The Dagger Authors", APACHE),
  Triple("Guava", "The Guava Authors", APACHE),
  Triple("libFLAC", "Josh Coalson, Xiph.Org Foundation", BSD),
  Triple("Reorderable", "Calvin Liang", APACHE),
  Triple("Timber", "Jake Wharton", APACHE),
)

@Composable
fun LicensesScreen(onBack: () -> Unit) {
  val res = LocalResources.current
  val licenses = remember {
    listOf(
      APACHE to res.openRawResource(R.raw.apache_license_2_0).bufferedReader().use { it.readText() },
      "$BSD (libFLAC)" to res.openRawResource(R.raw.libflac_license).bufferedReader().use { it.readText() },
    )
  }
  Column(Modifier.fillMaxSize().statusBarsPadding()) {
    AboutHeader(stringResource(R.string.licenses_title), onBack)
    LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp + navigationBarHeight())) {
      item {
        Text(
          stringResource(R.string.licenses_intro),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(vertical = 8.dp),
        )
      }
      items(LIBRARIES) { (name, author, license) ->
        Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
          Text(name, style = MaterialTheme.typography.bodyLarge)
          Text("$author · $license", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
      items(licenses) { (title, text) ->
        HorizontalDivider(Modifier.padding(vertical = 16.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(bottom = 8.dp))
        Text(
          text,
          style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 15.sp),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}
