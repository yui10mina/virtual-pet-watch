# 仮想ペット見守り

> このリポジトリは閲覧用に公開しています。ライセンスは付けていません。コード・文書・画像の無断での利用、転載、再配布はできません。

「仮想ペットを用いた高齢者見守りアプリ」のプロトタイプです。

高齢者が監視される側になるのではなく、仮想ペットを自分から世話する主体になることで、自然な生活行動を促します。家族は常時監視するのではなく、高齢者の1日の生活リズムを事実ベースのタイムラインで確認し、確認が必要なときだけ通知を受け取ります。通知は健康・生存の判定や緊急通報の代替ではありません。

## 企画の背景と目的

従来のスマートウォッチ・カメラ・人感センサーなどによる見守りは、高齢者に「監視されている」という負担感を与える可能性があります。また、家族も電話や訪問による確認が負担になります。

本アプリでは、次の状態を目指します。

- 高齢者：ペットを育てる側になる
- 家族：監視する側ではなく、生活の事実を確認する側になる
- 動機：危険回避ではなく、ペットへの愛着と自己効力感
- センシング：センサーで身体を直接測定せず、本人の行動結果から生活リズムを把握する

## 基本方針

1. **高齢者の尊厳を守る**：健康状態や生存確率を推測して表示しない
2. **操作を最小化する**：高齢者側はペット画面と大きなボタンを中心にする
3. **間接センシングにする**：起床・食事・散歩など、本人が行った行動を記録する
4. **確認通知を絞る**：常時通知ではなく、未確認・未同期を区別したうえで確認が必要な場合だけ通知する。健康状態を推測しない
5. **まずは小さく検証する**：3週間程度の実験で、継続率と監視感の有無を確認する

## 現在の状態

- Androidの最小起動プロジェクト
- Javaで実装した高齢者向けペット画面のプロトタイプ
- 「起床」「ごはん」「おさんぽ」「おやすみ」の1タップ記録
- Firebase Authentication対応（`google-services.json`未配置時はデモモード）
- Firestoreへのケアイベント同期（現段階ではユーザーUIDを個人グループIDとして利用）
- 家族招待コードの発行・参加（7日間有効、1回使用）
- Cloud Firestoreを東京リージョン（`asia-northeast1`）に作成し、本番環境ルールを設定済み
- Debug APKのビルド、Pixel 4エミュレータでの起動を確認済み

## 開発ドキュメント

詳細な設計・要件・評価計画は[`docs/`](docs/README.md)にまとめています。

- [要件定義](docs/requirements.md)
- [アーキテクチャ設計](docs/architecture.md)
- [評価計画](docs/evaluation.md)
- [開発計画と役割分担](docs/development-plan.md)
- [セキュリティ・プライバシー方針](docs/security.md)
- [Firebase Authentication実装](docs/firebase-auth.md)
- [Firebase Firestore実装](docs/firebase-firestore.md)

## 技術構成

### Androidアプリ

- Android Studio
- Java
- Android SDK 36
- 最小Android API 26
- Gradle

AndroidアプリはJavaで作成できます。今回のプロトタイプもJavaで実装しています。Firebase接続後も、Android側の画面・認証・FirestoreアクセスはJavaで実装できます。

なお、AndroidアプリのJavaと、Firebase側のCloud Functionsの実装言語は別のものです。バックエンド側は、Firebaseの機能とチームの経験に合わせてTypeScriptなどを選択します。Android側をJavaにすることが、バックエンドの言語を制限するわけではありません。

## システムアーキテクチャ（予定）

```mermaid
flowchart LR
    E["同一Androidアプリ<br/>高齢者モード・ペット"]
    F["同一Androidアプリ<br/>家族モード・タイムライン"]
    A["Firebase Authentication<br/>ユーザー・家族グループ"]
    D[("Cloud Firestore")]
    C["Cloud Functions<br/>集計・確認判定・重複防止"]
    S["Cloud Scheduler<br/>生活リズムの定期確認"]
    N["Firebase Cloud Messaging"]

    E -->|1タップの行動記録| D
    F -->|タイムラインを参照| D
    A -.-> E
    A -.-> F
    D -->|イベント発火| C
    S --> C
    C -->|日次集計・確認状態| D
    C -->|確認が必要な場合のみ| N
    N --> F
```

### 役割

| 構成要素 | 役割 |
| --- | --- |
| 高齢者モード | ペットの状態表示、起床・食事・散歩などの記録、ペットからの働きかけ |
| 家族モード | 当日の事実ベースのタイムライン表示、生活リズム設定、確認通知の確認 |
| Firebase Authentication | ユーザー認証、高齢者と家族のグループ紐付け |
| Cloud Firestore | 行動イベント、生活リズム、日次集計、通知履歴の保存 |
| Cloud Functions | イベント集計、ペット状態更新、未確認・未同期の判定 |
| Cloud Scheduler | 設定時刻を過ぎた行動の定期確認 |
| FCM | 家族への確認通知 |

## 主要なデータ構造（予定）

```text
groups/{groupId}
  ├─ members/{uid}             # 高齢者・家族・権限
  ├─ routines/{routineId}      # 起床、食事、散歩などの予定
  ├─ careEvents/{eventId}      # 高齢者が行った1タップ記録
  ├─ dailySummaries/{date}     # 家族向けの日次タイムライン
  └─ notifications/{id}        # 確認通知の履歴

users/{uid}                    # ユーザー基本情報
devices/{deviceId}             # FCM通知用の端末情報
invites/{inviteCode}            # 家族参加用の期限付き招待コード
```

`careEvents`には、通信遅延やオフラインを誤判定しないため、次の時刻を分けて保存します。

```text
type: wake | meal | walk | sleep
triggerSource: spontaneous | pet_prompt | family_prompt
occurredAt: 高齢者が実際に操作した時刻
createdAt: サーバーに登録された時刻
syncedAt: オフライン状態から同期された時刻
syncState: synced | pending | unknown
```

家族モードは、生の`careEvents`を常時表示するのではなく、`dailySummaries`と確認状態を基本的に参照します。

## 想定するデータの流れ

1. 高齢者がペット画面のボタンを1回押す
2. `careEvents`に行動を保存する
3. Cloud Functionsがペット状態と当日の集計を更新する
4. Cloud Schedulerが設定された生活リズムと実績を確認する
5. 未確認または未同期が確認対象になった場合だけ、家族へ確認通知を送る
6. 家族アプリは「起床○、散歩×」のような事実ベースのタイムラインを表示する

通信が一時的に切れていても、高齢者側の記録は端末に保持して後から同期できる構成にします。同期遅延だけで家族に確認通知を送らず、未同期と未確認を区別して表示します。

## セキュリティとプライバシー

- Firebase Authenticationでユーザーを識別する
- Firestoreルールで同じ家族グループ以外のデータを読めないようにする
- 高齢者は自分の行動イベントを作成できるが、他人のデータは変更できないようにする
- 家族は日次集計と通知履歴を中心に参照し、rawな行動イベントの常時監視を前提にしない
- Firebaseの管理者秘密鍵、パスワード、個人情報をGitに登録しない
- 初期版ではGPS、カメラ、マイク、心拍数などの生データを扱わない
- 医療的な診断や「危険度」の断定を画面に表示しない

## MVPの実装範囲

### Phase 1：起動確認

- JavaのAndroidプロジェクト
- ペット画面
- 大きな4つの行動ボタン
- ローカル表示による記録確認

### Phase 2：家族グループと共有

- Firebase Authentication
- 家族招待コードの発行・参加（実装済み）
- Firestoreへの行動イベント保存
- 家族向けタイムライン

### Phase 3：確認通知

- 起床・食事・散歩などの生活リズム設定
- Cloud Functionsによる確認判定
- FCMによる家族への確認通知
- 重複通知の防止

### Phase 4：実験評価

- 3週間程度の利用ログ取得
- アプリ起動継続率、自発行動率、行動記録数の集計
- 高齢者への操作性・監視感・愛着に関するインタビュー
- 家族への不安軽減・身体的負担・継続利用意向の確認

## 起動方法

1. Android Studioでこのフォルダを開く
2. Gradle Syncを完了する
3. エミュレータまたはUSB接続した実機を選択する
4. `app` のRunを実行する

コマンドラインでDebug APKを作成する場合：

```powershell
.\gradlew.bat :app:assembleDebug
```

生成先は`app/build/outputs/apk/debug/app-debug.apk`です。

## チーム開発ルール（暫定）

- `main`は常に起動できる状態に保つ
- 作業ごとに`feature/<内容>`ブランチを作る
- 1つの変更単位ごとにコミットする
- Firebaseの管理者秘密鍵やパスワードはコミットしない
- 企画変更や構成変更があればREADMEも更新する。詳細な仕様は`docs/`を正とする

## 次の設計課題

- 家族向け`dailySummaries`タイムラインの実装
- 家族ユーザー向け画面と権限表示
- 生活リズムの許容遅延時間
- オフライン同期時の表示と確認判定
- Firebase無料枠を超えないためのログ保存期間と利用量監視
