# Kanade

Android向けのローカル音楽プレイヤーです。端末内の音楽ファイルと動画ファイルを再生します。

## 主な機能

- **再生**: ギャップレス再生、シャッフル、リピート、スリープタイマー、再生速度の変更。通知、ロック画面、Bluetooth機器から操作できる
- **出力**: 24bitと32bitの音源は、そのままの精度で出力する。Android 14以降は、USB DACへビットパーフェクトで出力できる
- **イコライザー**: 10バンド、プリセット、プリアンプ、低音と高音、リミッター。出力先ごとに設定を分けられる
- **音量と左右**: バランス、モノラル、ReplayGain
- **ライブラリ**: すべての曲・アルバム・アーティスト・フォルダ・ジャンル・プレイリストから探せる。最近追加した曲、最近再生した曲、よく再生する曲の一覧と、検索もある
- **スキャン対象のフォルダ**: 読み込むフォルダを選べる (内部ストレージとSDカード。初期値は「Music」と「Movies」)。最初の起動で自動で読み込み、あとは右上の︙の「再スキャン」で読み直す
- **複数選択**: 曲・アルバム・アーティスト・プレイリストなどを長押しで選び、まとめて再生・追加できる
- **再生キュー**: 「次に再生」と「キューに追加」、ドラッグでの並べ替え
- **プレイリスト**: 作成と編集、ドラッグでの並べ替え、まとめて移動、元に戻す、重複の確認 (アーティスト・曲名・長さが同じ曲)
- **歌詞**: 曲に埋め込まれた歌詞を表示する。時刻つきの歌詞は、今の行を追いかける
- **動画**: 端末内の動画も、音楽と同じライブラリ・再生キュー・イコライザーで再生する。バックグラウンドでは音声だけで再生を続ける
- **ファイラーから開く**: ファイラーの「このアプリで開く」で渡された音声と動画を、ライブラリに入れずに再生する
- **固定のメニュー**: どの画面からでも、ライブラリ・イコライザー・検索・再生キューへ移れる。縦向きでは画面の下、横向きでは画面の左に出る
- **横向きの表示**: プレイヤーは、アートワークと操作を左右に並べる。長い一覧では、少し上へ戻すだけで、件数や並べ替えの行が現れる
- **バックアップ**: 設定、イコライザーのプリセット、プレイリストを書き出して、あとで復元できる

## 対応環境

Android 7.0 (API 24) ~ Android 17 (API 37)

## インストール

[Google Play](https://play.google.com/store/apps/details?id=me.mallows.kanade)から入れられます。

APKを直接入れる場合は、[Releases](../../releases)からダウンロードして、端末で開きます。提供元不明のアプリのインストールを許可する必要があります。

## ビルド

FLACのデコーダーに使うlibFLACは、gitのサブモジュールです。クローンするときは、サブモジュールも取ってきます。ビルドにはJDK 17とAndroid NDKが必要です。

```
git clone --recurse-submodules https://github.com/malvaceae/kanade.git
cd kanade
./gradlew :app:assembleDebug
```

クローン済みの場合は、`git submodule update --init` でサブモジュールを取ってきます。

署名したリリース版をビルドするには、`~/.gradle/gradle.properties` に鍵の場所とパスワードを書きます。この設定はリポジトリに入れません。

```
kanade.release.storeFile=/path/to/kanade-release.jks
kanade.release.keyAlias=kanade
kanade.release.storePassword=...
```

書かれていない場合、リリース版は署名せずにビルドします。

## 技術スタック

Kotlin、Jetpack Compose、AndroidX Media3 (ExoPlayer)、libFLAC、Room、Hilt

## ライセンス

[Apache License 2.0](LICENSE)

次のものは、それぞれのライセンスに従います。

- `decoder-flac/src/main/jni` のJNIのコードは、AndroidX Media3から取り込んだもので、Apache License 2.0です。
- サブモジュールのlibFLACは、[Xiph.OrgのBSD系ライセンス](https://github.com/xiph/flac/blob/master/COPYING.Xiph)です。
