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
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import com.google.android.play.core.ktx.requestAppUpdateInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import timber.log.Timber

enum class UpdateEvent { DOWNLOADED, UP_TO_DATE, DOWNLOADING, FAILED }

private const val PLAY_STORE = "com.android.vending"

// Playの自動更新で数日のうちに入る人には出さず、しばらく入らないままの人にだけ起動時に知らせる
private const val OFFER_AFTER_DAYS = 7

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
 * Google Playの柔軟な更新。新しい版がしばらく入らないままなら起動したときにPlayの画面を出し、ダウンロードが済んだら前面に戻るたびに知らせる。
 * Activityの `onCreate` で作る (結果を受け取る仕組みは、Activityが始まる前に登録する必要がある)。
 */
class PlayUpdates(private val activity: ComponentActivity, checkAtLaunch: Boolean) {

  private val manager = AppUpdateManagerFactory.create(activity)
  private val launcher = activity.registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {}
  private val options = AppUpdateOptions.defaultOptions(AppUpdateType.FLEXIBLE)
  private var offerPending = checkAtLaunch

  private val _downloaded = MutableStateFlow(false)
  val downloaded: StateFlow<Boolean> = _downloaded.asStateFlow()

  private val _events = Channel<UpdateEvent>(Channel.BUFFERED)
  val events: Flow<UpdateEvent> = _events.receiveAsFlow()

  private val listener = InstallStateUpdatedListener { state ->
    if (state.installStatus() == InstallStatus.DOWNLOADED) onDownloaded()
  }

  init {
    activity.lifecycle.addObserver(object : DefaultLifecycleObserver {
      override fun onCreate(owner: LifecycleOwner) = manager.registerListener(listener)

      override fun onResume(owner: LifecycleOwner) {
        val offer = offerPending
        offerPending = false
        activity.lifecycleScope.launch {
          val info = info() ?: return@launch
          if (info.installStatus() == InstallStatus.DOWNLOADED) {
            onDownloaded()
          } else if (offer && (info.clientVersionStalenessDays() ?: -1) >= OFFER_AFTER_DAYS && info.canStartFlexible()) {
            startFlow(info)
          }
        }
      }

      override fun onDestroy(owner: LifecycleOwner) = manager.unregisterListener(listener)
    })
  }

  fun check() {
    activity.lifecycleScope.launch {
      val info = info()
      when {
        info == null -> _events.send(UpdateEvent.FAILED)
        info.installStatus() == InstallStatus.DOWNLOADED -> onDownloaded()
        info.installStatus() == InstallStatus.PENDING || info.installStatus() == InstallStatus.DOWNLOADING ->
          _events.send(UpdateEvent.DOWNLOADING)
        info.canStartFlexible() -> startFlow(info)
        info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE -> _events.send(UpdateEvent.FAILED)
        else -> _events.send(UpdateEvent.UP_TO_DATE)
      }
    }
  }

  /** 入れ終わると、Playがアプリを再起動する */
  fun complete() {
    manager.completeUpdate()
  }

  private fun onDownloaded() {
    _downloaded.value = true
    _events.trySend(UpdateEvent.DOWNLOADED)
  }

  private fun AppUpdateInfo.canStartFlexible(): Boolean =
    updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE &&
      installStatus() != InstallStatus.PENDING &&
      installStatus() != InstallStatus.DOWNLOADING &&
      isUpdateTypeAllowed(options)

  private fun startFlow(info: AppUpdateInfo) {
    if (!manager.startUpdateFlowForResult(info, launcher, options)) Timber.w("更新の画面を出せませんでした")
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
