# アーキテクチャ設計

## 1. 設計方針

企画書の方針に合わせ、次の原則で設計します。

1. 高齢者側の操作を1タップ中心にする
2. 高齢者の身体データを直接収集せず、行動イベントを記録する
3. 家族には常時監視用の画面ではなく、事実ベースのタイムラインを見せる
4. 異常判定と家族通知はサーバー側で実行する
5. Firebase中心のサーバーレス構成で、少人数でも運用できるようにする

## 2. 全体構成

```mermaid
flowchart LR
    E["高齢者Androidアプリ<br/>Java・ペット・巨大ボタン・ローカル通知"]
    F["家族Androidアプリ<br/>Java・タイムライン・設定"]
    A["Firebase Authentication<br/>認証・家族グループ"]
    D[("Cloud Firestore")]
    C["Cloud Functions<br/>集計・状態更新・遅延判定"]
    S["Cloud Scheduler<br/>定期チェック"]
    N["Firebase Cloud Messaging<br/>家族への通知"]

    E -->|行動イベントを書き込む| D
    F -->|タイムラインを読む| D
    A -.-> E
    A -.-> F
    D -->|イベント発火| C
    S --> C
    C -->|集計結果・異常情報| D
    C -->|異常時のみ| N
    N --> F
```

AndroidアプリはJavaで実装します。Android側の言語とFirebase側のサーバー処理の言語は分離できるため、バックエンドの選択によってAndroid側をKotlinへ変更する必要はありません。

## 3. コンポーネント

| コンポーネント | 担当する処理 |
| --- | --- |
| 高齢者アプリ | ペット表示、行動ボタン、ローカル記録、催促表示 |
| 家族アプリ | タイムライン、生活リズム設定、通知確認 |
| Firebase Auth | ユーザー認証、役割、高齢者と家族のグループ紐付け |
| Firestore | 行動イベント、予定、日次集計、通知履歴 |
| Cloud Functions | イベント後の集計、ペット状態更新、遅延判定、通知発行 |
| Cloud Scheduler | 予定時刻を過ぎたグループの定期確認 |
| FCM | 家族端末へのプッシュ通知 |

## 4. Firestoreデータモデル

```text
groups/{groupId}
  name
  timezone
  createdAt

groups/{groupId}/members/{uid}
  role: elder | family
  displayName
  joinedAt

groups/{groupId}/routines/{routineId}
  type: wake | meal | walk | sleep
  expectedTime
  graceMinutes
  enabled

groups/{groupId}/careEvents/{eventId}
  type: wake | meal | walk | sleep
  actorUid
  occurredAt
  createdAt
  syncedAt
  source: elder_app

groups/{groupId}/dailySummaries/{date}
  events
  petState
  completedCount
  updatedAt

groups/{groupId}/notifications/{notificationId}
  routineId
  date
  type: delayed_routine
  sentAt
  recipientUids

users/{uid}
  displayName
  role
  groupId

devices/{deviceId}
  uid
  fcmToken
  platform
  updatedAt
```

## 5. 主な処理フロー

### 行動記録

```mermaid
sequenceDiagram
    participant E as 高齢者アプリ
    participant D as Firestore
    participant C as Cloud Functions
    participant F as 家族アプリ

    E->>D: careEventを1件追加
    D->>C: 作成イベントを通知
    C->>D: dailySummaryとpetStateを更新
    F->>D: 当日のsummaryを購読
    D-->>F: タイムラインを更新
```

### 生活リズムの遅延通知

```mermaid
sequenceDiagram
    participant S as Cloud Scheduler
    participant C as Cloud Functions
    participant D as Firestore
    participant N as FCM
    participant F as 家族アプリ

    S->>C: 定期チェックを起動
    C->>D: routineとcareEventを確認
    C->>D: idempotency keyで通知済みか確認
    C->>N: 未記録の場合だけ通知を送信
    N-->>F: 家族端末に通知
    C->>D: notificationsに送信履歴を保存
```

## 6. ペット状態

初期版では生成AIを使わず、行動イベントから決定的に状態を計算します。

```mermaid
stateDiagram-v2
    [*] --> 待機中
    待機中 --> お世話済み: 起床・食事・散歩を記録
    お世話済み --> 待機中: 次の予定時刻になる
    お世話済み --> 就寝中: おやすみを記録
    就寝中 --> 待機中: 翌日の起床時刻
```

画面上のGIFやアニメーションは状態に対応させます。ペット状態そのものを健康状態の推測値として扱わないようにします。

## 7. オフラインと重複処理

- `occurredAt`は端末で操作した時刻、`createdAt`はサーバー登録時刻として分ける
- オフライン中のイベントは端末側に保持し、通信復旧後に同期する
- Cloud Functionsは同じイベントを複数回処理しても結果が壊れないようにする
- 通知は`groupId + routineId + date`などの一意キーで重複送信を防ぐ
- 同期遅延だけで異常と判定しない

## 8. 実装段階

### 現在

- JavaのAndroidプロトタイプ
- 端末内でのペット表示と行動記録
- Firebase未接続

### 次段階

1. Firebase Authと家族グループ
2. FirestoreへのcareEvent保存
3. 家族タイムライン
4. Cloud FunctionsによるdailySummary更新
5. Cloud SchedulerとFCMによる遅延通知

## 9. アーキテクチャ上の未決定事項

- 1つのAndroidアプリに高齢者モード・家族モードを持たせるか
- Cloud Functionsの実装言語とリポジトリ構成
- Firestoreのイベントをサブコレクションにするか、分析用に別コレクションへ複製するか
- 実験終了後のデータ削除・匿名化の方法
