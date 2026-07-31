# 仮想ペット見守り

高齢者が仮想ペットの世話をする行動を通じて、家族が生活リズムを確認できるAndroidアプリです。

## 現在の状態

- Androidの最小起動プロジェクト
- 高齢者向けペット画面のプロトタイプ
- 起床・ごはん・おさんぽ・おやすみの1タップ記録
- Firebase未接続（次の作業で追加）

## 開発環境

- Android Studio
- Java（初期プロトタイプ）
- Android SDK 36
- 最小Android API 26

## 起動方法

1. Android Studioでこのフォルダを開く
2. Gradle Syncを完了する
3. エミュレータまたはUSB接続した実機を選択する
4. `app` のRunを実行する

## 次の実装候補

1. Firebase Authenticationで家族グループを作成
2. Firestoreへお世話イベントを保存
3. 家族向けタイムラインを追加
4. Cloud FunctionsとFCMで異常通知を追加

## チーム開発ルール（暫定）

- `main` は常に起動できる状態に保つ
- 作業ごとに `feature/<内容>` ブランチを作る
- 1つの変更単位ごとにコミットする
- Firebaseの管理者秘密鍵やパスワードはコミットしない
