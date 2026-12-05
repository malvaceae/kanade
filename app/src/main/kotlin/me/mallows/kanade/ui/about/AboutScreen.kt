package me.mallows.kanade.ui.about

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.mallows.kanade.R
import me.mallows.kanade.ui.icons.KanadeIcons
import me.mallows.kanade.ui.selection.navigationBarHeight
import me.mallows.kanade.update.PlayUpdates

@Composable
fun AboutScreen(onBack: () -> Unit, onPrivacyPolicy: () -> Unit, onLicenses: () -> Unit, updates: PlayUpdates? = null) {
  val context = LocalContext.current
  val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty() }
  val icon = remember { AppIcon.current(context) }
  Column(Modifier.fillMaxSize().statusBarsPadding()) {
    AboutHeader(stringResource(R.string.about_title), onBack) {
      if (updates != null) UpdateMenu(updates)
    }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 24.dp + navigationBarHeight())) {
      Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(96.dp).clip(CircleShape)) {
          // 絵は108dpのうち見える範囲が72dpなので、1.5倍に拡大する
          Image(
            painter = painterResource(icon.art),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(96.dp).graphicsLayer { scaleX = 1.5f; scaleY = 1.5f },
          )
        }
        Text(
          stringResource(R.string.app_name),
          style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
          modifier = Modifier.padding(top = 12.dp),
        )
        Text(
          stringResource(R.string.about_version, version),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(top = 4.dp),
        )
      }
      HorizontalDivider()
      AboutLink(stringResource(R.string.privacy_policy_title), onPrivacyPolicy)
      HorizontalDivider()
      AboutLink(stringResource(R.string.licenses_title), onLicenses)
      HorizontalDivider()
    }
  }
}

@Composable
private fun AboutLink(text: String, onClick: () -> Unit) {
  Text(
    text,
    style = MaterialTheme.typography.bodyLarge,
    modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 16.dp),
  )
}

@Composable
private fun UpdateMenu(updates: PlayUpdates) {
  val downloaded by updates.downloaded.collectAsStateWithLifecycle()
  var open by remember { mutableStateOf(false) }
  Box {
    IconButton(onClick = { open = true }) { Icon(KanadeIcons.More, contentDescription = stringResource(R.string.action_more)) }
    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
      if (downloaded) {
        DropdownMenuItem(text = { Text(stringResource(R.string.update_restart)) }, onClick = { open = false; updates.complete() })
      } else {
        DropdownMenuItem(text = { Text(stringResource(R.string.update_check)) }, onClick = { open = false; updates.check() })
      }
    }
  }
}

@Composable
internal fun AboutHeader(title: String, onBack: () -> Unit, actions: @Composable () -> Unit = {}) {
  Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    IconButton(onClick = onBack) { Icon(KanadeIcons.Back, contentDescription = stringResource(R.string.action_back)) }
    Text(
      title,
      style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
      modifier = Modifier.padding(start = 4.dp).weight(1f),
    )
    actions()
  }
}
