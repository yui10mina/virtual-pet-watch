# Firebase Authentication実装

## 1. 今回の実装範囲

- JavaでFirebase Authenticationのメールアドレス・パスワード認証を追加
- 初回登録と既存ユーザーのログインに対応
- ログイン済みの場合はペット画面へ遷移
- ログアウトするとログイン画面へ戻る
- Firebase設定がない場合は、既存のペット画面をデモモードで起動

認証後のケアイベント保存とFirestoreルールは、[Firebase Firestore実装](firebase-firestore.md)にまとめています。

高齢者・家族のロールやグループへの所属は、Firestoreの家族招待実装で管理します。認証直後のアカウントは、招待コードを使って家族グループへ参加できます。

## 2. Firebase Consoleの設定

### プロジェクトとAndroidアプリ

1. Firebase Consoleで開発用プロジェクトを作成する
2. Androidアプリを追加する
3. Androidパッケージ名に`jp.ac.example.virtualpetwatch`を入力する
4. `google-services.json`をダウンロードする
5. ダウンロードしたファイルを`app/google-services.json`として配置する

`google-services.json`はこのリポジトリではGit管理対象外です。開発者ごとにFirebase Consoleから取得してください。Firebase Admin SDKの秘密鍵とは別の設定ファイルですが、プロジェクト固有の情報を含むため、公開範囲は確認します。

### Authentication

Firebase ConsoleのAuthenticationで、次のプロバイダを有効にします。

- メール／パスワード

## 3. Android Studioでの確認

1. `app/google-services.json`を配置する
2. Gradle Syncを実行する
3. エミュレータまたは実機でRunする
4. 「新しく登録する」でテストアカウントを作成する
5. ログイン後にペット画面が表示されることを確認する
6. アプリを再起動してログイン状態が維持されることを確認する
7. 「ログアウト」でログイン画面に戻ることを確認する

設定ファイルがない状態では、起動時にログイン画面ではなくデモモードのペット画面が表示されます。これはFirebase未設定でもUI確認を続けられるようにするためです。

## 4. 実装ファイル

| ファイル | 役割 |
| --- | --- |
| `MainActivity.java` | Firebase設定とログイン状態に応じた画面振り分け |
| `LoginActivity.java` | 登録・ログイン画面、入力チェック、エラー表示 |
| `PetActivity.java` | ログイン後のペット画面、ログアウト、デモモード |
| `FirebaseAuthRepository.java` | FirebaseAuthの呼び出しとエラーメッセージ変換 |

## 5. 今回扱わないもの

- 家族グループの正式な作成・統合フロー
- 家族向けタイムライン
- Googleログインや電話番号認証
- パスワードリセット画面

家族招待の詳細は[Firebase Firestore実装](firebase-firestore.md)を参照してください。
