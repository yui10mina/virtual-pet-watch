# 実装設計図 v2（2026-09-02）

`architecture.md` の方針（1タップ・間接センシング・事実ベースのタイムライン・確認判定はサーバー側・Firebaseサーバーレス）は変えません。
変えるのは「今のコードから実験可能なMVPまでを、4人で8週間で作れる形」に落とすための構造と、決め切れていなかった仕様です。
`schedule-2026-09.md` の週次計画と対応しています。

## 1. 現状コードからの変更点（要約）

| 観点 | 現状 | v2 |
| --- | --- | --- |
| 画面 | `Activity`直継承、Viewをコードで生成、`res/`なし | `AppCompatActivity`＋XMLレイアウト＋`strings.xml`。フォント拡大・多言語・レビューのため |
| 構造 | Activityが認証・Firestore・表示を全部持つ | `ui`／`domain`／`data`／`notify`に分割。ActivityはFirestoreを直接触らない |
| 役割 | 初回記録時に暗黙で`elder`。家族はPR #3の招待で`family` | 初回ログイン後に**役割選択画面**で明示。`users/{uid}.role`で起動先を分岐 |
| グループ | 「高齢者UID＝groupId」は暫定 | **正式仕様**にする（1グループ＝高齢者1名＋家族N名）。グループ作成フローは作らない |
| careEvents | クライアントが`syncState:"synced"`と`syncedAt`を書く | クライアントは`occurredAt`（端末時刻）だけ。`createdAt`／`updatedAt`はサーバー時刻。同期状態は**派生値**にする |
| 同期表示 | Taskの成否で「同期済み／同期失敗」 | Firestoreオフライン永続化を前提に`hasPendingWrites`で「送信待ち／同期済み」。オフラインを失敗と表示しない |
| 家族の読み取り | `dailySummaries`（未実装） | 同じ。Cloud Functionsが`careEvents`から再計算 |
| 通知 | 未実装 | 高齢者：端末ローカル通知（おねがい）。家族：Cloud Functions→FCM（確認通知）。両者を明確に分ける |
| テスト | なし | domainはJUnit、ルールはエミュレータ、FunctionsはVitest、E2Eは手順書 |

## 2. 全体構成

```mermaid
flowchart LR
    subgraph App["Androidアプリ（Java・同一APK）"]
        E["高齢者モード<br/>PetActivity"]
        F["家族モード<br/>FamilyHomeActivity"]
        N["notify<br/>AlarmManager・FCM受信"]
    end
    A["Firebase Auth"]
    D[("Cloud Firestore<br/>asia-northeast1")]
    C["Cloud Functions (TS)<br/>onCareEventWritten<br/>checkRoutines"]
    S["Cloud Scheduler<br/>15分ごと"]
    M["FCM"]

    E -->|careEvents 書込| D
    E -->|devices.lastSeenAt| D
    F -->|dailySummaries / notifications 購読| D
    F -->|routines 設定| D
    A -.-> E
    A -.-> F
    D -->|トリガ| C
    S --> C
    C -->|dailySummaries / notifications| D
    C -->|確認が必要なときだけ| M
    M --> N
    N -->|おねがい通知| E
```

## 3. 画面と遷移

```mermaid
flowchart TD
    Start([起動 MainActivity]) --> Cfg{google-services.json あり?}
    Cfg -->|なし| Demo[PetActivity デモモード]
    Cfg -->|あり| Auth{ログイン済み?}
    Auth -->|いいえ| Login[LoginActivity]
    Login --> Role
    Auth -->|はい| Role{users/uid.role}
    Role -->|なし| Select[RoleSelectActivity<br/>「ペットを育てる」/「家族として見守る」]
    Select -->|本人| Pet
    Select -->|家族| Join[JoinGroupActivity<br/>招待コード入力]
    Join --> Family
    Role -->|elder| Pet[PetActivity]
    Role -->|family| Family[FamilyHomeActivity]
    Pet -->|初回| Choose[ChoosePetActivity<br/>6種から選ぶ]
    Pet --> Invite[InviteActivity<br/>招待コード表示]
    Family --> Routine[RoutineSettingsActivity]
    Family --> Notif[NotificationsActivity]
```

### 高齢者モード（PetActivity）

- 1画面完結。上部にペット領域（時間帯で背景切替）、中央に短いメッセージ、下部に**4枠の固定ボタン**（左上は「おはよう」と「おやすみ」を交互に出す1ボタン（最後に押した方で決める。昼寝も記録でき、起床・就寝は1日5回まで）、ほかは ごはん・おさんぽ・おくすり）。種別は5つ（wake, meal, walk, sleep, medicine）。
- ボタンは80dp以上、間隔24dp以上、フォント22sp以上。色だけで状態を伝えない（文字・記号を併記）。
- お世話ボタンは絵を文字の上に置く（文字は24sp）。横に並べると、幅360dpの端末や文字を大きくした端末で4文字が切れた。それでも入らないときだけ16spまで小さくする。記録済みの時刻は、絵の右側の空きに収まる大きさにする（PR #100）。
- 文字を大きくした端末での本人画面（PR #102）：吹き出しが3行以上になる端末では、その分だけ部屋を高くし、窓・ふうりん・棚を下げる。高さは、いま出ている言葉ではなく、ふだん出る中でいちばん長い言葉（`PetActivity.BUBBLE_LONGEST`）で決める（言葉が変わるたびにボタンが動かないように）。日記の1行と「とりけす」が見える高さは残し、足りない端末では小物が隠れるほうを選ぶ。題名は入らないときだけ小さくする。日記の見出しが入らないときは「◯◯が書きました」を出さない。「とりけす」は、横に置くと文に5文字分の幅が残らないとき、文の下に置く。
- 記録後：ペットが「ありがとう」を表示し、ボタンが白地になって時刻を出す。同じボタンを再度押しても件数は増えず時刻だけ更新。日記は新しい順で、押してから10秒だけ日記のその行（いちばん上）に「とりけす」（新しい記録は削除、時刻の更新は前の時刻に戻す）。
- 時刻の枠が複数ある種別は「直近の過ぎた枠が未記録ならそこ、でなければ一番近い枠」に記録する（`Routines.targetSlot`）。その枠を 1 時間以上前に記録済みなら次の空き（設定の枠数より多くても 1 日 5 回まで記録できる。`Routines.recordKey`）。ペットの空腹は設定の枠で決める（端末・サーバー同じ規則）。
- 同期表示：`同期済み`／`送信待ち`の2語だけ。エラー語（失敗）は通信以外の例外時のみ。
- ペット：初回に6種から選ぶ。はじめは卵で、最初のお世話（どのボタンでも）で生まれる。卵かどうかは端末だけが覚え、「とりけす」でも戻さない。すでにお世話の記録や点がある人には卵を出さない。
- 成長：`pet/growth`の点が60点（`PetGrowth.GROW_POINTS`）で育ち、姿と名前が変わる。48点からは「もうすぐ大きくなれそう」と言葉だけで伝え、点数・残りは見せない。「とりけす」が出ているあいだは待つ。一度育ったら端末で覚えて戻さない。
- 部屋の小物：同じ点が10点増えるごとに、ペットが小物を1つ見つけてきて部屋に置く（`RoomItems`。花・ふうりん・だるま・こま・まねきねこの順、60点は進化の番で出さず、70点でざぶとん）。点数は見せず、うれしい顔と言葉で伝える。待つ条件は成長と同じ。置いた数は端末だけが覚え（`PetStore`）、「とりけす」で点が戻っても片づけない。入れ直したときは点から数え直す。サーバーに新しいデータは無く、家族画面には出ない（決定D9）。
- 「家族を招待」ボタンは小さく、ヘッダー側に置く（主操作を邪魔しない）。
- 説明・同意（初回のみ）：本アプリが見守り・緊急通報の代替ではないこと、記録される内容、削除方法。

### 家族モード（FamilyHomeActivity）

- 当日の`dailySummaries/{localDate}`を`addSnapshotListener`で購読（フォアグラウンドのみ、当日1ドキュメント）。
- 表示は事実ベースの文：「7:45 起きたよ ☀」「12:10 ごはんを食べたよ」。
- 上部チップ：`同期済み`／`未同期（端末と連絡が取れていません）`／`確認待ち（起床の予定時刻を過ぎています）`。未同期と未確認は色も文言も分ける。
- 生の`careEvents`は表示しない。`triggerSource`も表示しない（評価用メタデータ）。
- 設定：生活リズム（種別ごとに予定時刻・許容遅延・有効・おねがい通知の有無）。
- 通知履歴：`notifications`を新しい順に20件。

## 4. Androidアプリの構造

```text
jp.ac.example.virtualpetwatch
├─ VirtualPetApp.java            Application。通知チャネル作成、Firestore設定
├─ ui/
│  ├─ common/   MainActivity(ルーティング), LoginActivity, RoleSelectActivity, ConsentActivity, ErrorPresenter
│  ├─ elder/    PetActivity, ChoosePetActivity, InviteActivity（PetLook: 種類と段階→絵と名前、PetStore: 端末の控え）
│  └─ family/   FamilyHomeActivity, JoinGroupActivity, RoutineSettingsActivity, NotificationsActivity
├─ domain/      Android依存なし（JUnitで単体テスト）
│  ├─ CareType (wake/meal/walk/sleep, ラベル, 文言)
│  ├─ PetState (hungry/normal/sleeping) と PetStateCalculator(時刻, 当日イベント)
│  ├─ TimeOfDay (morning/day/night → 背景)
│  ├─ RoutineSchedule (予定時刻＋許容遅延 → 次回発火時刻)
│  └─ SyncStatus (hasPendingWrites, lastSeenAt → 同期済み/送信待ち/未同期)
├─ data/        Firestore・Authを隠す。Task<T> または ListenerRegistration を返す
│  ├─ AuthRepository, ProfileRepository(users), GroupRepository(members)
│  ├─ CareEventRepository, RoutineRepository, SummaryRepository, NotificationRepository
│  ├─ InviteRepository (PR #3 の FamilyInviteRepository を移動)
│  ├─ DeviceRepository (FCMトークン, lastSeenAt)
│  └─ UsageLogRepository (評価ログ)
├─ notify/
│  ├─ PetPromptScheduler   AlarmManager.setAndAllowWhileIdle で routine 時刻に登録
│  ├─ PetPromptReceiver    通知表示。アクション「できたよ」→ CareEventRepository(pet_prompt)、「あとで」→30分後
│  ├─ BootReceiver         再起動後に再登録
│  └─ FcmService           家族端末での受信・表示
└─ res/  layout/, values/strings.xml, values/dimens.xml(ボタン80dp等), drawable/(ペット画像), values-night/
```

規約：

- `ui`は`domain`と`data`だけを呼ぶ。`com.google.firebase.*`のimportは`data`と`notify`に限定。
- `domain`は`android.*`をimportしない。
- Firestoreのフィールド名は`data/FirestoreFields.java`に定数化し、ルール・Functionsと綴りを揃える。
- 依存追加は`firebase-messaging`、`appcompat`、`material`、`glide`、`firebase-crashlytics`まで。ViewModel／DIは入れない（規模に対して過剰）。

## 5. Firestoreデータモデル v2

```text
users/{uid}
  role: elder | family
  groupId
  displayName
  updatedAt

invites/{code}                     # PR #3 のまま
  groupId, createdBy, role: family, status: active | claimed, expiresAt, createdAt, claimedBy, claimedAt

devices/{uid}_{installId}
  uid, groupId, role, fcmToken?, platform: android, appVersion
  lastSeenAt                       # 高齢者端末: 起動時と記録時に更新（ハートビート）
  updatedAt

groups/{groupId}                   # groupId == 高齢者の uid（正式仕様）
  name, timezone, createdAt, updatedAt

groups/{groupId}/members/{uid}
  role: elder | family, isAdmin, displayName, joinedAt, inviteCode?

groups/{groupId}/routines/{type}   # type == wake | meal | walk | sleep | medicine（1種別1件）
  slots: [                         # 時刻の枠 1〜5 件（wake / sleep は 1 件）。配列の位置が枠の識別子になる
    { expectedTime: "07:30",       # グループの timezone で解釈
      graceMinutes: 90,
      enabled: true,
      promptEnabled: true }        # 高齢者端末のおねがい通知
  ]
  expectedTime, graceMinutes, enabled, promptEnabled   # 先頭の枠の写し（旧形式の読み手のため）
  updatedBy, updatedAt

groups/{groupId}/careEvents/{routineId}_{localDate}
  routineId                        # 枠の識別子: 先頭の枠は type そのもの、2つ目以降は "{type}_1"〜"{type}_3"
  type, label
  actorUid
  triggerSource: spontaneous | pet_prompt | family_prompt
  occurredAt                       # 端末時刻（ボタンを押した瞬間）
  createdAt, updatedAt             # serverTimestamp
  localDate: "2026-09-02"
  source: elder_app
  ttlAt                            # createdAt + 90日（TTLポリシー用）

groups/{groupId}/dailySummaries/{localDate}     # Functions のみ書込
  items: [{ type, label, occurredAt, syncDelaySec }]
  routineStatus: { wake: done | waiting | unconfirmed, meal: ..., walk: ..., sleep: ... }
  petState: hungry | normal | sleeping
  deviceSync: synced | unknown     # devices.lastSeenAt が閾値内か
  completedCount, unconfirmedCount
  timeZone                         # グループの timezone。家族端末が別のタイムゾーンでも本人側の時刻で表示する
  updatedAt

groups/{groupId}/notifications/{dedupeKey}      # Functions のみ書込
  dedupeKey == "{localDate}_{routineId}_{kind}"
  kind: routine_unconfirmed | sync_unconfirmed
  routineId, localDate
  state: sent | failed | resolved
  sentAt, resolvedAt?, recipientCount
  message                          # 実際に送った文言（柔らかい事実）

groups/{groupId}/pet/profile                    # 本人が選んだペット。家族は読めない
  species: mochinosuke | chanomaru | yuzupi | kinakota | shizupo | hanamoko
  updatedAt

groups/{groupId}/pet/growth                     # Functions のみ書込。家族は読めない
  points                           # 合計。休んでも減らない。進化する点数はアプリが持つ
  days: { "2026-12-16": 5, ... }   # 直近 30 日の日ごとの点（数え直し用）
  updatedAt

groups/{groupId}/usage/{localDate}_{uid}        # 評価ログ（メンバーが自分の分だけ加算。読取はAdminのみ）
  uid, localDate                   # ドキュメントIDと同じ値をフィールドにも持つ（範囲検索とルール検証のため）
  appOpens, timelineViews, promptsShown, promptsTapped, updatedAt
```

変更理由：

- `syncState`／`syncedAt`をクライアントから外す。端末が「同期済み」と自己申告する設計は矛盾するため、`createdAt - occurredAt`（同期遅延）と`devices.lastSeenAt`（端末と連絡が取れているか）から**サーバーが**派生させる。
- `routines`のドキュメントIDを`type`にして「1種別1件」を保証し、時刻の枠は`slots`配列で持つ。`careEvents`の`routineId`は枠の識別子（`meal`, `meal_1` …）で、`dailySummaries.routineStatus`のキーと`notifications.routineId`も同じ。枠の添字は保存時の並び（アプリが時刻順に並べて保存する）。家族が当日に枠を並べ替え・削除すると、その日の記録と枠の対応が入れ替わりうる（許容）。
- `notifications`のドキュメントIDを`dedupeKey`にして、トランザクションの「無ければ作る」だけで重複を防ぐ。
- `usage`を追加し、`evaluation.md` §3の指標（起動継続率・閲覧数・催促反応率）をログから出せるようにする。
- `pet/growth`は本人の端末に書かせず、`careEvents`からサーバーが数える。1記録1点、起床・就寝は1日各2点まで、おくすりは0点、1日8点まで。その日の点を数え直して前回との差を合計に足すので、重複処理に強く「とりけす」も反映される。`careEvents`は90日で消えるため合計を別に持ち、30日より前の日付は数え直さない（期限切れの削除で減らさない）。
- `ttlAt`でFirestore TTLポリシーを使い、保存期間の課題（README「次の設計課題」）を閉じる。

## 6. Firestoreルール v2（権限表）

| コレクション | elder（本人） | family | Functions（Admin） |
| --- | --- | --- | --- |
| `users/{uid}` | 自分：read／create（role=elder, groupId=uid）／update（roleとgroupIdは不変） | 自分：read／create（招待claimと同一トランザクション） | 全部 |
| `invites/{code}` | 管理者として create／delete。listは不可 | 有効なコードだけ get、claimへの update | — |
| `groups/{g}` | 自分のグループのみ create／read／update（name, timezone） | read | 全部 |
| `members` | read。自分をelder管理者として初回create | read。招待claim時に自分をfamilyとしてcreate | 全部 |
| `routines` | read | read／create／update（`type`一致、`slots`1〜5件・wake/sleepは1件、各枠の`expectedTime`形式と`graceMinutes`0〜240） | read |
| `careEvents` | 自分のイベントを create／update（`actorUid==uid`、`routineId`が`type`の枠、IDが`{routineId}_{localDate}`、`occurredAt is timestamp`、`syncState`系フィールド禁止）。delete は自分の記録を`createdAt`から10分以内だけ（押し間違いの取り消し） | **不可** | read |
| `dailySummaries` | read | read | write |
| `notifications` | read | read | write |
| `pet/profile` | read／create／update（`species`は6種のどれか） | **不可** | 全部 |
| `pet/growth` | read | **不可** | write |
| `devices/{id}` | 自分の端末のみ read／write | 同じ | read |
| `usage/{date}_{uid}` | 自分の分のみ create／update | 同じ | read |

`firestore.rules`はPR #3の内容をベースに、`routines`／`devices`／`usage`を追加し、`validCareEvent()`から`syncedAt`・`syncState`を外します。ルールの変更はすべて`tests/rules/`のエミュレータテストと一緒にPRにします。

## 7. Cloud Functions（TypeScript・`functions/`・asia-northeast1）

| 関数 | トリガ | 処理 |
| --- | --- | --- |
| `onCareEventWritten` | `groups/{g}/careEvents/{e}` の onDocumentWritten | 当日の`careEvents`を全件読み、`dailySummaries/{localDate}`を**毎回再計算**（差分更新にしない。重複処理に強い）。`petState`と`routineStatus`も更新。本人が「とりけす」で記録を消した場合も同じく再計算する（家族の行は消える／前の時刻に戻る）が、解消済み（resolved）にした通知は戻さず、再送もしない（重複防止キー）。続けて、その日の成長ポイントを数え直して`pet/growth`に反映する（失敗しても要約には影響させず、次の記録で追いつく） |
| `checkRoutines` | onSchedule 15分ごと（Cloud Scheduler、JST） | 全グループの`routines`を枠ごとに評価。`now > expectedTime + graceMinutes`かつ当日の`careEvents/{routineId}_{date}`が無い → `notifications/{date}_{routineId}_routine_unconfirmed`をトランザクションで作成（既存なら何もしない）→ 作成できた場合だけ家族の`devices.fcmToken`へ送信。`devices.lastSeenAt`が6時間より古く、かつ待ち中のroutineがある → `sync_unconfirmed`を同様に1回だけ。送信は08:00〜21:00に限定 |
| `onInviteClaimed`（任意） | `invites/{code}` の onDocumentUpdated | 家族端末へ「参加できました」ローカル通知用の軽い書込。W4以降に余裕があれば |

方針：

- 判定ロジック（`evaluateRoutine(now, routine, events, lastSeenAt)`）は純関数にして`functions/src/domain/`に置き、Vitestで境界（許容遅延ちょうど、日付境界、timezone）をテストする。
- 通知文面は否定形を避ける：「おじいちゃんの朝が、いつもよりゆっくりみたいです」「今日はまだアプリと連絡が取れていません」。通知本文に健康・生存の語を使わない。
- 送信失敗（`messaging/registration-token-not-registered`）はトークンを削除し、`notifications.state=failed`にする。
- コスト：15分ごと＝1日96回。グループ数10で読取は1回あたり数十ドキュメント。Blaze無料枠内に収まるが、予算アラートを必須にする。

## 8. 高齢者端末の「おねがい」通知

- `routines`の`promptEnabled`な枠ごとに（request code は枠ごとに固定）、`PetPromptScheduler`が`AlarmManager.setAndAllowWhileIdle`（RTC_WAKEUP）で`expectedTime`に登録する。分単位の正確さは不要なので`SCHEDULE_EXACT_ALARM`は要求しない。
- 通知は専用チャネル「ペットのおねがい」（重要度 高）。本文は「お腹がすいたよ 🐶」のように**ペットの一人称**。アクション：「できたよ」（`CareEventRepository.saveCareEvent(type, routineId, label, pet_prompt)`）／「あとで」（30分後に再登録、当日2回まで）。
- 既に当日の記録がある枠は通知しない。就寝後（sleep記録後）は翌朝まで通知しない。
- Android 13以上では`POST_NOTIFICATIONS`を役割選択後に説明付きで要求する。拒否時はアプリ内でペットが同じ文言を表示する（通知なしでも機能する）。
- `BootReceiver`（`RECEIVE_BOOT_COMPLETED`）で再登録。`routines`変更時（家族が設定）は`PetActivity`が購読して再登録。
- 表示・タップは`usage.promptsShown`／`promptsTapped`に加算する（催促反応率）。

## 9. オフラインと同期状態

- Firestore Android SDKのオフライン永続化（既定で有効）を使う。独自キューは作らない。
- 当日の`careEvents`を`addSnapshotListener(MetadataChanges.INCLUDE)`で購読し、`snapshot.getMetadata().hasPendingWrites()`で「送信待ち」を表示する。`Task`の完了待ちで成否を判定しない（現行の「同期失敗」表示を廃止）。
- `occurredAt`は端末時刻。`createdAt`はサーバー時刻。差が10分以上なら`dailySummaries.items[].syncDelaySec`に残し、家族画面では「（あとから届きました）」と添える。
- ハートビート：`PetActivity.onResume`と記録時に`devices.lastSeenAt`を更新。Functionsはこれが6時間より古いときだけ`sync_unconfirmed`を判定する。単なる通信遅延では通知しない。
- 家族画面の3状態：`同期済み`（lastSeenAt が閾値内）／`未同期`（閾値超過）／`確認待ち`（routine が unconfirmed）。未同期は健康の話ではないと画面文言で明記する。

## 10. 評価ログとエクスポート

- アプリ側：`usage/{localDate}_{uid}`に`FieldValue.increment`で加算するだけ（起動、タイムライン表示、おねがい表示・反応）。
- `careEvents.triggerSource`で自発行動率・ペット反応後行動率、`notifications`で確認通知数・重複数（dedupeにより常に0が期待値）、`dailySummaries.routineStatus`で予定達成率（補助）。
- `functions/scripts/export-evaluation.mjs`（Admin SDK、PMの端末でのみ実行）：`participantId`と`uid`の対応表（`participants.json`）はリポジトリ外で管理する。出力は4つのCSV：`events.csv`（participantId, date, eventType, occurredAt, createdAt, syncDelaySec, triggerSource）、`daily.csv`（participantId, date, role, appOpens, timelineViews, promptsShown, promptsTapped）、`summaries.csv`（participantId, date, completedCount, unconfirmedCount, wake, meal, walk, sleep, medicine, otherSlots, deviceSync。`otherSlots` は 2 つ目以降の枠を `meal_1=done;meal_2=waiting` の形で）、`notifications.csv`（participantId, date, kind, routineId, state, recipientCount, createdAt, sentAt）。メールアドレス・表示名・通知本文・生のuidは出さない。
- 指標の出し方（evaluation.md §3）：起動継続率＝`daily.csv`で`appOpens>0`の日数÷期間日数、行動記録数・自発行動率・ペット反応後の行動率＝`events.csv`の`triggerSource`集計、記録継続日数＝`events.csv`の日付の種類数、予定達成率＝`summaries.csv`の`done`÷（`done`＋`unconfirmed`）、催促反応率＝`daily.csv`の`promptsTapped`÷`promptsShown`、家族タイムライン閲覧数＝`timelineViews`合計、確認通知数＝`notifications.csv`の行数、重複通知数＝同じ`(participantId, date, routineId, kind)`の重複（dedupeにより0が期待値）。
- 実験終了後：`export`→参加者への削除案内→`groups/{g}`配下をAdminスクリプトで削除。

## 11. ビルド・CI・配布

- GitHub Actions：`assembleDebug`＋`lintDebug`＋`test`（JUnit）／`functions`の`npm ci && npm test && npm run build`／`firebase emulators:exec`でルールテスト。
- ブランチ運用は`development-plan.md`のまま。`firestore.rules`と`functions/`の変更は「デプロイした人がPRに日時を書く」。
- 配布：Firebase App Distribution（テスター＝参加者の家族）。高齢者端末は家族または班員が直接インストール。
- 署名：リリース用keystoreはリポジトリ外（1名が保管、パスワードはチームのパスワード管理へ）。
- Crashlyticsを入れ、参加者に連絡せずクラッシュを把握する。

## 12. テスト戦略

| 層 | 手段 | 対象 |
| --- | --- | --- |
| domain（Java） | JUnit 4 | PetStateCalculator、RoutineSchedule、SyncStatus、CareType変換 |
| Firestoreルール | `@firebase/rules-unit-testing`＋エミュレータ | 権限表（§6）の許可・拒否を全部。グループ外ユーザー、家族のcareEvents書込、招待の再利用 |
| Functions | Vitest（純関数）＋エミュレータ（統合1本） | `evaluateRoutine`の境界、`dailySummaries`再計算、dedupe |
| アプリ結合 | 手順書（2端末） | `requirements.md` §6の受け入れ条件、機内モード→復帰、再起動後のおねがい通知 |
| 運用 | 週次チェック | Firebase利用量、Crashlytics、通知失敗数 |

## 13. 企画書（proposal_v2）との差分と扱い

| 企画書の記載 | v2での扱い | 理由 |
| --- | --- | --- |
| 巨大2ボタン（ごはん・おさんぽ） | 4枠（5種別。起床／おやすみは1ボタンで交互、おくすりを追加。D4-2） | 起床・就寝が確認通知とペット状態の判定に必要。`requirements.md`と一致 |
| 歩数自動計測（Foreground Service） | MVP外。M3後に余裕があれば`walk`の補助情報として検討 | 権限・電池・Android 14のFGS種別対応で1〜2週かかる |
| 起床が過去平均より2時間遅いときに通知 | 家族が設定した予定時刻＋許容遅延で判定 | 平均には履歴が必要で実験初週に使えない。設定値の方が説明しやすい |
| Composeで画面実装 | JavaのXMLレイアウト | 既存コードとチームの合意（Java）を優先 |
| 毎日12:00に判定 | 15分ごとに判定し、送信時間帯を08:00〜21:00に制限 | 種別ごとに予定時刻が違うため |
| Firestoreの`/logs`・`/steps` | `careEvents`・`usage` | データモデルを1系統に統一 |

## 14. 未決定事項（W0で決める）

- Blazeプランへの変更可否（→ 不可なら`schedule-2026-09.md` §6 Plan B）
- 許容遅延の既定値（案：起床90分、ごはん120分、おさんぽ180分、おやすみ判定なし）
- 未同期とみなす閾値（案：`lastSeenAt`から6時間）
- ペット画像の入手方法（班員作成か、ライセンスの明確な素材か）
- 実験参加者への配布方法（App Distribution か APK直接）
