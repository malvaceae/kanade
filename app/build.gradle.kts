plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.ksp)
  alias(libs.plugins.hilt)
}

android {
  namespace = "me.mallows.kanade"
  // Compose 1.13は37.1以上でのコンパイルを求める (targetSdkは37のまま)
  compileSdk {
    version = release(37) { minorApiLevel = 2 }
  }
  // libFLACからデバッグ情報を取り除くのに使う。decoder-flacと同じ版にする
  ndkVersion = "30.0.16248370"
  defaultConfig {
    applicationId = "me.mallows.kanade"
    minSdk = 24
    targetSdk = 37
    versionCode = 26
    versionName = "3.7.2"
    // 32bitのx86は入れない (実機はARM、エミュレーターはx86_64で足りる)
    ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
  }

  // 鍵の場所とパスワードは `~/.gradle/gradle.properties` に書く。無ければ署名しない (CIなど)
  val releaseStoreFile = providers.gradleProperty("kanade.release.storeFile").orNull
  signingConfigs {
    if (releaseStoreFile != null) {
      create("release") {
        storeFile = file(releaseStoreFile)
        storePassword = providers.gradleProperty("kanade.release.storePassword").get()
        keyAlias = providers.gradleProperty("kanade.release.keyAlias").get()
        // PKCS12の鍵は、鍵のパスワードがキーストアのパスワードと同じ
        keyPassword = providers.gradleProperty("kanade.release.keyPassword").orElse(providers.gradleProperty("kanade.release.storePassword")).get()
      }
    }
  }

  buildTypes {
    release {
      signingConfig = signingConfigs.findByName("release")
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  buildFeatures {
    compose = true
    aidl = false
    buildConfig = false
    shaders = false
  }

  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
  }
}

kotlin {
  jvmToolchain(17)
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)
  androidTestImplementation(composeBom)

  implementation(project(":core:common"))
  implementation(project(":core:data"))
  implementation(project(":playback"))

  implementation(libs.timber)

  implementation(libs.hilt.android)
  ksp(libs.hilt.compiler)
  implementation(libs.hilt.lifecycle.viewmodel.compose)

  implementation(libs.androidx.palette)

  implementation(libs.reorderable)

  implementation(libs.play.app.update.ktx)

  implementation(project(":core:domain"))

  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.activity.compose)

  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)

  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  debugImplementation(libs.androidx.compose.ui.tooling)
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  debugImplementation(libs.androidx.compose.ui.test.manifest)

  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)

  androidTestImplementation(libs.androidx.test.core)
  androidTestImplementation(libs.androidx.test.ext.junit)
  androidTestImplementation(libs.androidx.test.runner)
  androidTestImplementation(libs.androidx.test.espresso.core)

  implementation(libs.androidx.navigation3.ui)
  implementation(libs.androidx.navigation3.runtime)
  implementation(libs.androidx.lifecycle.viewmodel.navigation3)
}
