# 仮想ペット見守り — Claude 向けの前提

Android（Java）＋ Firebase の「仮想ペット見守り」。高齢者を「監視される側」から「ペットを育てる主体」に変える（役割の反転）。
本人は 1 タップで記録し、家族は押した事実だけをタイムラインで見る。健康・安否の推測、緊急通報の代わりにはしない。
最初に `docs/requirements.md` §1・§4、`docs/architecture-v2.md`、`docs/decisions.md` を読む。提案やフィードバックの判定は `docs/design-principles.md`（P1〜P11、Q1〜Q8）に従う。

## 1. 進め方の決まり

- **マージは、本人が PR 番号を挙げて指示したときだけ**。自分の判断でマージ・本番配備（`firebase deploy`）をしない。配備は「#NN をマージした。配備して」の指示で行う
- **アカウント作成・ログイン・パスワード入力はしない**。エミュレータのログインは本人が行う。テストアカウントは `docs/acceptance-checklist.md`「準備」にある（パスワードは書かない）
- **費用**: Blaze に ¥500 の予算アラート。Firestore の読み取り回数が増える変更は先に見積もって伝える
- **レビューの扱い**: PR の「@claude レビューして」の指摘は、まず「指摘｜妥当性｜対応」の表を本人に見せ、了承を得てから直す。直したら同じ表を PR にコメントする
- **文言**: 本人画面はペット目線。同期状態・件数・達成率・家族への言及・健康の推測を本人に見せない。家族画面は事実のみ（「起きたよ 7:45」）
- **PR の分け方**: サーバー（ルール・Functions）→ アプリ → 文書の順に小さく分ける。本文は日本語。文書だけの変更でも PR にする
- **エミュレータ**: `Pixel_4` を JST で起動する（§2）。UI の確認は `uiautomator dump` と `screencap` で行う。本番ルールが古いと書き込みが拒否されるので、ルール変更を含む PR は配備後に通しで確認する
- **時期**: 11 月の実験は終わった（本人の確認 2026-12-16）ので、新しい機能を入れてよい。配布済みの版と食い違わないよう、ルールとデータ構造の互換性は保つ

## 2. コマンド

```bash
# Android: ビルド・単体テスト・lint（JAVA_HOME は Android Studio の JBR）
export JAVA_HOME="C:\Program Files\Android\Android Studio\jbr"; ./gradlew -q :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

```bash
# Cloud Functions: 単体テスト・型チェック（lint は無い）
cd functions && npx vitest run && npm run -s build
```

```bash
# Firestore ルールのテスト（エミュレータ。PATH に JBR の bin が要る）
firebase emulators:exec --only firestore --project demo-rules-test "npm --prefix tests/rules test"
```

```bash
# Functions のスモーク（要約・通知の流れ）
firebase emulators:exec --only functions,firestore --project demo-vpw "node functions/scripts/emulator-smoke.mjs"
```

```bash
# エミュレータ起動（日本時間。名前解決が通らないときは -dns-server 8.8.8.8 を足す）
"C:/Users/iniad/AppData/Local/Android/Sdk/emulator/emulator.exe" -avd Pixel_4 -no-snapshot-load -no-boot-anim -timezone Asia/Tokyo
```

```bash
# adb（Git Bash ではパス変換を止める）。デバッグ版の時刻固定・おねがい通知は docs/dogfooding.md
export MSYS_NO_PATHCONV=1; "C:/Users/iniad/AppData/Local/Android/Sdk/platform-tools/adb.exe" install -r app/build/outputs/apk/debug/app-debug.apk
```

```bash
# 索引（§3）が最新か。古い行と、索引に無い文書を表示する
node scripts/claude-md-status.mjs
```

## 3. ディレクトリ索引（最終確認コミット付き）

右端は「そのパスを最後に変えたコミット」（`git log -1 --format=%h -- パス`）を、説明を確認した時点で記録したもの。
`node scripts/claude-md-status.mjs` が、いまのコミットと食い違う行を「古い」と知らせる。手順は §4。

| パス | 内容 | 最終確認 |
| --- | --- | --- |
| `app/src/main/java/jp/ac/example/virtualpetwatch/domain` | Android 依存なしの判定。種別 `CareType`（5 つ）、時刻の枠 `RoutineSchedule`／`SlotKey`／`Routines`（どの枠に記録するか）、ペット状態 `PetStateCalculator`（昼寝対応）、おはよう／おやすみの交互 `WakeSleepButton`、時間帯 `TimeOfDay`、ペットの種類 `PetSpecies`（id はルールと同じ）、進化の判定 `PetGrowth`（60 点）、部屋の小物 `RoomItems`（10 点ごとに 6 個）、日記の並び `DiaryOrder` | e125a38 |
| `app/src/main/java/jp/ac/example/virtualpetwatch/data` | Firestore の読み書き。`FirestoreFields`（フィールド名の正本）、careEvents（枠ごとの記録と 10 秒の取り消し `undo`）・routines（`slots` 配列、旧形式も読む）・dailySummaries（枠ごとの状態）・notifications・usage・devices の各 Repository、ペットの種類と成長 `PetRepository` | 7966000 |
| `app/src/main/java/jp/ac/example/virtualpetwatch/notify` | 本人端末の「おねがい」通知（AlarmManager、枠ごと）、通知アクション、再起動後の再登録、端末内の写し `PromptStore`（記録済みの枠と寝ているか）、家族向け FCM 受信 | f967e5c |
| `app/src/main/java/jp/ac/example/virtualpetwatch/ui/elder` | 本人のペット画面 `PetActivity`（部屋のシーン、4 枠のボタン: おはよう／おやすみ交互・ごはん・おさんぽ・おくすり、新しい順の日記と 10 秒の「とりけす」、卵・誕生・進化、見つけてきた小物）、6 種から選ぶ `ChoosePetActivity`、種類→絵と名前 `PetLook`、端末の控え `PetStore`（選んだ種類・卵・進化済み・置いた小物の数）、招待コード発行 | eb1e098 |
| `app/src/main/java/jp/ac/example/virtualpetwatch/ui/family` | 家族ホーム（きょうの様子・枠ごとのタイムライン）、生活リズム設定（種別ごとに時刻を 5 つまで追加。お薬の注記）、お知らせ履歴、招待コードで参加 | fec55fe |
| `app/src/main/java/jp/ac/example/virtualpetwatch/ui/common` | 起動時の振り分け `MainActivity`、ログイン、役割選択、説明・同意 `ConsentActivity`／`ConsentStore`（版 4。上げると再表示）、種別の絵と色 `CareTypeUi` | 7966000 |
| `app/src/main/java/jp/ac/example/virtualpetwatch/VirtualPetApp.java` | アプリ本体（通知チャネル、Firestore 永続化の設定） | a702e26 |
| `app/src/main/res` | レイアウト・文言（`values/strings.xml` に同意文も）・色・寸法・自前のベクター絵（ペット 12 体×4 つの顔と卵 6 枚は `docs/ui-proposal/characters` から変換。直接は直さない。部屋の小物、線アイコン。おくすりは `ic_pill`。見つけてくる小物 `room_*.xml` は `docs/ui-proposal/room-items` から変換） | eb1e098 |
| `app/src/debug` | デバッグ版だけの受信機（おねがい通知の即時表示 `--es slot meal_1`、時刻固定で部屋を見る、ペットの成長を試す `DebugPetReceiver`、クラッシュ確認）。リリースには入らない | e125a38 |
| `app/src/test` | JUnit 66 件（domain の判定ロジック: 枠の選び方、ペット状態、交互ボタン、成長、部屋の小物、日記の並び） | e125a38 |
| `app/build.gradle.kts` | `versionCode`／`versionName`（配布のたびに上げる）、依存、署名設定の読み込み | e7dc9b4 |
| `firestore.rules` | 権限表（`docs/architecture-v2.md` §6）の実装。本人は自分の記録だけ（書いてから 10 分以内は削除可。createdAt はサーバー時刻に固定）、家族は要約だけ。routines の `slots`（1〜5、起床・おやすみは 1）。`pet/profile` は本人だけが書き、`pet/growth` は Functions だけ（家族はどちらも読めない）。フィールドの検証はここが最後の防衛線 | b74f957 |
| `tests/rules` | ルールのエミュレータテスト 76 件（`@firebase/rules-unit-testing`）。ルールを変えたら必ず同じ PR で足す | 82ed66b |
| `functions/src/domain` | 純粋な判定（枠ごとの評価 `routine.ts`、要約と空腹・昼寝 `summary.ts`、通知の計画と重複防止キー `notify.ts`、成長ポイントの数え方 `growth.ts`）。vitest 58 件 | b74f957 |
| `functions/src` | `index.ts`（`onCareEventWritten`、`checkRoutines` 15 分ごと）、`readers.ts`（Firestore 読み取り。`slots` 配列と旧形式、不正な枠は位置を保って無効）、`routineChecker.ts`、`summaryWriter.ts`、`growthWriter.ts` | b74f957 |
| `functions/scripts` | 運用スクリプト（Admin SDK）: 評価用 CSV の書き出し（summaries.csv に medicine・otherSlots）、参加者の削除、エミュレータのスモーク | b74f957 |
| `.github/workflows` | CI（Android ビルド・lint・単体、Functions、ルールテスト、リリース用の確認）と `@claude` レビュー | a0e1181 |
| `scripts` | リポジトリ補助。`claude-md-status.mjs`（この索引の鮮度確認） | 0ba8d11 |
| `.claude/skills` | Claude 用の skill: 提案の判定 `vpw-design-check`（P1〜P11・Q1〜Q8 で表にする）、新しい端末の確認 `vpw-device-check`。見出しで使うモデルと道具を指定する | fae0443 |
| `.claude/rules` | 触るファイルで効くルール（`paths:` で対象を絞る）: 本人画面 `elder-ui.md`、家族画面とお知らせ `family-ui.md`、データとルール `firestore-rules.md` | 86967d4 |
| `docs/requirements.md` | 要件定義（目的、利用者、FR、非機能、受け入れ条件 §6）。**正本** | 19ce46e |
| `docs/architecture-v2.md` | 現行の設計（画面、データモデル v2、ルール権限表、Functions、通知、オフライン、評価ログ、テスト戦略）。**正本** | 86967d4 |
| `docs/security.md` | 認証・ルール・個人情報・保存期間 90 日と削除・ルール検証結果 | 19ce46e |
| `docs/decisions.md` | 設計上の決定と理由（D1〜D9。ペットの成長は D7、部屋の小物は D9） | 608711a |
| `docs/design-principles.md` | 守る条件 P1〜P11 と判定の問い Q1〜Q8、班のフィードバック（2026-10-18）の最終判定と実装 PR の対応、エンタメ要素の判定（§4.4）。提案の判定はここを先に読む | 608711a |
| `docs/schedule-2026-09.md` | 9 月以降の週次計画、遅延時のルール、マイルストーン、タスク一覧。**日程の正本** | 922513a |
| `docs/evaluation.md` | 3 週間の実験、ログ指標、インタビュー項目 | fec55fe |
| `docs/release.md` | Crashlytics、App Distribution、リリース署名、配布記録、フィーチャーフリーズと RC | 922513a |
| `docs/acceptance-checklist.md` | 受け入れ条件の確認手順と結果（本人 E、家族 F、開発 D） | 86967d4 |
| `docs/test-battery-notification.md` | 放置試験、通知到達、オフライン復帰の手順 | 207e05b |
| `docs/dogfooding.md` | 実験前の班内試用、観点、不具合の重大度、デバッグ版の使い方 | 1aebeb3 |
| `docs/experiment-kit` | 参加者向け: 本人・家族の説明書、同意書ひな形、セットアップ手順、サポート、運用。日程は schedule に合わせる | 608711a |
| `docs/ui-proposal` | 採用した UI（案A「あたたかい部屋」＋家族画面）の根拠と引き継ぎ資料、画面の元データ。`characters/` はペットの絵の正本（SVG）と変換 `to_vector.py`。`room-items/` は部屋の小物 6 個の絵（SVG）と変換 `to_vector.py` | e125a38 |
| `docs/README.md` | docs の一覧と読む順 | e125a38 |
| `docs/architecture.md` | **旧版**（v1）。現行は `architecture-v2.md`。読む側に誤解させないよう冒頭の注記を保つ | 8be2ae3 |
| `docs/development-plan.md` | **旧版**（15 週の元計画）。現行は `schedule-2026-09.md` | 152946b |
| `docs/firebase-auth.md` | 初期の Auth 実装メモ。ログインとデモモードの確認方法は残っているが、画面の構成は古い | ac036eb |
| `docs/firebase-firestore.md` | 初期の Firestore 実装メモ。データモデルは `architecture-v2.md` §5 が現行 | ac036eb |
| `CHANGELOG.md` | 版ごとの変更（0.9.0 実験用 RC、0.9.1 班のフィードバック反映、未配布の実験後の変更） | 86967d4 |
| `README.md` | 企画の背景、基本方針、docs への入口、閲覧用の公開である旨 | 3fe5b1d |

## 4. 索引と文書の更新（毎回）

1. セッションの最初に `node scripts/claude-md-status.mjs` を実行する
2. 「古い」と出た行は `git log --oneline <記録>..HEAD -- <パス>` で変更を読み、説明が合わなければ直す。あわせて §5 の対応表で、そのコードに対応する文書が変更に追いついているか見る。追いついていなければ文書も直す
3. 「索引に無い」と出た文書は、行を足すか、不要なら `docs/README.md` とあわせて整理する
4. `node scripts/claude-md-status.mjs --write` でハッシュ列を更新し、作業中の PR に含める（文書だけの PR でもよい）
5. 古くなった文書は消さず、冒頭に「旧版。現行は ◯◯」と 1 行入れて索引の「内容」にも **旧版** と書く
6. 新しいディレクトリや文書を作ったら、同じ PR でこの索引に行を足す

## 5. コードと文書の対応（どちらかを変えたら、もう一方を見る）

| コード | 対応する文書 |
| --- | --- |
| `ui/elder`（本人画面）、`res/values/strings.xml` のペットの言葉 | `architecture-v2.md` §3、`experiment-kit/01-guide-elder.md`、`acceptance-checklist.md` E、`ui-proposal/` |
| `ui/family`（家族画面・生活リズム設定） | `architecture-v2.md` §3、`experiment-kit/02-guide-family.md`、`acceptance-checklist.md` F |
| `ui/common/ConsentActivity`、`strings.xml` の `consent_*` | `experiment-kit/03-consent.md`（同意書と同じ内容にする。項目を増やしたら `ConsentStore.CURRENT_VERSION` を上げる）、`security.md` |
| `notify`（おねがい通知） | `architecture-v2.md` §8、`test-battery-notification.md`、`dogfooding.md` |
| `data`、`firestore.rules`、`tests/rules` | `architecture-v2.md` §5・§6、`security.md`、`decisions.md` |
| `functions/src` | `architecture-v2.md` §7、`evaluation.md` §3（指標の出し方） |
| `functions/scripts` | `experiment-kit/06-operations.md`、`security.md` §8（削除）、`evaluation.md` |
| `app/build.gradle.kts` の版 | `CHANGELOG.md`、`release.md` §4〜5 |
| `.github/workflows` | `release.md`、`architecture-v2.md` §11 |
| 日程に関わる変更 | `schedule-2026-09.md` を先に直し、`experiment-kit/README.md` §1・`06-operations.md`・`release.md` §5 を合わせる |

## 6. 進行中（2026-12-31 時点）

- エンタメ要素: サーバー #86（配備済み）、アプリ #87（選ぶ・進化）・#88（日記を新しい順）・#89（卵）は main にマージ済み。判定と決定は `design-principles.md` §4.4、`decisions.md` D7・D6-3・D8
- **アプリは未配布**。配布済みの版でも点はたまるが、その同意文には成長の記録が書かれていない。使い続ける人がいるなら、同意文の版 4 が入ったアプリを早めに配る（版の番号は配布のときに上げる）
- 新しいアカウントでの通し（受け入れ E12）は本番につないで確認済み
- 家族側にペットの種類・成長が出ないこと（受け入れ F11）は familytest で確認済み（2026-12-31）
- 残りの確認: お願い通知からの誕生、実機（起動時間も見る。エミュレータでは開き直しに 5〜6 秒、1 回だけ 8 秒たっても空白）、TalkBack
- 次の段階: コインと図鑑は見送り、代わりに「おくりもの＋部屋の小物」、その次に「思い出のアルバム」（`design-principles.md` §4.4、2026-12-31）。小物は 6 個・10 点ごと（`decisions.md` D9）。アプリに実装した（#98。本番につないだ確認はまだ。受け入れ E15）
- 起動の振り分けは控え優先にした（#94）。Dependabot は 34 → 10 件（#93、配備済み）。残りは vitest 4 が要るテスト用で、手元の Node.js を 22 に上げてから

## 7. 学習記録（同じ失敗を繰り返さないために）

一度きりの指示ではなく、また起きそうなことだけを書く。増えすぎたら `.claude/rules` か skill に移す。

- **`git add` はファイルを指定する**。`git add docs` や `git add -A` でまとめて足さない。未追跡の `docs/persona-evaluation/` は本人のもので、公開リポジトリに出してはいけない（2027-01-01、プッシュの直前で止まった）
- **実行していない確認を「OK」と書かない**。PR の本文には、実際に走らせたコマンドと結果だけを書く（Functions に lint は無いのに「lint OK」と書いた。#86）
- **コードを変えた PR は、CI が終わってからマージする**。文書だけの PR は途中でもよいが、そのことを本人に伝える
- **デバッグ用の受信機は、アプリを開いた状態でだけ効く**。裏にあるときは何も起きない（Android が画面の起動を止める）
- **エミュレータの遅さとアプリの遅さを分ける**。起動時間は `Displayed` のログで内訳を見て、日を変えて測る（5〜8 秒の大半はエミュレータだった。#94）
- **画面は Pixel 4 の標準だけで確かめない**。幅 360dp と文字 1.3 倍でも撮る。お世話ボタンの文字切れは、Pixel 4 では余裕が約 2dp あって出ず、2 か月気づかなかった（#100）
- **手元の Node.js は 20.17**。本番と CI は 22。vitest 4 など新しい道具は手元で動かないことがある
