# アーキテクチャ設計

## 1. 設計方針

企画書の方針に合わせ、次の原則で設計します。

1. 高齢者側の操作を1タップ中心にする
2. 高齢者の身体データを直接収集せず、行動イベントを記録する
3. 家族には常時監視用の画面ではなく、事実ベースのタイムラインを見せる
4. 確認判定と家族への確認通知はサーバー側で実行する
5. Firebase中心のサーバーレス構成で、少人数でも運用できるようにする

### ゴールとの整合性

このアーキテクチャの目的は、高齢者の行動を監視して未実施を家族へ知らせることではありません。仮想ペットへの愛着を通じて本人の自発的な行動を促し、その結果を家族の安心につなげることです。

そのため、家族には生の行動ログや健康推測値を見せず、日次の事実と「確認が必要かどうか」だけを提供します。通知も「異常通知」ではなく「確認通知」として扱います。

## 2. 全体構成

```mermaid
flowchart LR
    E["同一Androidアプリ・高齢者モード<br/>Java・ペット・巨大ボタン・ローカル通知"]
    F["同一Androidアプリ・家族モード<br/>Java・タイムライン・設定"]
    A["Firebase Authentication<br/>認証・家族グループ"]
    D[("Cloud Firestore")]
    C["Cloud Functions<br/>集計・状態更新・確認判定"]
    S["Cloud Scheduler<br/>定期チェック"]
    N["Firebase Cloud Messaging<br/>家族への確認通知"]

    E -->|行動イベントを書き込む| D
    F -->|タイムラインを読む| D
    A -.-> E
    A -.-> F
    D -->|イベント発火| C
    S --> C
    C -->|集計結果・確認状態| D
    C -->|確認が必要な場合のみ| N
    N --> F
```

AndroidアプリはJavaで実装します。Android側の言語とFirebase側のサーバー処理の言語は分離できるため、バックエンドの選択によってAndroid側をKotlinへ変更する必要はありません。

## 3. コンポーネント

| コンポーネント | 担当する処理 |
| --- | --- |
| 高齢者モード | ペット表示、行動ボタン、ローカル記録、ペットからのお願い |
| 家族モード | 日次タイムライン、生活リズム設定、確認通知の確認 |
| Firebase Auth | ユーザー認証、役割、高齢者と家族のグループ紐付け |
| Firestore | 行動イベント、予定、日次集計、通知履歴 |
| Cloud Functions | イベント後の集計、ペット状態更新、未確認・未同期の判定、通知発行 |
| Cloud Scheduler | 予定時刻を過ぎたグループの定期確認 |
| FCM | 家族端末への確認通知 |

## 4. Firestoreデータモデル

```text
groups/{groupId}
  name
  timezone
  createdAt

groups/{groupId}/members/{uid}
  role: elder | family
  isAdmin
  displayName
  joinedAt

groups/{groupId}/routines/{routineId}
  type: wake | meal | walk | sleep
  expectedTime
  graceMinutes
  enabled
  promptEnabled

groups/{groupId}/careEvents/{eventId}
  routineId
  type: wake | meal | walk | sleep
  actorUid
  triggerSource: spontaneous | pet_prompt | family_prompt
  occurredAt
  createdAt
  syncedAt
  syncState: synced | pending | unknown
  source: elder_app

groups/{groupId}/dailySummaries/{date}
  events
  petState
  completedCount
  unconfirmedCount
  syncState: synced | pending | unknown
  updatedAt

groups/{groupId}/notifications/{notificationId}
  routineId
  date
  type: routine_unconfirmed | sync_unconfirmed
  dedupeKey
  state: sent | resolved | failed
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
  lastSeenAt
  pendingCount
  updatedAt
```

### イベントの重複と訂正

MVPでは、`routineId + localDate`を1日の予定の一意キーとします。同じ予定のボタンを複数回押した場合は新しい行動として増やさず、既存イベントの`updatedAt`を更新します。これにより、通信再送や多重タップで予定達成数や通知数が水増しされません。

将来、間食など同じ種類の行動を1日に複数回記録する場合は、`eventId`をUUIDにして、別途「予定の完了」と「自由行動」を分離します。

### 家族に見せるデータ

家族モードは原則として`dailySummaries`を参照します。生の`careEvents`はデバッグ・集計用途に限定し、家族が直接閲覧できる権限は付与しません。

## 5. 主な処理フロー

### 行動記録

```mermaid
sequenceDiagram
    participant E as 高齢者アプリ
    participant D as Firestore
    participant C as Cloud Functions
    participant F as 家族アプリ

    E->>D: careEventを1件追加（triggerSource付き）
    D->>C: 作成イベントを通知
    C->>D: dailySummaryとpetStateを更新
    F->>D: 当日のsummaryを購読
    D-->>F: タイムラインを更新
```

### 生活リズムの確認通知

```mermaid
sequenceDiagram
    participant S as Cloud Scheduler
    participant C as Cloud Functions
    participant D as Firestore
    participant N as FCM
    participant F as 家族アプリ

    S->>C: 定期チェックを起動
    C->>D: routine・careEvent・lastSeenAtを確認
    C->>D: dedupeKeyで通知済みか確認
    C->>N: 確認が必要な場合だけ通知を送信
    N-->>F: 家族端末に確認通知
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

### ペットとの関係性

ペット画面は単なる記録フォームにしません。MVPでは生成AIを使わず、次の定型反応を実装します。

- 起動時の挨拶
- お世話後の感謝
- 1日の記録に応じた表情・GIFの変化
- 次のお世話を「義務」ではなく「ペットからのお願い」として表示
- お願いの停止・延期

お世話のきっかけは`triggerSource`に記録し、通知なしで行われた行動を評価できるようにします。

## 7. オフラインと重複処理

- `occurredAt`は端末で操作した時刻、`createdAt`はサーバー登録時刻として分ける
- オフライン中のイベントは端末側に保持し、通信復旧後に同期する
- 画面上の同期状態を`同期済み・未同期・確認不能`の3状態で表示する
- Cloud Functionsは同じイベントを複数回処理しても結果が壊れないようにする
- 通知は`groupId + routineId + date + type`を`dedupeKey`として重複送信を防ぐ
- サーバーが一定時間端末と同期できない場合は、生活上の異常ではなく「同期確認」として扱う
- 家族への通知は、未同期・未確認の原因を区別して表示する

## 8. 実装段階

### 現在

- JavaのAndroidプロトタイプ
- 端末内でのペット表示と行動記録
- Firebase Authenticationの依存関係とログイン導線を実装済み（設定ファイル未配置時はデモモード）

### 次段階

1. Firebase Authと家族グループ
2. FirestoreへのcareEvent保存
3. 家族タイムライン
4. Cloud FunctionsによるdailySummary更新
5. Cloud SchedulerとFCMによる確認通知

## 9. アーキテクチャ上の未決定事項

- Cloud Functionsの実装言語とリポジトリ構成
- 招待コード・招待リンクの有効期限と再利用防止
- Firestoreのイベントを分析用に別コレクションへ複製するか
- 生活リズムの許容遅延時間と同期確認の待機時間
- 実験終了後のデータ削除・匿名化の方法
