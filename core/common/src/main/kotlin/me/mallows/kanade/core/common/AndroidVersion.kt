package me.mallows.kanade.core.common

import android.os.Build

class AndroidVersion(val sdkInt: Int) {

  val usesReadMediaAudio: Boolean get() = sdkInt >= TIRAMISU

  val requiresNotificationPermission: Boolean get() = sdkInt >= TIRAMISU

  val hasDirectProfiles: Boolean get() = sdkInt >= TIRAMISU

  val hasBitPerfectApi: Boolean get() = sdkInt >= UPSIDE_DOWN_CAKE

  val hasBackgroundAudioHardening: Boolean get() = sdkInt >= ANDROID_17

  companion object {
    const val S = 31
    const val TIRAMISU = 33
    const val UPSIDE_DOWN_CAKE = 34
    const val ANDROID_17 = 37

    val current: AndroidVersion by lazy { AndroidVersion(Build.VERSION.SDK_INT) }
  }
}
