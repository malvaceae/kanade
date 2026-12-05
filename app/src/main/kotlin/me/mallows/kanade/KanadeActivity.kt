package me.mallows.kanade

import android.graphics.Color
import android.os.Bundle
import me.mallows.kanade.playback.PlaybackService
import androidx.compose.runtime.mutableStateOf
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import me.mallows.kanade.playback.PlayerConnection
import me.mallows.kanade.ui.theme.KanadeTheme
import me.mallows.kanade.update.PlayUpdates
import me.mallows.kanade.update.installedFromPlay

@AndroidEntryPoint
class KanadeActivity : ComponentActivity() {

  @Inject lateinit var player: PlayerConnection

  private val openPlayer = mutableStateOf(false)

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    if (intent.getBooleanExtra(PlaybackService.EXTRA_OPEN_PLAYER, false)) openPlayer.value = true
    openExternal(intent)
  }

  private fun openExternal(intent: Intent) {
    if (intent.action != Intent.ACTION_VIEW) return
    val uri = intent.data ?: return
    player.connect()
    player.playExternal(uri, displayName(uri), intent.type)
    openPlayer.value = true
  }

  private fun displayName(uri: Uri): String? = runCatching {
    contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
      if (c.moveToFirst()) c.getString(0) else null
    }
  }.getOrNull() ?: uri.lastPathSegment

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    if (savedInstanceState == null && intent?.getBooleanExtra(PlaybackService.EXTRA_OPEN_PLAYER, false) == true) {
      openPlayer.value = true
    }
    // 作り直し (回転など) で、同じファイルを開き直さない
    if (savedInstanceState == null) intent?.let(::openExternal)
    val updates = if (installedFromPlay(this)) PlayUpdates(this, checkAtLaunch = savedInstanceState == null) else null
    // テーマがダークだけなので、バーのアイコンは明るい色にする
    val style = SystemBarStyle.dark(Color.TRANSPARENT)
    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    setContent {
      KanadeTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
          MainNavigation(openPlayerRequest = openPlayer, updates = updates)
        }
      }
    }
  }
}
