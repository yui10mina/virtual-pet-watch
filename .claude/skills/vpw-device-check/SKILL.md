---
name: vpw-device-check
description: 仮想ペット見守りアプリが特定の Android 端末（らくらくスマホ、見守り向け端末、班員の実機など）で動くかを確かめる手順。新しい機種で試すとき、「この端末で動く？」と聞かれたとき、ドッグフーディングの端末を増やすときに使う。
model: sonnet
allowed-tools: Read, Grep, Glob, Bash, Edit
---

# 端末での動作確認（仮想ペット見守り）

目的: Pixel 4 のエミュレータ以外の端末で、インストール・ログイン・記録・通知が動くことを確かめ、結果を `docs/acceptance-checklist.md` と `docs/dogfooding.md` に残す。

## 1. 機種を聞いたら最初に確かめること（端末が手元に無くても分かる）

| 条件 | 確かめ方 | 満たさないとき |
| --- | --- | --- |
| Android 8.0（API 26）以上 | 機種名で検索、または 設定 → デバイス情報 | 動かない（`minSdk 26`） |
| Google Play 開発者サービスが入っている | Play ストアがあるか。中国向け端末や一部の見守り専用端末には無い | 画面と記録は動くが、家族への確認通知（FCM）が届かない |
| スマートフォン型（タッチ画面） | 「見守りケータイ」などのフィーチャーフォン型は不可 | 動かない |
| 通知を出せる | Android 13 以上は初回に許可を求める。端末独自の省電力設定があるメーカー（Xiaomi, OPPO, Huawei など）は要注意 | おねがい通知が止まる。`experiment-kit/04-setup.md` §2-7 の電池最適化の除外が要る |

「見守りフォン」のような名前だけでは判断できない。メーカー名と型番（設定 → デバイス情報）を聞く。

## 2. 端末に入れる

- App Distribution 経由: `docs/release.md` §2。テスターのメールアドレスを登録して配布する
- 直接: `adb install -r app/build/outputs/apk/debug/app-debug.apk`、または APK ファイルを端末で開く（提供元不明のアプリの許可が 1 回要る）
- 班員の端末なら、本番と同じ実験用 ID の形（`dogfood-名前@vpw-exp.test`）で「新しく登録する」

## 3. 最低限の確認（10 分）

1. 同意画面 → 登録 → 役割選択が進む（E5、ログイン）
2. 本人: 4 枠のボタンが 1 画面に収まり、文字が切れない。端末の文字サイズを最大にしても崩れない（`docs/acceptance-checklist.md` E1）
3. 本人: 「ごはん」を押すと吹き出しが変わり、日記に 1 行増える（E2, E3）
4. 本人: おねがい通知が出る。デバッグ署名の APK なら `adb shell am broadcast -n jp.ac.example.virtualpetwatch/.notify.DebugPromptReceiver --es type meal`（App Distribution の RC は release 署名なので動かない。予定時刻を数分後にして待つ）
5. 家族（別端末か切り替え）: 記録がタイムラインに出る（F1, F2）
6. 家族: 確認通知が届く（予定時刻を数分後にして待つ。F3, F7）
7. 機内モード → 記録 → 解除で記録が届く（`docs/schedule-2026-09.md` の Q-02。手順は `docs/test-battery-notification.md` §3）

## 4. 結果の残し方

- `docs/acceptance-checklist.md` の該当項目に「○（機種名・Android の版・日付）」を足す
- `docs/dogfooding.md` §2 の表に端末を足す
- 不具合は GitHub の「不具合報告」フォーム（ラベル `dogfood`）。端末名と版（説明画面の一番下）を必ず書く

## 5. 機種ごとの既知の注意

| 機種 | 注意 |
| --- | --- |
| エミュレータ（Pixel 4） | 時間帯は `-timezone Asia/Tokyo` で起動する。製品ビルドのイメージでは時計を変えられない |
| 省電力が強いメーカー（Xiaomi / OPPO / Huawei / 一部の国内メーカー） | アプリの「自動起動」「バックグラウンド実行」を許可しないとおねがい通知が止まる |
| 高齢者向け端末（らくらくスマホ等） | 独自ホーム画面でもアプリ一覧から起動できる。文字サイズが大きい設定が既定なので E1 を必ず確認 |
