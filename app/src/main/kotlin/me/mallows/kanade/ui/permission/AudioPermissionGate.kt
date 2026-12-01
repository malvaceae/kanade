package me.mallows.kanade.ui.permission

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.mallows.kanade.R
import me.mallows.kanade.core.common.AndroidVersion
import me.mallows.kanade.ui.library.LibraryViewModel
import me.mallows.kanade.ui.player.MiniPlayer
import me.mallows.kanade.ui.player.PlayerViewModel

/** READ_MEDIA_*とPOST_NOTIFICATIONSはAPI 33の定数だが、値はコンパイル時に埋め込まれ、使う前に[AndroidVersion]で判定している */
@SuppressLint("InlinedApi")
object AudioPermissions {

  fun audio(version: AndroidVersion = AndroidVersion.current): String =
    if (version.usesReadMediaAudio) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

  fun request(version: AndroidVersion = AndroidVersion.current): Array<String> = buildList {
    add(audio(version))
    if (version.usesReadMediaAudio) add(Manifest.permission.READ_MEDIA_VIDEO)
    if (version.requiresNotificationPermission) add(Manifest.permission.POST_NOTIFICATIONS)
  }.toTypedArray()

  fun hasAudio(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, audio()) == PackageManager.PERMISSION_GRANTED

  fun needsVideo(context: Context, version: AndroidVersion = AndroidVersion.current): Boolean =
    version.usesReadMediaAudio &&
      ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) != PackageManager.PERMISSION_GRANTED
}

private const val VIDEO_ASKED_PREFS = "permission"
private const val VIDEO_ASKED_KEY = "video_asked"

/** READ_MEDIA_VIDEOはAPI 33の定数だが、値は埋め込まれ、[AudioPermissions.needsVideo]がAndroid 13以降でだけ真を返す */
@SuppressLint("InlinedApi")
@Composable
private fun AskVideoPermissionOnce(onGranted: () -> Unit) {
  val context = LocalContext.current
  val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) onGranted() }
  LaunchedEffect(Unit) {
    val prefs = context.getSharedPreferences(VIDEO_ASKED_PREFS, Context.MODE_PRIVATE)
    if (AudioPermissions.needsVideo(context) && !prefs.getBoolean(VIDEO_ASKED_KEY, false)) {
      prefs.edit { putBoolean(VIDEO_ASKED_KEY, true) }
      launcher.launch(Manifest.permission.READ_MEDIA_VIDEO)
    }
  }
}

@Composable
fun AudioPermissionGate(content: @Composable () -> Unit) {
  val context = LocalContext.current
  var granted by remember { mutableStateOf(AudioPermissions.hasAudio(context)) }
  // 拒否を重ねると確認画面がもう出ず、「許可する」を押しても何も起きないので、設定画面へ案内する
  var blocked by remember { mutableStateOf(false) }
  val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
    // 音楽の許可が反映されて画面が移ると、そこで動画の確認がもう一度出てしまうので、先に尋ねたことにする
    if (Manifest.permission.READ_MEDIA_VIDEO in result) {
      context.getSharedPreferences(VIDEO_ASKED_PREFS, Context.MODE_PRIVATE).edit { putBoolean(VIDEO_ASKED_KEY, true) }
    }
    granted = AudioPermissions.hasAudio(context)
    // 直後に許可されておらず、理由の説明も出せない (shouldShowRequestPermissionRationaleがfalse) なら、もう確認画面は出ない
    blocked = !granted && context.findActivity()?.let { !ActivityCompat.shouldShowRequestPermissionRationale(it, AudioPermissions.audio()) } == true
  }
  // 設定画面で許可して戻ってきた場合に反映する
  LifecycleResumeEffect(Unit) {
    granted = AudioPermissions.hasAudio(context)
    onPauseOrDispose { }
  }

  if (granted) {
    val library: LibraryViewModel = hiltViewModel()
    AskVideoPermissionOnce(onGranted = library::rescan)
    content()
  } else {
    // 外部のアプリから開いた音声ファイルは、ライブラリの権限がなくても再生できるので、止められるよう簡易プレイヤーを出す
    val player: PlayerViewModel = hiltViewModel()
    val state by player.state.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize()) {
      PermissionScreen(
        blocked = blocked,
        onRequest = { launcher.launch(AudioPermissions.request()) },
        onOpenSettings = {
          context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
              .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          )
        },
      )
      if (state.isExternal) {
        MiniPlayer(
          state = state,
          onOpen = {},
          onTogglePlay = player::togglePlayPause,
          modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 8.dp),
        )
      }
    }
  }
}

@Composable
private fun PermissionScreen(blocked: Boolean, onRequest: () -> Unit, onOpenSettings: () -> Unit) {
  Column(
    modifier = Modifier
      .fillMaxSize()
      .safeDrawingPadding()
      .padding(32.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    horizontalAlignment = Alignment.Start,
  ) {
    Text(stringResource(R.string.permission_title), style = MaterialTheme.typography.headlineSmall)
    Text(
      stringResource(
        if (AndroidVersion.current.requiresNotificationPermission) R.string.permission_body_with_notification
        else R.string.permission_body,
      ),
      style = MaterialTheme.typography.bodyLarge,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (blocked) {
      Button(onClick = onOpenSettings) { Text(stringResource(R.string.permission_open_settings)) }
    } else {
      Button(onClick = onRequest) { Text(stringResource(R.string.permission_allow)) }
    }
  }
}

private fun Context.findActivity(): Activity? = generateSequence(this) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()
