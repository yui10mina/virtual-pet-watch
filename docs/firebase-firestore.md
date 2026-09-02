# Firebase Firestore実装

## 現在の実装範囲

- ログイン済みユーザーがケアイベントをFirestoreへ保存
- `groups/{uid}`を暫定的な個人グループとして利用
- `users/{uid}`と`groups/{uid}/members/{uid}`を初回記録時に作成
- 同じ日・同じ行動種別の記録は同じイベントIDへ保存し、再タップ時は更新
- 高齢者が7日間有効の家族招待コードを発行し、家族ユーザーがコードで参加
- 招待コードのクレーム時に、メンバー・ユーザープロフィール・招待状態をトランザクションで更新
- Firestoreのルールは、本人のデータだけを読み書きできる本番モード

正式なグループ作成機能を実装するまでは、高齢者ユーザーのUIDを暫定グループIDとして使います。

## Firebase Consoleで完了した設定

- プロジェクト：`virtual-pet-watch-dev`
- データベース：Cloud Firestore Standard
- ロケーション：`asia-northeast1`（東京）
- 初期ルール：本番環境モード
- Authentication：メール／パスワード

料金プランはSpark無料プランのままです。

## データ構造

```text
users/{uid}
groups/{uid}
groups/{uid}/members/{uid}
groups/{uid}/careEvents/{type}_{yyyy-MM-dd}
invites/{inviteCode}
```

招待コードには、招待先の`groupId`、発行者、対象ロール、状態、有効期限を保存します。家族がコードを入力すると、`groups/{groupId}/members/{familyUid}`と`users/{familyUid}`を作成し、招待を`claimed`へ更新します。招待のクレームは1回のFirestoreトランザクションで実行します。

ケアイベントには、行動種別、操作者UID、発生時刻、同期状態、記録元を保存します。アプリ起動時は当日分を取得して、端末再起動後もペット画面の件数と履歴を復元します。

## ルール

ルールの正本はリポジトリ直下の[`firestore.rules`](../firestore.rules)です。現在はMVPの個人グループ用で、他ユーザーのデータ参照・削除は許可していません。

個人グループの初回作成時だけ、本人が自分自身を`elder`かつ`isAdmin: true`として登録できます。既存メンバーのロールや管理者状態を、本人が勝手に変更することはできません。家族追加は、管理者が発行した期限付き招待コードのクレームから行います。

生の`careEvents`は高齢者本人だけが読めます。家族向けには、次段階でCloud Functionsが作成する`dailySummaries`と`notifications`を読み取りモデルとして利用します。

`firebase.json`と`.firebaserc`で、Firestoreの対象データベースとFirebaseプロジェクトを指定しています。Firebase CLIで認証済みの場合は、次のコマンドでルールを再適用できます。

```powershell
firebase deploy --only firestore:rules
```

Firebase Consoleでルールを直接変更した場合は、必ずこのファイルにも反映してください。

## 動作確認

1. `app/google-services.json`を配置する
2. アプリでメールアドレス・パスワードのテストアカウントを登録する
3. ペット画面で「起床」などのボタンを押す
4. Firebase ConsoleのFirestoreデータ画面で、`groups/{uid}/careEvents`に記録が作成されたことを確認する
5. アプリを再起動し、当日の件数と履歴が復元されることを確認する
6. アプリ画面の同期状態が「同期済み」になることを確認する

### 家族招待の確認

1. 高齢者アカウントでペット画面の「家族を招待／招待コードで参加」を開く
2. 「家族招待コードを発行」を押し、表示された8文字のコードを控える
3. 別のFirebaseアカウントでログインし、同じ画面でコードと表示名を入力する
4. 「家族グループに参加」を押し、家族メンバー登録が完了することを確認する
5. 同じコードを再利用できないことを確認する

通信失敗時は画面に「同期失敗」と表示します。オフラインキューによる再同期は次の実装課題です。
