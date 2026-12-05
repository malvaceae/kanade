package me.mallows.kanade.update

import android.content.Context
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.model.ActivityResult
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.UpdateAvailability
import com.google.android.play.core.ktx.requestAppUpdateInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import timber.log.Timber

enum class UpdateEvent { UP_TO_DATE, FAILED }

private const val PLAY_STORE = "com.android.vending"

/** Google Play以外 (GitHubのAPKなど) から入れたときは、Playに問い合わせても更新は届かない */
fun installedFromPlay(context: Context): Boolean = runCatching {
  val pm = context.packageManager
  val installer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
    pm.getInstallSourceInfo(context.packageName).installingPackageName
  } else {
    // getInstallSourceInfoはAndroid 11からなので、それより前は古いAPIを使うしかない
    @Suppress("DEPRECATION")
    pm.getInstallerPackageName(context.packageName)
  }
  installer == PLAY_STORE
}.getOrDefault(false)

/**
 * Google Playの即時の更新。メニューから確かめたときだけPlayに問い合わせ、Playの画面でダウンロードして入れ、開き直す。
 * Activityの `onCreate` で作る (結果を受け取る仕組みは、Activityが始まる前に登録する必要がある)。
 */
class PlayUpdates(private val activity: ComponentActivity) {

  private val manager = AppUpdateManagerFactory.create(activity)
  private val options = AppUpdateOptions.defaultOptions(AppUpdateType.IMMEDIATE)

  private val _events = Channel<UpdateEvent>(Channel.BUFFERED)
  val events: Flow<UpdateEvent> = _events.receiveAsFlow()

  private var started = false

  private val launcher = activity.registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
    if (result.resultCode == ActivityResult.RESULT_IN_APP_UPDATE_FAILED) _events.trySend(UpdateEvent.FAILED)
  }

  init {
    activity.lifecycle.addObserver(object : DefaultLifecycleObserver {
      // 更新の途中でホームに出るとPlayの画面は閉じるが、更新は裏で続くので、戻ったら出し直す
      override fun onResume(owner: LifecycleOwner) {
        if (!started) return
        activity.lifecycleScope.launch {
          val info = info() ?: return@launch
          if (info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS) {
            startFlow(info)
          } else {
            started = false
          }
        }
      }
    })
  }

  fun check() {
    activity.lifecycleScope.launch {
      val info = info()
      when {
        info == null -> _events.send(UpdateEvent.FAILED)
        info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS -> startFlow(info)
        info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE && info.isUpdateTypeAllowed(options) -> startFlow(info)
        info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE -> _events.send(UpdateEvent.FAILED)
        else -> _events.send(UpdateEvent.UP_TO_DATE)
      }
    }
  }

  private fun startFlow(info: AppUpdateInfo) {
    started = manager.startUpdateFlowForResult(info, launcher, options)
    if (!started) Timber.w("更新の画面を出せませんでした")
  }

  private suspend fun info(): AppUpdateInfo? = try {
    manager.requestAppUpdateInfo()
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    Timber.w(e, "更新を確かめられませんでした")
    null
  }
}
