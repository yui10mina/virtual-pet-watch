# 配布と障害把握（E-05）

Firebase プロジェクト `virtual-pet-watch-dev`。コマンドは `firebase login` 済みの端末で、リポジトリ直下から実行する。

## 1. Crashlytics

- `app/build.gradle.kts` で `google-services.json` があるときだけ `com.google.firebase.crashlytics` プラグインを適用する。
- レポートは参加者の端末でクラッシュした**次の起動時**に送られる。参加者に連絡せずに把握できる。
- 確認先: Firebase Console → Crashlytics（https://console.firebase.google.com/project/virtual-pet-watch-dev/crashlytics）
- 2026-09-17 到達確認済み: エミュレータのテストクラッシュ 2 件が「DebugCrashReceiver.onReceive / IllegalStateException」として表示された
- 到達確認（デバッグビルドだけ）:

```bash
adb shell am broadcast -n jp.ac.example.virtualpetwatch/.notify.DebugCrashReceiver
```

  落ちたあとにアプリをもう一度起動すると、数分以内に Console に「Crashlytics 到達確認用のテストクラッシュ」が出る。
- 個人情報は送らない。Crashlytics のカスタムキーやログにメールアドレス・uid・招待コード・記録内容を入れないこと（security.md §5「データの最小化」に明記）。

## 2. App Distribution（テスター配布）

テスターグループ `team`（表示名「開発班」）を作成済み。参加者の家族は実験開始時に別グループ（例: `participants`）を作る。

```bash
firebase appdistribution:group:create "実験参加者" participants --project virtual-pet-watch-dev
```

テスターの追加（メールアドレスは Console でも追加できる）:

```bash
firebase appdistribution:testers:add someone@example.com --group-alias team --project virtual-pet-watch-dev
```

配布（デバッグビルド。リリース署名は Q-06 で用意する）:

```bash
./gradlew :app:assembleDebug
```

```bash
firebase appdistribution:distribute app/build/outputs/apk/debug/app-debug.apk --app 1:1092424381750:android:691faf4c7cb72fbd922f97 --project virtual-pet-watch-dev --groups team --release-notes "変更点を 1 行で"
```

テスターには招待メールが届き、Firebase App Tester 経由で APK をインストールできる。高齢者端末は家族または班員が直接インストールする（architecture-v2.md §11）。

## 3. リリース署名（Q-06 の RC ビルド用）

鍵はリポジトリ外に 1 名が保管し、パスワードはチームのパスワード管理へ（architecture-v2.md §11）。

鍵の作成（1 回だけ。JDK の `keytool`。PATH に無ければ Android Studio 同梱のものを使う: Windows は `"C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe"`、macOS は `/Applications/Android\ Studio.app/Contents/jbr/Contents/Home/bin/keytool`、Linux は `<Android Studio>/jbr/bin/keytool`）:

```bash
keytool -genkeypair -v -keystore C:/keys/vpw-release.jks -alias vpw -keyalg RSA -keysize 2048 -validity 10000
```

プロジェクト直下に `keystore.properties`（.gitignore 済み）を置く:

```
storeFile=C:/keys/vpw-release.jks
storePassword=（keystore のパスワード）
keyAlias=vpw
keyPassword=（鍵のパスワード）
```

リリース APK:

```bash
./gradlew :app:assembleRelease
```

`keystore.properties` が無い環境（CI など）では release も debug 鍵で署名される。4 項目のどれかが欠けていると、ビルド開始時に欠けている項目名を出して止まる。**参加者に配るのは必ず release 鍵で署名したもの**にする（鍵が変わると上書きインストールできない）。

RC を作るときは `app/build.gradle.kts` で **`versionCode` を上げ**（配布のたびに +1）、`versionName` を `0.9.0` にし、タグ `v0.9.0` を打つ。

## 4. 配布の記録

| 日付 | バージョン | 配布先 | 内容 |
| --- | --- | --- | --- |
| 2026-09-16 | 0.1.0 (1) debug | team | W5 確認用ビルド: 利用ログ・同意画面・Crashlytics |
| （未） | 0.9.0 (2) release | team → participants | 実験用 RC。ドッグフーディング後にタグ `v0.9.0` |

`versionCode` は配布のたびに `app/build.gradle.kts` で上げる（同じ versionCode は App Distribution 上で上書きされる）。

## 5. フィーチャーフリーズと RC（Q-06）

`0.9.1`（2026-11-1、班のフィードバック反映後）からフィーチャーフリーズ。実験が終わるまで、main に入れてよいのは次だけ。

- 不具合の修正（`docs/dogfooding.md` §4 の致命的・重大）
- 文言の修正（誤解を招く表現、読みにくさ）
- 実験の運用に必要なスクリプトと文書

新しい機能・画面・データ項目は `1.0.0` 以降に回す。Firestore のルールとデータ構造も、参加者の端末に入った版と食い違わないよう、実験中は互換性を壊す変更をしない。

### RC を作る手順

1. ドッグフーディング（Q-04）で致命的 0 件を確認する
2. `app/build.gradle.kts` の `versionCode` を上げ、`CHANGELOG.md` に項目を足す（修正のたびに `0.9.1`, `0.9.2` …）
3. リリース鍵で `./gradlew :app:assembleRelease`（§3）。署名を確認する

```bash
"C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe" -printcert -jarfile app/build/outputs/apk/release/app-release.apk
```

4. main の該当コミットに、`versionName` と同じ名前のタグを打つ（`0.9.0` なら `v0.9.0`、修正版の `0.9.1` なら `v0.9.1`）

```bash
git tag -a v0.9.0 -m "実験用 RC 0.9.0"
```

```bash
git push origin v0.9.0
```

5. App Distribution に release APK を配布し、§4 の表に 1 行足す

前提: 実験キット（`docs/experiment-kit/`）とドッグフーディング計画（`docs/dogfooding.md`）が main に入っていること。
6. 参加者の端末に入れた版を、セットアップ記録表に書く

