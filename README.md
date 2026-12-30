# M3E TV Launcher

Kotlin + Jetpack Compose + **Material 3 Expressive** で作った Android TV / Google TV 用ランチャー。
**Shizuku** を使って標準ランチャーを無効化し、自分をデフォルトのホームにします。

## スタック
- AGP 9（Kotlin 内蔵）/ Gradle 9 / Kotlin 2.5 / Compose Compiler プラグイン
- `androidx.compose.material3` Expressive API: `MaterialExpressiveTheme`, `MotionScheme.expressive()`,
  `MaterialShapes` + `graphics-shapes` の `Morph` によるシェイプモーフ, `LoadingIndicator`, `ButtonDefaults.shapes()`
- Shizuku API 13（UserService + AIDL でシェルコマンド実行）
- DataStore（お気に入り・非表示・テーマ・無効化したランチャーの記録）

## 機能（v2.0）
**ホーム**: 時計・天気（Open-Meteo）・ネットワーク状態 / 続きを見る / お気に入り / 話題の作品（TMDB）/ アプリのチャンネル行 / TV アプリ / その他アプリ。
フォーカス中アプリのバナーから色を取り、背景とテーマ色をなめらかに変化。番組はフォーカス 1.5 秒で動画プレビュー。

**独自画面**: 検索（アプリ＋TMDB、音声入力）、作品詳細、ウォッチリスト、通知、クイック設定（音量・Wi-Fi・Bluetooth・スリープタイマー・画面オフ）、
入力切替とライブ TV、最近使ったアプリ、すべてのアプリ、プロフィールとキッズモード（許可アプリ・PIN）、電源メニュー、初回ガイド。

**独自の設定**: ネットワーク（Wi-Fi スキャン・接続・プロキシ）、Bluetooth（ペアリング・電池残量）、画面（スリープ・文字サイズ・解像度・DPI）、
サウンド、アプリ管理（容量・キャッシュ/データ削除・権限・凍結・アンインストール）、ストレージ、日付・時刻・言語、ユーザー補助、開発者向け、
デバイス情報、キーボード、変更履歴（ここで変えたシステム設定を元に戻す）。どの画面からも標準の設定を開けます。

**システム連携**: 独自の音量表示（ユーザー補助サービス）、M3E スクリーンセーバー（時計＋写真）、M3E キーボード（英数・ひらがな・記号）。

**作れないもの**: 権限ダイアログ、起動アニメ、初期セットアップ、Google アカウント・Play ストア・システムアップデート画面、
Google の「おすすめ」サーバーやアンビエントモード（代わりにチャンネル行・TMDB・独自スクリーンセーバー）。
「続きを見る」「チャンネル行」は端末が番組情報の読み取りを許す場合のみ表示されます。

## 8.0 で変わったもの
- **スマホ・タブレットはテレビと連携するアプリになりました**（スマホ用ホームと M3E キーボードは廃止。更新すると前のホームに戻り、配置は「その他」から書き出せます）
- つなぎ方: テレビの「設定 → スマホリモコン」の QR コードを読む。つながらない理由と直し方も出ます
- リモコン: ボタンの並べ替え、アプリごとの配置、片手用、タッチパッド、ポインター（傾けて操作）、ゲームパッド、テレビの画面、声、通知欄・ウィジェット
- 送る: 写真のスライドショー、動画、ファイル、APK、テレビ画面の保存 / 番組表 / 家族（時間のお願い・伝言・利用レポート）/ 複数のテレビ
- テレビ: ボタン学習、サイドパネル、マクロ、番組表の診断、調子を確かめる、Home Assistant、空の背景、テーマの保存、超軽量モード

できないこと: コピー防止のかかった動画は連携画面でも黒くなります。Android TV は 2 つのアプリを並べる機能がないため、小窓（対応アプリだけ）で代わりにしています。

## 7.0 で増えたもの
- 再生中カード（ホーム、スマホリモコン）
- 共有メニューからテレビへ（リンク・写真）、選んだアプリの通知をテレビに表示、タッチパッド、クイック設定タイル
- 自動化（時刻・アプリ・HDMI → 音量・明るさ・テーマなど。自分で作ったものだけが動く）
- 番組表とお知らせ（番組情報を出すテレビ・アプリがある場合）
- キーボード: 単語の登録、絵文字、コピー履歴
- 英語表示。訳は `app/src/main/assets/en.txt`（日本語の文を増やしたら 1 行足す。足りないと単体テストが失敗）

## TMDB
作品の詳細・検索・ウォッチリスト・話題の作品には TMDB の API キーが必要です（https://www.themoviedb.org で無料登録）。
ランチャー設定 →「TMDB API キー」に v3 キーか v4 トークンを入力します。

## Shizuku で実行するコマンド
```
cmd role add-role-holder --user 0 android.app.role.HOME com.example.m3etvlauncher
cmd package set-home-activity --user 0 com.example.m3etvlauncher/com.example.m3etvlauncher.MainActivity
pm disable-user --user 0 <標準ランチャー>   # 元に戻す: pm enable --user 0 <pkg>
```

## 使い方
1. `./gradlew assembleDebug` → `adb install app/build/outputs/apk/debug/app-debug.apk`
2. TV に Shizuku を入れ、ワイヤレスデバッグ or `adb shell sh /sdcard/Android/data/moe.shizuku.privileged.api/start.sh` で起動
3. ランチャー → 右上の設定 → 「権限を許可」→ 無効化したいランチャーをチェック →「デフォルトにして無効化」
4. HOME ボタンで確認

### 復旧（ランチャーが起動しなくなった場合）
```
adb shell pm enable com.google.android.apps.tv.launcherx   # Google TV
adb shell pm enable com.google.android.tvlauncher           # Android TV
```

## 注意
- ライブラリのバージョンは `gradle/libs.versions.toml`。Expressive API は `@ExperimentalMaterial3ExpressiveApi`。
- launcherx 無効化でおすすめ・一部設定導線が消える場合があります。

## リリース
`v1.2.3` のようなタグを push するか、Actions の Release ワークフローを手動実行して version を入力すると、Actions がリリース APK をビルドして GitHub Releases に添付します。
```
git tag v1.0.0 && git push origin v1.0.0
```

### 署名鍵の設定（任意・推奨）
未設定ならデバッグ鍵で署名されます。自分の鍵を使う場合:
```
keytool -genkeypair -v -keystore release.jks -alias launcher -keyalg RSA -keysize 4096 -validity 10000
base64 -w0 release.jks   # 出力を KEYSTORE_BASE64 に
```
リポジトリの Settings → Secrets and variables → Actions に登録:
`KEYSTORE_BASE64` / `KEYSTORE_PASSWORD` / `KEY_ALIAS`（例: launcher）/ `KEY_PASSWORD`
（`release.jks` はリポジトリに入れず、安全な場所に保管）
