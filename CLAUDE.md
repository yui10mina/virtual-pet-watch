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
- **実験中（フリーズ後）**: 不具合・文言・運用の変更だけ。ルールとデータ構造の互換性を壊さない（`docs/release.md` §5）

## 2. コマンド

```bash
# Android: ビルド・単体テスト・lint（JAVA_HOME は Android Studio の JBR）
export JAVA_HOME="C:\Program Files\Android\Android Studio\jbr"; ./gradlew -q :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

```bash
# Cloud Functions: 単体テスト・lint・型チェック
cd functions && npx vitest run && npm run -s lint && npm run -s build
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
| `app/src/main/java/jp/ac/example/virtualpetwatch/domain` | Android 依存なしの判定。種別 `CareType`、生活リズム `RoutineSchedule`、ペット状態 `PetStateCalculator`、時間帯 `TimeOfDay` | 96731a5 |
| `app/src/main/java/jp/ac/example/virtualpetwatch/data` | Firestore の読み書き。`FirestoreFields`（フィールド名の正本）、careEvents・routines・dailySummaries・notifications・usage・devices の各 Repository | a792d66 |
| `app/src/main/java/jp/ac/example/virtualpetwatch/notify` | 本人端末の「おねがい」通知（AlarmManager）、通知アクション、再起動後の再登録、端末内の写し `PromptStore`、家族向け FCM 受信 | 2e3407d |
| `app/src/main/java/jp/ac/example/virtualpetwatch/ui/elder` | 本人のペット画面 `PetActivity`（部屋のシーン、お世話ボタン、ポチの日記）、招待コード発行 | a792d66 |
| `app/src/main/java/jp/ac/example/virtualpetwatch/ui/family` | 家族ホーム（きょうの様子・タイムライン）、生活リズム設定、お知らせ履歴、招待コードで参加 | a792d66 |
| `app/src/main/java/jp/ac/example/virtualpetwatch/ui/common` | 起動時の振り分け `MainActivity`、ログイン、役割選択、説明・同意 `ConsentActivity`／`ConsentStore`（版を上げると再表示）、種別の絵と色 `CareTypeUi` | a0e1181 |
| `app/src/main/java/jp/ac/example/virtualpetwatch/VirtualPetApp.java` | アプリ本体（通知チャネル、Firestore 永続化の設定） | a702e26 |
| `app/src/main/res` | レイアウト・文言（`values/strings.xml` に同意文も）・色・寸法・自前のベクター絵（ペット 6 ポーズ、部屋の小物、線アイコン） | a792d66 |
| `app/src/debug` | デバッグ版だけの受信機（おねがい通知の即時表示、時刻固定で部屋を見る、クラッシュ確認）。リリースには入らない | b508a20 |
| `app/src/test` | JUnit（domain の判定ロジック） | 96731a5 |
| `app/build.gradle.kts` | `versionCode`／`versionName`（配布のたびに上げる）、依存、署名設定の読み込み | e7dc9b4 |
| `firestore.rules` | 権限表（`docs/architecture-v2.md` §6）の実装。本人は自分の記録だけ、家族は要約だけ。フィールドの検証はここが最後の防衛線 | a792d66 |
| `tests/rules` | ルールのエミュレータテスト（`@firebase/rules-unit-testing`）。ルールを変えたら必ず同じ PR で足す | a792d66 |
| `functions/src/domain` | 純粋な判定（枠の評価、要約の組み立て、通知の計画・重複防止キー）。vitest | 0c732d5 |
| `functions/src` | `index.ts`（`onCareEventWritten`、`checkRoutines` 15 分ごと）、`readers.ts`（Firestore 読み取り）、`routineChecker.ts`、`summaryWriter.ts` | 0c732d5 |
| `functions/scripts` | 運用スクリプト（Admin SDK）: 評価用 CSV の書き出し、参加者の削除、エミュレータのスモーク | 7b89391 |
| `.github/workflows` | CI（Android ビルド・lint・単体、Functions、ルールテスト、リリース用の確認）と `@claude` レビュー | a0e1181 |
| `scripts` | リポジトリ補助。`claude-md-status.mjs`（この索引の鮮度確認） | 9740ffb |
| `docs/requirements.md` | 要件定義（目的、利用者、FR、非機能、受け入れ条件 §6）。**正本** | 152946b |
| `docs/architecture-v2.md` | 現行の設計（画面、データモデル v2、ルール権限表、Functions、通知、オフライン、評価ログ、テスト戦略）。**正本** | 6463d61 |
| `docs/security.md` | 認証・ルール・個人情報・保存期間 90 日と削除・ルール検証結果 | 96731a5 |
| `docs/decisions.md` | 設計上の決定と理由（D1〜） | 63a2ed3 |
| `docs/design-principles.md` | 守る条件 P1〜P11 と判定の問い Q1〜Q8、班のフィードバックの判定記録（PR #76 で追加） | - |
| `docs/schedule-2026-09.md` | 9 月以降の週次計画、遅延時のルール、マイルストーン、タスク一覧。**日程の正本** | c64a556 |
| `docs/evaluation.md` | 3 週間の実験、ログ指標、インタビュー項目 | 152946b |
| `docs/release.md` | Crashlytics、App Distribution、リリース署名、配布記録、フィーチャーフリーズと RC | 92fcad5 |
| `docs/acceptance-checklist.md` | 受け入れ条件の確認手順と結果（本人 E、家族 F、開発 D） | 74a7c64 |
| `docs/test-battery-notification.md` | 放置試験、通知到達、オフライン復帰の手順 | 207e05b |
| `docs/dogfooding.md` | 実験前の班内試用、観点、不具合の重大度、デバッグ版の使い方 | b508a20 |
| `docs/experiment-kit` | 参加者向け: 本人・家族の説明書、同意書ひな形、セットアップ手順、サポート、運用。日程は schedule に合わせる | 96731a5 |
| `docs/ui-proposal` | 採用した UI（案A「あたたかい部屋」＋家族画面）の根拠と引き継ぎ資料、画面の元データ | 96731a5 |
| `docs/README.md` | docs の一覧と読む順 | 9fc612f |
| `docs/architecture.md` | **旧版**（v1）。現行は `architecture-v2.md`。読む側に誤解させないよう冒頭の注記を保つ | 8be2ae3 |
| `docs/development-plan.md` | **旧版**（15 週の元計画）。現行は `schedule-2026-09.md` | 152946b |
| `docs/firebase-auth.md` | 初期の Auth 実装メモ。ログインとデモモードの確認方法は残っているが、画面の構成は古い | ac036eb |
| `docs/firebase-firestore.md` | 初期の Firestore 実装メモ。データモデルは `architecture-v2.md` §5 が現行 | ac036eb |
| `CHANGELOG.md` | 版ごとの変更（0.9.0 実験用 RC〜） | 96731a5 |
| `README.md` | 企画の背景、基本方針、docs への入口 | ac036eb |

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

## 6. 進行中（2026-10-21 時点）

- 班のフィードバック対応を 4 本の PR に分けて提出中: #76 design-principles と skills、#77 サーバー（時刻の枠 `slots`、おくすり、本人の 10 分以内の削除）、#78 アプリ（おくすり、おはよう／おやすみを交互に出す 1 ボタン、枠ごとの記録、日記の行の「とりけす」）、#79 文書。#77 のマージ後に `firebase deploy --only firestore:rules,functions` が要る
- 実験開始は 11/9（最遅日）、終了 11/29、フィーチャーフリーズ 11/1
- 未確認: おくすりの記録と初回の「とりけす」（本番ルールの配備後）、家族側の「時刻を追加」（familytest でのログインが要る）
