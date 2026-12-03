# AGENTS.md

このリポジトリで作業するエージェント向けの決まりです。

## プロジェクト

Kanadeは、Android向けのローカル音楽プレイヤーです。端末内の音楽と動画を再生します。機能の一覧は `README.md` にあります。

## モジュール

| モジュール | 中身 |
| --- | --- |
| `:app` | 画面、ViewModel、画面の行き来。Jetpack ComposeとNavigation 3を使う |
| `:playback` | 再生サービス、アプリとの接続、出力先の切り替え、スリープタイマー。再生サービスはMedia3の `MediaSessionService` |
| `:audio-engine` | イコライザー、ReplayGain、ディザーなどの音声処理 |
| `:decoder-flac` | libFLACを使うFLACのデコーダー (JNIのコードはMedia3から取り込んだもの) |
| `:core:data` | Room、DataStore、MediaStoreの読み込み、プレイリスト、バックアップ |
| `:core:domain` | Androidに依存しない処理 (歌詞、M3U、並べ替え、フォルダの判定など) |
| `:core:common` | モジュール間で共通の小さな部品 |

- libFLACは、`decoder-flac/src/main/jni/libflac` にあるgitのサブモジュールです。中のファイルは書き換えません。
- 画面の文言は `app/src/main/res/values/strings.xml` に書きます。日本語だけです。
- プライバシーポリシーの原文は `app/src/main/res/raw/privacy_policy.html` です。アプリの画面とWebページの両方に使います。権限、保存するデータ、端末の外へ出るデータを変えたときは、ポリシーも直します。
- Google Playの掲載情報 (説明文、アイコン、スクリーンショットなど) は `fastlane/metadata/android/ja-JP/` に、アプリのアイコンの元の絵 (SVG) は `app/art/` にあります。

## ビルドとテスト

```
./gradlew :app:assembleDebug
./gradlew testDebugUnitTest lintDebug
```

- JDK 17とAndroid NDKが必要です。
- Kotlinの警告はエラーになります。設定は、ルートの `build.gradle.kts` にあります。警告を抑えて通すのではなく、原因を直します。
- 変更したら、少なくともビルドと単体テストを通します。画面や再生の変更は、エミュレーターか実機で動きを確かめます。
- 署名したリリース版は、頼まれたときだけビルドします。

## コードの決まり

- インデントはスペース2つです。
- コメントは、コードを読んでも分からない理由があるときだけ書きます。迷ったら書きません。
  - 書くもの: Android・Media3・NDKなどの癖への回避策、数値や順番の根拠、lintの抑制や `@Suppress` の理由。消すと、後から「無駄だ」と直されて、不具合が戻るおそれがあるもの。
  - 書かないもの: コードの言い換え、名前で分かる説明、見出し、経緯 (Gitの履歴にある)。
- コメントは日本語で、1行で足りるなら1行にします。
- Roomのテーブルを変えるときは、`KanadeDatabase` の `version` を上げて、移行を書き、`core/data/schemas` に出力されたJSONもコミットします。
- 依存ライブラリのバージョンは `gradle/libs.versions.toml` にまとめます。

## 日本語の表記

ドキュメント、画面の文言、コミットメッセージは、次の表記にします。

- 英数字の前後にスペースを入れない。例: USB DACへ出力する、10バンドのイコライザー
- インラインコードの前後にはスペースを1つ入れる。例: 文言は `strings.xml` に書く。行頭と行末、句読点と隣り合う側には入れない。
- 括弧は半角の `(` と `)` を使い、開き括弧の前と閉じ括弧の後にスペースを1つ入れる。閉じ括弧の後に句読点が続く場合は入れない。例: 出力先ごとに設定を分ける (スピーカーとUSB DAC)。
- 「〜」は「 ~ 」と書く。例: Android 7.0 ~ 17

## Git

- `main` に直接コミットします。
- コミットメッセージは日本語の1行で、ユーザーから見て何が変わるかを書きます。例: 横向きでは、下のメニューを左の縦のメニューにする
- 理由を添えるときだけ、後ろに括弧で書きます。括弧を毎回つけることはしません。
- pushとタグ付けは、頼まれたときだけします。

## リリース

1. `app/build.gradle.kts` の `versionCode` と `versionName` を上げて、コミットしてpushする。`ci.yml` が成功したことを確かめる。
2. `main` のそのコミットにタグをつけて、pushする。タグ名は、`versionName` の前に `v` をつけたもの、例えば `v3.6.0` にする。
3. GitHub Actions (`release.yml`) が、リリースノートの作成と、署名したAPKとAABのビルドを行い、リリースの下書きを作る。
4. 下書きを確かめて、`gh release edit <タグ> --draft=false` で公開する。
5. 公開すると、`publish.yml` が、そのタグのプライバシーポリシーをGitHub Pagesに公開する。
