// Media3はFLACデコーダー拡張をMavenで配っていないので、同じ版のソースをここに置き、libFLAC (サブモジュール) と一緒にビルドする。
// Media3の版を上げたら、同じ版のソースで置き換える
plugins {
  alias(libs.plugins.android.library)
}

android {
  namespace = "androidx.media3.decoder.flac"
  compileSdk {
    version = release(37) { minorApiLevel = 2 }
  }
  ndkVersion = "30.0.16248370"
  defaultConfig {
    minSdk = 24
    consumerProguardFiles("consumer-rules.pro")
    // アプリと同じABIにする
    ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
    externalNativeBuild {
      cmake {
        arguments("-DWITH_OGG=OFF", "-DINSTALL_MANPAGES=OFF", "-DBUILD_PROGRAMS=OFF", "-DBUILD_EXAMPLES=OFF", "-DBUILD_TESTING=OFF", "-DBUILD_DOCS=OFF")
        targets("flacJNI")
      }
    }
  }
  externalNativeBuild {
    cmake {
      path = file("src/main/jni/CMakeLists.txt")
      version = "4.1.2"
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
}

dependencies {
  api(libs.media3.decoder)
  implementation(libs.media3.exoplayer)
  implementation(libs.androidx.annotation)
  compileOnly(libs.checker.qual)
  // 依存のクラスが参照するKotlinのアノテーション (MigrationStatus) を、javacが読めるようにする
  compileOnly(libs.kotlin.annotations.jvm)
}

// Media3のソースは手を加えずに使うので、Lintにはかけない
tasks.matching { it.name.startsWith("lint") }.configureEach { enabled = false }
