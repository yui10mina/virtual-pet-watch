# 仮想ペット見守り UI改善案 引き継ぎ資料（案A＋朝夕夜＋日記案＋家族画面）

> 2026-12-16 追記: ペットの名前「ポチ」と犬の絵は旧版。現行は 6 種から選ぶ（絵は [characters/](characters/)、決定は `decisions.md` D7・D6-3）。日記は新しい順（D8）。部屋・配色・文言の方針は変わらない。

作成: 2026-09-30。元のデザインキャンバス: https://claude.ai/artifact/5FxDstaGC7P3woMZTRjD3J （非公開。共有はページの Share から）
対象プロジェクト: `StudioProjects/virtual-pet-watch`（Android / Java / Material Components / Firebase）

この資料は別のチャットや担当者に渡して、そのまま実装や再デザインの入力にできるよう、
**方針 → 共通トークン → 各画面の構造と文言 → 挙動 → Android 実装メモ → 付録（アートボードの全ソース）** の順にまとめてある。
付録のソースはデザインツール用の HTML（`.dc.html`）で、`{{hole}}`・`<sc-for>`・`<sc-if>`・`<dc-import>` はそのツールのテンプレート記法。読み方は §7 に書いた。

---

## 1. 方針（変えないもの・変えるもの）

### 変えない土台（現行アプリの前提）
- ライトテーマ固定。地色 `#F5F8FA`、文字 `#18375B`、補足 `#444444`。
- 本人画面は「ペット＋4つの行動ボタン＋今日の記録」。ボタンは 88dp 以上、間隔 24dp 以上、ラベル 22sp 以上（`requirements.md` §4）。
- 行動の種別は `CareType`（wake / meal / walk / sleep）のまま。Firestore の型・id は変えない。
- 健康状態や安否を推測・表示しない。色だけで状態を伝えない（文字・アイコンを併記）。
- ペットの状態（ふつう・空腹・眠り）は当日の記録と時刻から決定的に決める（`PetStateCalculator`）。

### 今回の変更の狙い
- 「監視されている」感覚を消す。本人画面から **同期状態・件数・家族に届く旨の注記・「家族」ボタン** をすべて外す。
- 文言をペット目線にする。起床 → 「おはよう」、記録一覧 → 「ポチの日記」。本人の行動ログではなく、ペットが受け取ったことを書く。
- 平坦な画面に「部屋のシーン」「吹き出し」「記録に反応する小物」を足して寂しさを解消する。

---

## 2. 共通トークン

### 色
| 用途 | 値 | 備考 |
| --- | --- | --- |
| 画面の地色 | `#F5F8FA` | 現行 `ground` |
| 文字（見出し・ラベル） | `#18375B` | 現行 `ink`。ボタンの塗りにも使う |
| 補足文字 | `#444444` | 現行 `muted` |
| 白 | `#FFFFFF` | カード・吹き出し・記録済みボタンの地 |
| カード枠線 | `#DCE4EC` | 新規 |
| 薄い枠線（ピル） | `#B7C4D1` | 新規 |
| 未記録・予定の灰色文字 | `#6B7A88` | 新規（白地で 4.5:1 以上） |
| 破線枠（未記録） | `#8A98A6` | 新規 |
| 部屋の壁 朝/昼/夕/夜 | `#FFF4D6` / `#E0EFEF` / `#FBE3D0` / `#D9DEEA` | 現行 `panel_morning/day/evening/night` と同じ |
| 部屋の床 朝/昼/夕/夜 | `#EED9A3` / `#C3DBDB` / `#E9C3A6` / `#B7C0D4` | 新規（壁を一段暗く） |
| 窓の空 朝/昼/夕/夜 | `#CFE6FA` / `#B9DDF5` / `#F5B98E` / `#2F3A5F` | 新規 |
| 太陽・月 朝/昼/夕/夜 | `#F0B429` / `#F7C948` / `#E8794A` / `#F5F0D8` | 新規 |
| ラグ 朝/昼/夕/夜 | `#FFF9E8` / `#F1F8F8` / `#FDF1E8` / `#EAEDF4` | 新規 |
| 行動の色（アイコン丸・スタンプ） 起床/ごはん/おさんぽ/おやすみ | `#FFF4D6` / `#FBE3D0` / `#DFF1E7` / `#D9DEEA` | 壁色を流用 |
| 家族画面 同期済みチップ | 地 `#DFF1E7`、アイコン `#1E5E42` | 現行 `chip_ok_bg` |
| 家族画面 確認待ちチップ | 地 `#FBF0D4`、アイコン・文字 `#7A5A12` | 現行 `chip_warn_bg` |
| 家族画面 未読バッジ | `#B23A2E` に白文字 | 新規 |
| 器 | `#4A78C2`（本体）/ `#2F5FA3`（縁） | 新規 |
| ボール | `#D9534F` に白帯 | 新規 |
| 毛布 | `#B9C6E4` | 新規 |
| ペット | 体 `#E8B77E`、耳・しっぽ `#8C5A3C`、口元 `#F7E1C2`、鼻 `#3A2A22`、頬 `#F4A6A0`、首輪 `#D9534F`、タグ `#F0B429` | 現行 `drawable/pet_*.xml` と同じ |

### 書体
- 本文: Noto Sans JP（Android は端末標準の Noto Sans CJK でよい）。
- 表示用（アプリ名・吹き出し・ペットの名前）: M PLUS Rounded 1c（丸ゴシック）。Android では Downloadable Fonts か同梱。無ければ Noto Sans JP の太字で代替可。

### 寸法（dp / sp、キャンバスでは px）
| 項目 | 値 |
| --- | --- |
| 画面の左右余白 | 20 |
| 画面の上下余白 | 上 10、下 14 |
| 要素間の縦間隔 | 10 |
| ヘッダー高さ | 44 |
| 部屋のシーン | 高さ 270、角丸 24 |
| 行動ボタン | 最小高さ 88、角丸 20、枠線 2、2 列、列間 24、行間 24 |
| ボタン内 | アイコン 28、アイコンとラベルの間 10、左右パディング 12、ラベル 24sp 太字 1 行固定 |
| 記録済みの時刻 | 15sp、ボタン右上（上 7、右 12）、等幅数字 |
| 記録一覧の行 | 最小高さ 42、角丸 14、枠線 1、内側 6×12、時刻 16sp 幅 46、アイコン丸 28、本文 16sp |
| ヘッダーのピル | 高さ 40、左右 14、角丸 999、枠線 1.5、文字 15sp |

---

## 3. 本人画面 案A「あたたかい部屋」（採用案）

### 3.1 画面構成（上から）
1. **ヘッダー**（44）: 左にアプリ名「仮想ペット見守り」（丸ゴシック 20sp 太字）と日付「9月29日（火）」（14sp 補足色）。右にピル「説明」。
   - 日記案（採用）では「家族」ピルを置かない。招待コードは「説明」画面内へ移す。「ログアウト」もトップから外す。
2. **部屋のシーン**（270）: 壁色の角丸カード。中に
   - 床: 下 78 の帯（床色）。
   - 窓: 100×90、右 14・上 90、白い枠 6、角丸 14、中は空色。太陽/月 28 の丸、雲（朝・昼のみ）、星 3 つ（夜のみ）、白い十字の桟 5。
   - ラグ: 200×40 の楕円、左 86・下 12。
   - 器: 64×56、左 16・下 30。ごはん記録後は白いご飯の山が出る。
   - ボール: 44、右 22・下 36。おさんぽ記録後だけ表示。
   - ペット: ペット部品（§5）を 0.7 倍（168×210）、左 96・下 18。
   - 吹き出し: 左 14・下 196、最大幅 322、白、角丸 18、内側 11×15、丸ゴシック 18sp 太字、行間 1.35、改行を保持（2 行まで）。しっぽは 14 の白い正方形を 45° 回転、左 60・下 189。
3. **行動ボタン** 2×2: おはよう（太陽）/ ごはん（器）/ おさんぽ（肉球）/ おやすみ（月）。
   - 未記録: 塗り `#18375B`、白文字・白アイコン。
   - 記録済み: 白地、枠線 `#18375B` 2、文字・アイコン `#18375B`、右上に時刻だけ（例 `7:32`）。ラベルは 1 行のまま、2 行目は作らない。
   - 記録済みでも押せる（現行と同じ。もう一度押すと再記録）。
4. **ポチの日記**: 見出し「ポチの日記」（16sp 太字）と右に「ポチが書きました」（12sp 補足色）。行は白カード、左から時刻・行動色の丸アイコン・本文。
   - 空のとき: 破線枠のカードに「きょうはまだ何も書いていないよ。ボタンを押すとポチが書くよ。」
   - **同期状態のピル・件数・「家族に届く」の注記は出さない。**

### 3.2 時間帯と状態（scenario）
| 時間帯 | 壁/床/空 | 太陽・月の位置（窓内 左,上） | 雲 | 星 |
| --- | --- | --- | --- | --- |
| 朝 5:00–9:59 | `#FFF4D6` / `#EED9A3` / `#CFE6FA` | 12, 42（低い） | あり | なし |
| 昼 10:00–16:59 | `#E0EFEF` / `#C3DBDB` / `#B9DDF5` | 56, 8（高い） | あり | なし |
| 夕 17:00–20:59 | `#FBE3D0` / `#E9C3A6` / `#F5B98E` | 18, 52（低い、橙） | なし | なし |
| 夜 21:00–4:59 | `#D9DEEA` / `#B7C0D4` / `#2F3A5F` | 58, 12（月） | なし | あり |

時間帯の境界は現行 `TimeOfDay` と同じ。

### 3.3 ペットの状態と吹き出し（優先順）
| 条件 | ポーズ | 小物 | 吹き出し |
| --- | --- | --- | --- |
| 記録直後 3 秒（おやすみ以外） | うれしい | なし | 行動ごとの言葉（§4） |
| 記録直後 3 秒（おやすみ） | ねむり | 毛布 | 「おやすみなさい…／また あしたね」 |
| おやすみ記録済み | ねむり | 毛布 | 「すやすや…おやすみなさい」 |
| 朝で起床が未記録（起床予定前も含む） | おはよう（新） | なし | 「おはよう！起きたかな？」 |
| 朝以外でごはんが未記録（ごはん予定を過ぎたとき） | おなかがすいた | なし | 「おなかがすいたよ…／いっしょにごはんが食べたいな」（2 行） |
| それ以外 | ふつう | なし | 「元気に待ってるよ」 |

「／」は改行。判定は現行 `PetStateCalculator` の結果に「記録直後」と「朝の起床待ち」を足したもの。健康の推測はしない。

### 3.4 サンプルデータ（モックの数値）
起床 7:32、ごはん 12:10、おさんぽ 15:20、おやすみ 21:05。
朝の板 = 記録なし、昼 = 起床・ごはん、夕 = 起床のみ（ごはん未記録で空腹）、夜 = 4 つとも記録済み。

---

## 4. 文言一覧（strings.xml 対応）

| 用途 | 文言 | 現行キー / 備考 |
| --- | --- | --- |
| ボタン 起床 | おはよう | `care_wake`（id は wake のまま） |
| ボタン ごはん | ごはん | `care_meal` |
| ボタン おさんぽ | おさんぽ | `care_walk` |
| ボタン おやすみ | おやすみ | `care_sleep` |
| 記録一覧の見出し | ポチの日記 | `timeline_header` を置換 |
| 記録一覧の添え書き | ポチが書きました | 新規 |
| 日記 起床 | おはようって言ってもらった | 新規 |
| 日記 ごはん | いっしょにごはんを食べた | 新規（本人が食べるとペットも食べる、という仕組み） |
| 日記 おさんぽ | いっしょにおさんぽした | 新規 |
| 日記 おやすみ | おやすみって言ってもらった | 新規 |
| 日記が空 | きょうはまだ何も書いていないよ。ボタンを押すとポチが書くよ。 | 新規 |
| ふつう | 元気に待ってるよ | `pet_waiting` |
| 空腹 | おなかがすいたよ…\nいっしょにごはんが食べたいな | `pet_hungry` を置換 |
| ねむり | すやすや…おやすみなさい | `pet_sleeping` |
| 朝の起床待ち | おはよう！起きたかな？ | `prompt_title_wake` と同じ言い回し（絵文字なし） |
| 記録直後 起床 | おはよう！\nきょうも いっしょだね | `pet_thanks` を 4 つに分ける |
| 記録直後 ごはん | ごはんはおいしい！ありがとう | 同上 |
| 記録直後 おさんぽ | おさんぽ たのしかった！\nありがとう | 同上 |
| 記録直後 おやすみ | おやすみなさい…\nまた あしたね | 同上 |
| ヘッダー | 説明 | `action_about` |
| 削除する表示 | 今日のお世話: N件（同期済み／送信待ち）、同期済み、送信待ち、保存できませんでした、ログイン中: メール | 本人画面では出さない。失敗時はペットの言葉「あとでもう一回おしえてね」に置き換え、再送はアプリが黙って行う |

ペットの名前「ポチ」は仮。初回に名前を付ける機能を想定（未実装）。

---

## 5. ペット部品（Pet）

1 つの部品で全画面共通。プロパティ 4 つ。
- `pose`: normal / happy / hungry / sleeping / wake（新）/ walk（新）
- `accessory`: none / bowl / bowl-full / ball / nightcap / scarf / blanket
- `collar`: 首輪の色（既定 `#D9534F`。候補 `#3E8E6E` `#4A78C2` `#F0B429`）
- `faceOnly`: 顔だけ（現行と同じ 120dp の顔）。家族画面の小さなアイコンにも使う

描画は 200×262 の座標系（顔は現行 `pet_*.xml` の 200×200 と同じパス。体・前足・しっぽ・首輪を下に足した）。
ポーズごとに変わるのは「耳の角度と高さ」「目」「眉」「口」「舌」「よだれ」「きらきら」「Z」「しっぽの角度」だけで、他は共通。
Android では `drawable/pet_normal/happy/hungry/sleeping.xml` に `pet_wake.xml`、`pet_walk.xml` を足し、体を含む 200×262 の VectorDrawable にする（パスは付録の SVG からほぼそのまま `pathData` に移せる）。小物は別 drawable を重ねる（`LayerDrawable` か `ImageView` の重ね）。

| pose | 見た目 | いつ出すか |
| --- | --- | --- |
| normal | 丸い目、微笑み、耳 ±20° | 記録待ち |
| happy | 弧の目、開いた口と舌、きらきら、耳 ±35°、しっぽ上げ | 記録直後 3 秒 |
| hungry | 大きめの目、下がり眉、への字口、よだれ、耳 ±5° | ごはん予定を過ぎて未記録 |
| sleeping | 閉じた目、小さな口、Z、耳 ∓5° | おやすみ後・起床前 |
| wake（新） | 半開きの目、あくびの口、朝日のきらきら | 朝、起床の記録まで |
| walk（新） | 開いた口と舌、耳 ±48°（なびく）、しっぽ大きく上げ | おさんぽ記録直後、おねがい通知の絵 |

---

## 6. 家族の見守り画面（改善案）

家族側は同期状態を見せる（未同期と未確認を区別する現行方針のまま）。健康・安否の推測は書かない。

1. **ヘッダー**（44）: 「見守り」（丸ゴシック 22sp）と日付。右にピル「お知らせ」（ベルのアイコン、未読数の赤バッジ `1`）と「生活リズム」。
2. **きょうの様子カード**（白、角丸 20、枠線）: 左にペットの顔（`faceOnly`、60 の丸、地 `#E0EFEF`）。「きょうの様子（本人が押した記録）」（13sp）と「記録 2件 ・ 最後の記録 12:10」（18sp 太字）。下にチップ 2 つ:
   - 同期済み: 地 `#DFF1E7`、チェックアイコン `#1E5E42`、「同期済み ・ 端末と 12:12 に連絡」
   - 確認待ち: 地 `#FBF0D4`、時計アイコン `#7A5A12`、「確認待ち 1件（予定時刻を過ぎています）」
3. **きょうの記録カード**: 見出し「きょうの記録」、右に「本人の端末の時刻」。縦線でつないだタイムライン。各行は 時刻（17sp 等幅）／行動色の丸アイコン（34、枠線 2）／本文（18sp 太字）＋注記（13sp）。
   - 7:32 起きたよ
   - 12:10 ごはんを食べたよ ／ 注記「あとから届きました（端末の操作は 12:10、同期は 12:24）」
   - 15:00 おさんぽ（予定）／ 丸は破線 `#7A5A12`・地 `#FBF0D4` ／ 注記「まだ記録がありません。確認待ち（30分待ってお知らせ済み）」（`#7A5A12`）
   - 21:00 おやすみ（予定）／ 丸は破線 `#8A98A6`・白 ／ 文字 `#6B7A88` ／ 注記「予定時刻はまだ先です」
4. **免責**（13sp 補足色、情報アイコン付き、タップで説明画面）: 「この画面は本人が記録した事実を表示します。健康状態や安否の判定、緊急通報の代わりにはなりません。（タップで説明を読む）」

現行の `family_phrase_*` の絵文字（☀🍚🐕🌙）は線アイコンに置き換える。

---

## 7. Android 実装メモ

| 変更 | ファイル |
| --- | --- |
| 部屋のシーン（壁・床・窓・ラグ・器・ボール・ペット・吹き出し）を `FrameLayout` で重ねる。壁色は `TimeOfDay` で切替 | `layout/activity_pet.xml`、`PetActivity.renderPet` |
| 吹き出しは白の `shape` drawable ＋ 回転した小さな `View` のしっぽ。`TextView` は複数行（`\n` を保持） | `drawable/bg_bubble.xml`、`activity_pet.xml` |
| ボタンにアイコン（`MaterialButton` の `app:icon`、28dp）。記録済みは `strokeColor`＋白地に切替、右上の時刻は `FrameLayout` で重ねた `TextView` | `styles.xml` の `CareButton`、`PetActivity.renderButtons` |
| 同期状態・件数・「家族に届く」を本人画面から除去。`statusText` の更新をやめ、失敗時はペットの言葉に | `PetActivity.renderTimeline`、`recordCare` |
| 記録一覧を `TextView` の連結から行レイアウトへ（時刻・アイコン・日記文） | 新規 `item_diary_row.xml`、`PetActivity.renderTimeline` |
| 文言（§4） | `values/strings.xml` |
| ペットの drawable を体付き 200×262 にし、wake / walk を追加。小物は別 drawable | `drawable/pet_*.xml`、新規 `drawable/prop_*.xml` |
| ヘッダーから「家族を招待」「ログアウト」を外し、説明画面（`ConsentActivity` 読み取りモード）へ移す | `activity_pet.xml`、`ConsentActivity` |
| 家族画面のカード化・チップ・タイムライン | `activity_family_home.xml`、`item_timeline_row.xml`、`FamilyHomeActivity.render` |
| 方針の追記（本人画面に同期状態を出さない理由。同意画面で家族が見ることは説明済み） | `docs/security.md` |

### 付録のソースの読み方
- `{{name}}` はスクリプト `renderVals()` が返す値の差し込み。`style="... {{x}} ..."` は状態で変わる色や座標。
- `<sc-for list="{{items}}" as="b">` は繰り返し、`<sc-if value="{{cond}}">` は条件表示。
- `<dc-import name="Pet" pose="happy">` は同じフォルダの `Pet.dc.html` を部品として読み込む（属性がプロパティになる）。
- `<script type="text/x-dc" data-props='…'>` の `class Component` に状態と計算がある。`data-props` はデザインツールの調整つまみ（scenario / wording / showSync など）。
- `support.js` はデザインツールのランタイムで、この資料には含めない。ブラウザで単体では動かないが、構造・寸法・色・文言はすべて読み取れる。

---

## 8. 付録: アートボードのソース

### Pet.dc.html

```html
<!doctype html>
<html lang="ja">
<head>
<meta charset="utf-8">
<title>ペット部品</title>
<script src="./support.js"></script>
</head>
<body>
<x-dc>
<helmet>
<style>
body{margin:0;background:transparent}
</style>
</helmet>
<div style="width: 240px; height: 300px; box-sizing: border-box; display: flex; align-items: flex-end; justify-content: center">
  <svg viewBox="{{viewBox}}" width="240" height="300" style="display: block; overflow: visible" aria-hidden="true">
    <g opacity="{{bodyOpacity}}">
      <path d="M146,206 Q182,196 176,160" fill="none" stroke="#8C5A3C" stroke-width="12" stroke-linecap="round" transform="{{tailT}}"/>
      <ellipse cx="100" cy="200" rx="50" ry="46" fill="#E8B77E"/>
      <ellipse cx="100" cy="212" rx="30" ry="26" fill="#F7E1C2"/>
      <ellipse cx="70" cy="241" rx="17" ry="10" fill="#E8B77E"/>
      <ellipse cx="130" cy="241" rx="17" ry="10" fill="#E8B77E"/>
      <path d="{{blanketD}}" fill="#B9C6E4"/>
    </g>
    <ellipse cx="58" cy="{{earY}}" rx="20" ry="30" fill="#8C5A3C" transform="{{earLT}}"/>
    <ellipse cx="142" cy="{{earY}}" rx="20" ry="30" fill="#8C5A3C" transform="{{earRT}}"/>
    <ellipse cx="100" cy="105" rx="58" ry="52" fill="#E8B77E"/>
    <ellipse cx="100" cy="123" rx="30" ry="22" fill="#F7E1C2"/>
    <ellipse cx="100" cy="117" rx="8" ry="6" fill="#3A2A22"/>
    <circle cx="66" cy="119" r="8" fill="#F4A6A0"/>
    <circle cx="134" cy="119" r="8" fill="#F4A6A0"/>
    <path d="{{eyeD}}" fill="{{eyeFill}}" stroke="{{eyeStroke}}" stroke-width="4" stroke-linecap="round"/>
    <path d="{{hiD}}" fill="#FFFFFF"/>
    <path d="{{browD}}" fill="none" stroke="#3A2A22" stroke-width="3" stroke-linecap="round"/>
    <path d="{{mouthD}}" fill="{{mouthFill}}" stroke="{{mouthStroke}}" stroke-width="3" stroke-linecap="round"/>
    <path d="{{tongueD}}" fill="#F4A6A0"/>
    <path d="{{droolD}}" fill="#7FB3E6"/>
    <g opacity="{{bodyOpacity}}">
      <path d="M58,150 Q100,178 142,150" fill="none" stroke="{{collar}}" stroke-width="9" stroke-linecap="round"/>
      <circle cx="100" cy="167" r="7" fill="#F0B429"/>
    </g>
    <path d="{{sparkD}}" fill="#F0B429"/>
    <path d="{{zD}}" fill="none" stroke="#6B7A99" stroke-width="2.5" stroke-linecap="round"/>
    <path d="{{acc1D}}" fill="{{acc1F}}"/>
    <path d="{{acc2D}}" fill="{{acc2F}}"/>
    <path d="{{acc3D}}" fill="{{acc3F}}"/>
  </svg>
</div>
</x-dc>
<script type="text/x-dc" data-dc-script data-props='{"pose":{"editor":"enum","options":["normal","happy","hungry","sleeping","wake","walk"],"default":"normal","section":"ペット"},"accessory":{"editor":"enum","options":["none","bowl","bowl-full","ball","nightcap","scarf","blanket"],"default":"none","section":"ペット"},"collar":{"editor":"color","default":"#D9534F","options":["#D9534F","#3E8E6E","#4A78C2","#F0B429"],"section":"ペット"},"faceOnly":{"editor":"boolean","default":false,"section":"ペット"},"$preview":{"width":240,"height":300}}'>
class Component extends DCLogic {
  renderVals() {
    const pose = this.props.pose || 'normal';
    const acc = this.props.accessory || 'none';
    const collar = this.props.collar || '#D9534F';
    const faceOnly = !!this.props.faceOnly;

    const EYES = 'M74,97A6,6 0 1,0 86,97A6,6 0 1,0 74,97Z M114,97A6,6 0 1,0 126,97A6,6 0 1,0 114,97Z';
    const HI = 'M80,95A2,2 0 1,0 84,95A2,2 0 1,0 80,95Z M120,95A2,2 0 1,0 124,95A2,2 0 1,0 120,95Z';
    const SMILE = 'M88,129Q100,137 112,129';
    const OPEN = 'M84,127Q100,145 116,127Z';
    const TONGUE = 'M92,135Q100,141 108,135Z';

    const base = {
      earY: 71, earA: 20, tailA: 0,
      eyeD: EYES, eyeFill: '#2B2B2B', eyeStroke: 'none', hiD: HI, browD: '',
      mouthD: SMILE, mouthFill: 'none', mouthStroke: '#3A2A22',
      tongueD: '', sparkD: '', zD: '', droolD: ''
    };
    const POSES = {
      normal: {},
      happy: {
        earY: 65, earA: 35, tailA: -25,
        eyeD: 'M72,97Q80,87 88,97 M112,97Q120,87 128,97', eyeFill: 'none', eyeStroke: '#2B2B2B', hiD: '',
        mouthD: OPEN, mouthFill: '#D9534F', mouthStroke: 'none', tongueD: TONGUE,
        sparkD: 'M38,32L42,39L38,46L34,39Z M162,28L166,35L162,42L158,35Z M174,58L178,65L174,72L170,65Z'
      },
      hungry: {
        earY: 81, earA: 5, tailA: 15,
        eyeD: 'M73,99A7,7 0 1,0 87,99A7,7 0 1,0 73,99Z M113,99A7,7 0 1,0 127,99A7,7 0 1,0 113,99Z',
        hiD: 'M80,97A2,2 0 1,0 84,97A2,2 0 1,0 80,97Z M120,97A2,2 0 1,0 124,97A2,2 0 1,0 120,97Z',
        browD: 'M70,85L88,89 M130,85L112,89',
        mouthD: 'M90,135Q100,127 110,135',
        droolD: 'M99,139A5,7 0 1,0 109,139A5,7 0 1,0 99,139Z'
      },
      sleeping: {
        earY: 85, earA: -5, tailA: 20,
        eyeD: 'M72,99Q80,105 88,99 M112,99Q120,105 128,99', eyeFill: 'none', eyeStroke: '#2B2B2B', hiD: '',
        mouthD: 'M92,131Q100,135 108,131',
        zD: 'M144,47L152,47L144,55L152,55 M158,29L169,29L158,40L169,40'
      },
      wake: {
        earY: 74, earA: 10, tailA: 5,
        eyeD: 'M72,98Q80,102 88,98 M112,98Q120,102 128,98', eyeFill: 'none', eyeStroke: '#2B2B2B', hiD: '',
        mouthD: 'M92,130A8,9 0 1,0 108,130A8,9 0 1,0 92,130Z', mouthFill: '#3A2A22', mouthStroke: 'none',
        sparkD: 'M22,44L30,50L22,56Z M36,26L44,31L36,36Z M14,70L22,74L14,78Z'
      },
      walk: {
        earY: 63, earA: 48, tailA: -38,
        mouthD: OPEN, mouthFill: '#D9534F', mouthStroke: 'none', tongueD: TONGUE
      }
    };
    const p = Object.assign({}, base, POSES[pose] || {});

    const BOWL = {
      acc1D: 'M6,238 Q6,262 30,262 L60,262 Q84,262 84,238 Z', acc1F: '#4A78C2',
      acc2D: 'M2,232 L88,232 L88,240 L2,240 Z', acc2F: '#2F5FA3'
    };
    const ACCS = {
      none: {},
      bowl: BOWL,
      'bowl-full': Object.assign({}, BOWL, { acc3D: 'M12,232 Q45,208 78,232 Z', acc3F: '#FFFFFF' }),
      ball: {
        acc1D: 'M148,238A20,20 0 1,0 188,238A20,20 0 1,0 148,238Z', acc1F: '#D9534F',
        acc2D: 'M149,232 Q168,250 187,232 L188,242 Q168,262 148,242 Z', acc2F: '#FFFFFF'
      },
      nightcap: {
        acc1D: 'M60,64 L104,4 L144,58 Z', acc1F: '#6B7A99',
        acc2D: 'M54,62 Q100,42 150,58 L152,72 Q100,58 52,78 Z', acc2F: '#FFFFFF',
        acc3D: 'M95,6A9,9 0 1,0 113,6A9,9 0 1,0 95,6Z', acc3F: '#FFFFFF'
      },
      scarf: {
        acc1D: 'M54,150 Q100,184 146,150 L150,168 Q100,204 50,168 Z', acc1F: '#D9534F',
        acc2D: 'M118,176 L136,222 L108,214 Z', acc2F: '#D9534F',
        acc3D: 'M114,190 L130,196 L128,206 L112,200 Z', acc3F: '#FFFFFF'
      },
      blanket: { blanketD: 'M38,196 Q100,178 162,196 L168,252 Q100,266 32,252 Z' }
    };
    const a = Object.assign({ acc1D: '', acc1F: 'none', acc2D: '', acc2F: 'none', acc3D: '', acc3F: 'none', blanketD: '' }, ACCS[acc] || {});

    return Object.assign({}, p, a, {
      collar: collar,
      viewBox: faceOnly ? '0 0 200 200' : '0 0 200 262',
      bodyOpacity: faceOnly ? 0 : 1,
      earLT: 'rotate(' + p.earA + ' 58 ' + p.earY + ')',
      earRT: 'rotate(' + (-p.earA) + ' 142 ' + p.earY + ')',
      tailT: 'rotate(' + p.tailA + ' 146 206)'
    });
  }
}
</script>
</body>
</html>

```

### A_WarmRoom.dc.html

```html
<!doctype html>
<html lang="ja">
<head>
<meta charset="utf-8">
<title>案A あたたかい部屋</title>
<script src="./support.js"></script>
</head>
<body>
<x-dc>
<helmet>
<link href="https://fonts.googleapis.com/css2?family=M+PLUS+Rounded+1c:wght@500;700&family=Noto+Sans+JP:wght@400;500;700&display=swap" rel="stylesheet">
<style>
body{margin:0;background:#F5F8FA;font-family:'Noto Sans JP',system-ui,sans-serif;color:#18375B}
a{color:#18375B}a:hover{color:#0F2440}
button{font-family:inherit;cursor:pointer}
</style>
</helmet>
<div style="width: 390px; height: 844px; box-sizing: border-box; background: #F5F8FA; padding: 10px 20px 14px; display: flex; flex-direction: column; gap: 10px; color: #18375B; font-family: 'Noto Sans JP', system-ui, sans-serif">

  <div style="display: flex; align-items: center; gap: 8px; min-height: 44px">
    <div style="flex-grow: 1; display: flex; flex-direction: column; gap: 2px">
      <span style="font-family: 'M PLUS Rounded 1c', 'Noto Sans JP', sans-serif; font-size: 20px; font-weight: 700; line-height: 1.1">仮想ペット見守り</span>
      <span style="font-size: 14px; color: #444444">9月29日（火）</span>
    </div>
    <button style="min-height: 40px; padding: 0 14px; border-radius: 999px; border: 1.5px solid #B7C4D1; background: #FFFFFF; color: #18375B; font-size: 15px; font-weight: 500">説明</button>
    <sc-if value="{{showFamilyButton}}" hint-placeholder-val="{{true}}">
      <button style="min-height: 40px; padding: 0 14px; border-radius: 999px; border: 1.5px solid #B7C4D1; background: #FFFFFF; color: #18375B; font-size: 15px; font-weight: 500">家族</button>
    </sc-if>
  </div>

  <div style="position: relative; height: 270px; border-radius: 24px; background: {{wall}}; overflow: hidden">
    <div style="position: absolute; left: 0; right: 0; bottom: 0; height: 78px; background: {{floor}}"></div>
    <div style="position: absolute; top: 90px; right: 14px; width: 100px; height: 90px; box-sizing: border-box; border-radius: 14px; border: 6px solid #FFFFFF; background: {{sky}}; overflow: hidden">
      <div style="position: absolute; left: {{sunX}}px; top: {{sunY}}px; width: 28px; height: 28px; border-radius: 50%; background: {{sunColor}}"></div>
      <div style="position: absolute; left: 10px; top: 50px; width: 44px; height: 14px; border-radius: 10px; background: #FFFFFF; opacity: {{cloudOpacity}}"></div>
      <div style="position: absolute; left: 16px; top: 16px; width: 4px; height: 4px; border-radius: 50%; background: #FFFFFF; opacity: {{starOpacity}}"></div>
      <div style="position: absolute; left: 34px; top: 40px; width: 3px; height: 3px; border-radius: 50%; background: #FFFFFF; opacity: {{starOpacity}}"></div>
      <div style="position: absolute; left: 72px; top: 54px; width: 4px; height: 4px; border-radius: 50%; background: #FFFFFF; opacity: {{starOpacity}}"></div>
      <div style="position: absolute; left: 50%; top: 0; bottom: 0; width: 5px; margin-left: -2.5px; background: #FFFFFF"></div>
      <div style="position: absolute; top: 50%; left: 0; right: 0; height: 5px; margin-top: -2.5px; background: #FFFFFF"></div>
    </div>
    <div style="position: absolute; left: 86px; bottom: 12px; width: 200px; height: 40px; border-radius: 50%; background: {{rug}}"></div>
    <div style="position: absolute; left: 16px; bottom: 30px; width: 64px; height: 56px">
      <svg viewBox="0 0 64 56" width="64" height="56" aria-hidden="true">
        <path d="{{riceD}}" fill="#FFFFFF"/>
        <path d="M4,26 Q4,50 26,50 L38,50 Q60,50 60,26 Z" fill="#4A78C2"/>
        <rect x="0" y="22" width="64" height="8" rx="4" fill="#2F5FA3"/>
      </svg>
    </div>
    <div style="position: absolute; right: 22px; bottom: 36px; width: 44px; height: 44px; opacity: {{ballOpacity}}">
      <svg viewBox="0 0 44 44" width="44" height="44" aria-hidden="true">
        <circle cx="22" cy="22" r="20" fill="#D9534F"/>
        <path d="M3,16 Q22,34 41,16 L41,28 Q22,46 3,28 Z" fill="#FFFFFF"/>
      </svg>
    </div>
    <div style="position: absolute; left: 96px; bottom: 18px; width: 168px; height: 210px">
      <div style="width: 240px; height: 300px; transform: scale(0.7); transform-origin: top left">
        <dc-import name="Pet" pose="{{pose}}" accessory="{{accessory}}" hint-size="240px,300px"></dc-import>
      </div>
    </div>
    <div style="position: absolute; left: 14px; bottom: 196px; max-width: 322px; box-sizing: border-box; background: #FFFFFF; border-radius: 18px; padding: 11px 15px; font-family: 'M PLUS Rounded 1c', 'Noto Sans JP', sans-serif; font-size: 18px; font-weight: 700; line-height: 1.35; color: #18375B; white-space: pre-line">{{bubble}}</div>
    <div style="position: absolute; left: 60px; bottom: 189px; width: 14px; height: 14px; background: #FFFFFF; transform: rotate(45deg)"></div>
  </div>

  <sc-if value="{{showSync}}" hint-placeholder-val="{{false}}">
    <div style="display: flex; align-items: center; justify-content: center; gap: 8px; min-height: 32px; font-size: 16px; font-weight: 500">
      <span style="width: 22px; height: 22px; border-radius: 50%; background: #DFF1E7; color: #1E5E42; display: flex; align-items: center; justify-content: center">
        <svg viewBox="0 0 24 24" width="14" height="14" fill="none" stroke="currentColor" stroke-width="3" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M5 12l5 5 9-10"/></svg>
      </span>
      <span>{{statusText}}</span>
    </div>
  </sc-if>

  <div style="display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 24px">
    <sc-for list="{{buttons}}" as="b" hint-placeholder-count="4">
      <button onClick="{{b.pick}}" aria-label="{{b.aria}}" style="position: relative; min-height: 88px; box-sizing: border-box; border-radius: 20px; border: 2px solid #18375B; background: {{b.bg}}; color: {{b.fg}}; display: flex; align-items: center; gap: 10px; padding: 0 12px; text-align: left">
        <svg viewBox="0 0 24 24" width="28" height="28" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="{{b.iconD}}"/></svg>
        <span style="font-size: 24px; font-weight: 700; line-height: 1.1; white-space: nowrap">{{b.label}}</span>
        <sc-if value="{{b.done}}" hint-placeholder-val="{{false}}">
          <span style="position: absolute; top: 7px; right: 12px; font-size: 15px; font-weight: 500; font-variant-numeric: tabular-nums; line-height: 1">{{b.time}}</span>
        </sc-if>
      </button>
    </sc-for>
  </div>

  <div style="display: flex; flex-direction: column; gap: 6px; flex-grow: 1; min-height: 0; overflow: hidden; padding-top: 4px">
    <div style="display: flex; align-items: baseline; justify-content: space-between">
      <span style="font-size: 16px; font-weight: 700">{{listTitle}}</span>
      <span style="font-size: 12px; color: #444444">{{listCaption}}</span>
    </div>
    <sc-if value="{{noRecords}}" hint-placeholder-val="{{false}}">
      <div style="background: #FFFFFF; border: 1px dashed #B7C4D1; border-radius: 14px; padding: 12px; font-size: 15px; color: #444444; text-align: center">{{emptyText}}</div>
    </sc-if>
    <sc-for list="{{records}}" as="r" hint-placeholder-count="2">
      <div style="display: flex; align-items: center; gap: 10px; background: #FFFFFF; border: 1px solid #DCE4EC; border-radius: 14px; padding: 6px 12px; min-height: 42px; box-sizing: border-box">
        <span style="font-variant-numeric: tabular-nums; font-size: 16px; width: 46px">{{r.time}}</span>
        <span style="width: 28px; height: 28px; border-radius: 50%; background: {{r.tint}}; color: #18375B; display: flex; align-items: center; justify-content: center; flex-shrink: 0">
          <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="{{r.iconD}}"/></svg>
        </span>
        <span style="flex-grow: 1; font-size: 16px; font-weight: 500; line-height: 1.3">{{r.text}}</span>
        <sc-if value="{{showSync}}" hint-placeholder-val="{{false}}">
          <span style="font-size: 12px; background: #DFF1E7; color: #1E5E42; border-radius: 999px; padding: 2px 9px">同期済み</span>
        </sc-if>
      </div>
    </sc-for>
  </div>
</div>
</x-dc>
<script type="text/x-dc" data-dc-script data-props='{"scenario":{"editor":"enum","options":["morning","day","evening","night"],"default":"day","section":"シーン"},"wording":{"editor":"enum","options":["records","diary"],"default":"records","section":"文言"},"showSync":{"editor":"boolean","default":false,"section":"文言"},"$preview":{"width":390,"height":844}}'>
class Component extends DCLogic {
  labels() {
    return (this.props.wording || 'records') === 'diary'
      ? { wake: 'おはよう', meal: 'ごはん', walk: 'おさんぽ', sleep: 'おやすみ' }
      : { wake: '起床', meal: 'ごはん', walk: 'おさんぽ', sleep: 'おやすみ' };
  }

  scenarioBase() {
    const SC = {
      morning: { time: 'morning', recorded: [] },
      day: { time: 'day', recorded: ['wake', 'meal'] },
      evening: { time: 'evening', recorded: ['wake'] },
      night: { time: 'night', recorded: ['wake', 'meal', 'walk', 'sleep'] }
    };
    return SC[this.props.scenario || 'day'] || SC.day;
  }

  care(type) {
    const st = this.state || {};
    const recorded = (st.recorded || this.scenarioBase().recorded).slice();
    if (recorded.indexOf(type) < 0) recorded.push(type);
    const d = new Date();
    const times = Object.assign({}, st.times || {});
    times[type] = d.getHours() + ':' + ('0' + d.getMinutes()).slice(-2);
    this.setState({ recorded: recorded, times: times, thanks: type });
    clearTimeout(this._thanksTimer);
    this._thanksTimer = setTimeout(() => this.setState({ thanks: null }), 3000);
  }

  renderVals() {
    const st = this.state || {};
    const sc = this.scenarioBase();
    const recorded = st.recorded || sc.recorded;
    const times = Object.assign({ wake: '7:32', meal: '12:10', walk: '15:20', sleep: '21:05' }, st.times || {});
    const has = (t) => recorded.indexOf(t) >= 0;

    const THEME = {
      morning: { wall: '#FFF4D6', floor: '#EED9A3', sky: '#CFE6FA', sun: '#F0B429', sunX: 12, sunY: 42, cloud: 1, star: 0, rug: '#FFF9E8' },
      day: { wall: '#E0EFEF', floor: '#C3DBDB', sky: '#B9DDF5', sun: '#F7C948', sunX: 56, sunY: 8, cloud: 1, star: 0, rug: '#F1F8F8' },
      evening: { wall: '#FBE3D0', floor: '#E9C3A6', sky: '#F5B98E', sun: '#E8794A', sunX: 18, sunY: 52, cloud: 0, star: 0, rug: '#FDF1E8' },
      night: { wall: '#D9DEEA', floor: '#B7C0D4', sky: '#2F3A5F', sun: '#F5F0D8', sunX: 58, sunY: 12, cloud: 0, star: 1, rug: '#EAEDF4' }
    };
    const T = THEME[sc.time];

    let pose = 'normal';
    let bubble = '元気に待ってるよ';
    let accessory = 'none';
    if (st.thanks) {
      const THANKS = {
        wake: 'おはよう！\nきょうも いっしょだね',
        meal: 'ごはんはおいしい！ありがとう',
        walk: 'おさんぽ たのしかった！\nありがとう',
        sleep: 'おやすみなさい…\nまた あしたね'
      };
      pose = st.thanks === 'sleep' ? 'sleeping' : 'happy';
      bubble = THANKS[st.thanks] || 'ありがとう！';
      if (st.thanks === 'sleep') accessory = 'blanket';
    } else if (has('sleep')) {
      pose = 'sleeping';
      bubble = 'すやすや…おやすみなさい';
      accessory = 'blanket';
    } else if (sc.time === 'morning' && !has('wake')) {
      pose = 'wake';
      bubble = 'おはよう！起きたかな？';
    } else if (sc.time !== 'morning' && !has('meal')) {
      pose = 'hungry';
      bubble = 'おなかがすいたよ…\nいっしょにごはんが食べたいな';
    }

    const SUN = 'M8 12a4 4 0 1 0 8 0a4 4 0 1 0-8 0M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4';
    const BOWL = 'M3 11h18a9 9 0 0 1-18 0ZM7 11c0-3 2.5-5.5 5-5.5s5 2.5 5 5.5M12 2.5v2';
    const PAW = 'M8 15.5a4 4 0 1 0 8 0a4 4 0 1 0-8 0M4 9.5a2 2 0 1 0 4 0a2 2 0 1 0-4 0M8.5 5a2 2 0 1 0 4 0a2 2 0 1 0-4 0M11.5 5a2 2 0 1 0 4 0a2 2 0 1 0-4 0M16 9.5a2 2 0 1 0 4 0a2 2 0 1 0-4 0';
    const MOON = 'M21 13A9 9 0 1 1 11 3a7 7 0 0 0 10 10Z';
    const ICON = { wake: SUN, meal: BOWL, walk: PAW, sleep: MOON };
    const LABEL = this.labels();
    const TINT = { wake: '#FFF4D6', meal: '#FBE3D0', walk: '#DFF1E7', sleep: '#D9DEEA' };
    const order = ['wake', 'meal', 'walk', 'sleep'];
    const diary = (this.props.wording || 'records') === 'diary';
    const DIARY = { wake: 'おはようって言ってもらった', meal: 'いっしょにごはんを食べた', walk: 'いっしょにおさんぽした', sleep: 'おやすみって言ってもらった' };

    const buttons = order.map((t) => {
      const done = has(t);
      return {
        type: t, label: LABEL[t], iconD: ICON[t], done: done, time: times[t],
        bg: done ? '#FFFFFF' : '#18375B',
        fg: done ? '#18375B' : '#FFFFFF',
        aria: LABEL[t] + (done ? '（' + times[t] + ' に記録済み）' : ''),
        pick: () => this.care(t)
      };
    });
    const records = order.filter(has).map((t) => ({
      time: times[t], text: diary ? DIARY[t] : LABEL[t], iconD: ICON[t], tint: TINT[t]
    }));
    const n = records.length;

    return {
      wall: T.wall, floor: T.floor, sky: T.sky, sunColor: T.sun, sunX: T.sunX, sunY: T.sunY,
      cloudOpacity: T.cloud, starOpacity: T.star, rug: T.rug,
      pose: pose, accessory: accessory, bubble: bubble,
      riceD: has('meal') ? 'M8,26 Q32,4 56,26 Z' : '',
      ballOpacity: has('walk') ? 1 : 0,
      buttons: buttons, records: records, noRecords: n === 0,
      showSync: !!this.props.showSync,
      showFamilyButton: !diary,
      listTitle: diary ? 'ポチの日記' : '今日の記録',
      listCaption: diary ? 'ポチが書きました' : '',
      emptyText: diary ? 'きょうはまだ何も書いていないよ。ボタンを押すとポチが書くよ。' : 'まだ記録がありません。ボタンを押すと、ここに並びます。',
      statusText: n === 0 ? '今日のお世話 0件' : '今日のお世話 ' + n + '件・同期済み'
    };
  }
}
</script>
</body>
</html>

```

### A_Morning.dc.html

```html
<!doctype html>
<html lang="ja">
<head>
<meta charset="utf-8">
<title>案A 朝・おはよう</title>
<script src="./support.js"></script>
</head>
<body>
<x-dc>
<helmet>
<style>
body{margin:0;background:#F5F8FA}
</style>
</helmet>
<div style="width: 390px; height: 844px; box-sizing: border-box; background: #F5F8FA">
  <dc-import name="A_WarmRoom" scenario="morning" wording="diary" hint-size="390px,844px"></dc-import>
</div>
</x-dc>
<script type="text/x-dc" data-dc-script data-props='{"$preview":{"width":390,"height":844}}'>
class Component extends DCLogic {
  renderVals() {
    return {};
  }
}
</script>
</body>
</html>

```

### A_Evening.dc.html

```html
<!doctype html>
<html lang="ja">
<head>
<meta charset="utf-8">
<title>案A 夕方・おなかがすいた</title>
<script src="./support.js"></script>
</head>
<body>
<x-dc>
<helmet>
<style>
body{margin:0;background:#F5F8FA}
</style>
</helmet>
<div style="width: 390px; height: 844px; box-sizing: border-box; background: #F5F8FA">
  <dc-import name="A_WarmRoom" scenario="evening" wording="diary" hint-size="390px,844px"></dc-import>
</div>
</x-dc>
<script type="text/x-dc" data-dc-script data-props='{"$preview":{"width":390,"height":844}}'>
class Component extends DCLogic {
  renderVals() {
    return {};
  }
}
</script>
</body>
</html>

```

### A_Night.dc.html

```html
<!doctype html>
<html lang="ja">
<head>
<meta charset="utf-8">
<title>案A 夜・ねむり</title>
<script src="./support.js"></script>
</head>
<body>
<x-dc>
<helmet>
<style>
body{margin:0;background:#F5F8FA}
</style>
</helmet>
<div style="width: 390px; height: 844px; box-sizing: border-box; background: #F5F8FA">
  <dc-import name="A_WarmRoom" scenario="night" wording="diary" hint-size="390px,844px"></dc-import>
</div>
</x-dc>
<script type="text/x-dc" data-dc-script data-props='{"$preview":{"width":390,"height":844}}'>
class Component extends DCLogic {
  renderVals() {
    return {};
  }
}
</script>
</body>
</html>

```

### A_Diary.dc.html

```html
<!doctype html>
<html lang="ja">
<head>
<meta charset="utf-8">
<title>案A′ ポチの日記</title>
<script src="./support.js"></script>
</head>
<body>
<x-dc>
<helmet>
<style>
body{margin:0;background:#F5F8FA}
</style>
</helmet>
<div style="width: 390px; height: 844px; box-sizing: border-box; background: #F5F8FA">
  <dc-import name="A_WarmRoom" scenario="day" wording="diary" hint-size="390px,844px"></dc-import>
</div>
</x-dc>
<script type="text/x-dc" data-dc-script data-props='{"$preview":{"width":390,"height":844}}'>
class Component extends DCLogic {
  renderVals() {
    return {};
  }
}
</script>
</body>
</html>

```

### Family.dc.html

```html
<!doctype html>
<html lang="ja">
<head>
<meta charset="utf-8">
<title>家族の見守り画面（改善案）</title>
<script src="./support.js"></script>
</head>
<body>
<x-dc>
<helmet>
<link href="https://fonts.googleapis.com/css2?family=M+PLUS+Rounded+1c:wght@500;700&family=Noto+Sans+JP:wght@400;500;700&display=swap" rel="stylesheet">
<style>
body{margin:0;background:#F5F8FA;font-family:'Noto Sans JP',system-ui,sans-serif;color:#18375B}
a{color:#18375B}a:hover{color:#0F2440}
button{font-family:inherit;cursor:pointer}
</style>
</helmet>
<div style="width: 390px; height: 844px; box-sizing: border-box; background: #F5F8FA; padding: 12px 20px 16px; display: flex; flex-direction: column; gap: 14px; color: #18375B; font-family: 'Noto Sans JP', system-ui, sans-serif">

  <div style="display: flex; align-items: center; gap: 8px; min-height: 44px">
    <div style="flex-grow: 1; display: flex; flex-direction: column; gap: 2px">
      <span style="font-family: 'M PLUS Rounded 1c', 'Noto Sans JP', sans-serif; font-size: 22px; font-weight: 700; line-height: 1.1">見守り</span>
      <span style="font-size: 14px; color: #444444">9月29日（火）</span>
    </div>
    <button aria-label="お知らせ（未読 1件）" style="position: relative; min-height: 40px; padding: 0 14px 0 12px; border-radius: 999px; border: 1.5px solid #B7C4D1; background: #FFFFFF; color: #18375B; font-size: 14px; font-weight: 500; display: inline-flex; align-items: center; gap: 6px">
      <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M6 9a6 6 0 0 1 12 0c0 6 2 8 2 8H4s2-2 2-8M10 21h4"/></svg>
      <span>お知らせ</span>
      <span style="min-width: 20px; height: 20px; box-sizing: border-box; border-radius: 999px; background: #B23A2E; color: #FFFFFF; font-size: 12px; font-weight: 700; display: inline-flex; align-items: center; justify-content: center; padding: 0 6px">1</span>
    </button>
    <button style="min-height: 40px; padding: 0 14px; border-radius: 999px; border: 1.5px solid #B7C4D1; background: #FFFFFF; color: #18375B; font-size: 14px; font-weight: 500">生活リズム</button>
  </div>

  <div style="background: #FFFFFF; border-radius: 20px; border: 1px solid #DCE4EC; padding: 14px 16px; display: flex; flex-direction: column; gap: 12px">
    <div style="display: flex; align-items: center; gap: 14px">
      <div style="width: 60px; height: 60px; border-radius: 50%; background: #E0EFEF; overflow: hidden; flex-shrink: 0">
        <div style="width: 240px; height: 300px; transform: translateY(-7px) scale(0.25); transform-origin: top left">
          <dc-import name="Pet" pose="normal" face-only="{{yes}}" hint-size="240px,300px"></dc-import>
        </div>
      </div>
      <div style="display: flex; flex-direction: column; gap: 2px">
        <span style="font-size: 13px; color: #444444">きょうの様子（本人が押した記録）</span>
        <span style="font-size: 18px; font-weight: 700">記録 2件 ・ 最後の記録 12:10</span>
      </div>
    </div>
    <div style="display: flex; flex-wrap: wrap; gap: 8px">
      <span style="display: inline-flex; align-items: center; gap: 6px; background: #DFF1E7; color: #18375B; border-radius: 999px; padding: 6px 12px; font-size: 14px">
        <svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="#1E5E42" stroke-width="3" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M5 12l5 5 9-10"/></svg>
        <span>同期済み ・ 端末と 12:12 に連絡</span>
      </span>
      <span style="display: inline-flex; align-items: center; gap: 6px; background: #FBF0D4; color: #18375B; border-radius: 999px; padding: 6px 12px; font-size: 14px">
        <svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="#7A5A12" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18ZM12 7v5l3 2"/></svg>
        <span>確認待ち 1件（予定時刻を過ぎています）</span>
      </span>
    </div>
  </div>

  <div style="background: #FFFFFF; border-radius: 20px; border: 1px solid #DCE4EC; padding: 16px 16px 8px; display: flex; flex-direction: column; gap: 0">
    <div style="display: flex; align-items: baseline; justify-content: space-between; padding-bottom: 10px">
      <span style="font-size: 16px; font-weight: 700">きょうの記録</span>
      <span style="font-size: 12px; color: #444444">本人の端末の時刻</span>
    </div>

    <div style="display: flex; align-items: stretch; gap: 12px; min-height: 66px">
      <span style="width: 46px; padding-top: 8px; font-size: 17px; font-variant-numeric: tabular-nums">7:32</span>
      <div style="position: relative; width: 36px; display: flex; justify-content: center; flex-shrink: 0">
        <div style="position: absolute; top: 24px; bottom: 0; left: 17px; width: 2px; background: #DCE4EC"></div>
        <span style="position: relative; width: 34px; height: 34px; border-radius: 50%; background: #FFF4D6; border: 2px solid #18375B; box-sizing: border-box; color: #18375B; display: flex; align-items: center; justify-content: center; margin-top: 4px">
          <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M8 12a4 4 0 1 0 8 0a4 4 0 1 0-8 0M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4"/></svg>
        </span>
      </div>
      <div style="display: flex; flex-direction: column; gap: 2px; padding-top: 8px; padding-bottom: 12px">
        <span style="font-size: 18px; font-weight: 700">起きたよ</span>
      </div>
    </div>

    <div style="display: flex; align-items: stretch; gap: 12px; min-height: 66px">
      <span style="width: 46px; padding-top: 8px; font-size: 17px; font-variant-numeric: tabular-nums">12:10</span>
      <div style="position: relative; width: 36px; display: flex; justify-content: center; flex-shrink: 0">
        <div style="position: absolute; top: 0; bottom: 0; left: 17px; width: 2px; background: #DCE4EC"></div>
        <span style="position: relative; width: 34px; height: 34px; border-radius: 50%; background: #FBE3D0; border: 2px solid #18375B; box-sizing: border-box; color: #18375B; display: flex; align-items: center; justify-content: center; margin-top: 4px">
          <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M3 11h18a9 9 0 0 1-18 0ZM7 11c0-3 2.5-5.5 5-5.5s5 2.5 5 5.5M12 2.5v2"/></svg>
        </span>
      </div>
      <div style="display: flex; flex-direction: column; gap: 2px; padding-top: 8px; padding-bottom: 12px">
        <span style="font-size: 18px; font-weight: 700">ごはんを食べたよ</span>
        <span style="font-size: 13px; color: #444444">あとから届きました（端末の操作は 12:10、同期は 12:24）</span>
      </div>
    </div>

    <div style="display: flex; align-items: stretch; gap: 12px; min-height: 66px">
      <span style="width: 46px; padding-top: 8px; font-size: 17px; font-variant-numeric: tabular-nums; color: #444444">15:00</span>
      <div style="position: relative; width: 36px; display: flex; justify-content: center; flex-shrink: 0">
        <div style="position: absolute; top: 0; bottom: 0; left: 17px; width: 2px; background: #DCE4EC"></div>
        <span style="position: relative; width: 34px; height: 34px; border-radius: 50%; background: #FBF0D4; border: 2px dashed #7A5A12; box-sizing: border-box; color: #7A5A12; display: flex; align-items: center; justify-content: center; margin-top: 4px">
          <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M8 15.5a4 4 0 1 0 8 0a4 4 0 1 0-8 0M4 9.5a2 2 0 1 0 4 0a2 2 0 1 0-4 0M8.5 5a2 2 0 1 0 4 0a2 2 0 1 0-4 0M11.5 5a2 2 0 1 0 4 0a2 2 0 1 0-4 0M16 9.5a2 2 0 1 0 4 0a2 2 0 1 0-4 0"/></svg>
        </span>
      </div>
      <div style="display: flex; flex-direction: column; gap: 2px; padding-top: 8px; padding-bottom: 12px">
        <span style="font-size: 18px; font-weight: 700">おさんぽ（予定）</span>
        <span style="font-size: 13px; color: #7A5A12; font-weight: 500">まだ記録がありません。確認待ち（30分待ってお知らせ済み）</span>
      </div>
    </div>

    <div style="display: flex; align-items: stretch; gap: 12px; min-height: 60px">
      <span style="width: 46px; padding-top: 8px; font-size: 17px; font-variant-numeric: tabular-nums; color: #6B7A88">21:00</span>
      <div style="position: relative; width: 36px; display: flex; justify-content: center; flex-shrink: 0">
        <div style="position: absolute; top: 0; height: 22px; left: 17px; width: 2px; background: #DCE4EC"></div>
        <span style="position: relative; width: 34px; height: 34px; border-radius: 50%; background: #FFFFFF; border: 2px dashed #8A98A6; box-sizing: border-box; color: #6B7A88; display: flex; align-items: center; justify-content: center; margin-top: 4px">
          <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M21 13A9 9 0 1 1 11 3a7 7 0 0 0 10 10Z"/></svg>
        </span>
      </div>
      <div style="display: flex; flex-direction: column; gap: 2px; padding-top: 8px; padding-bottom: 12px">
        <span style="font-size: 18px; font-weight: 700; color: #6B7A88">おやすみ（予定）</span>
        <span style="font-size: 13px; color: #6B7A88">予定時刻はまだ先です</span>
      </div>
    </div>
  </div>

  <div style="flex-grow: 1"></div>

  <button style="display: flex; align-items: flex-start; gap: 8px; text-align: left; background: none; border: 0; padding: 4px 0; color: #444444; font-size: 13px; line-height: 1.45">
    <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" style="flex-shrink: 0; margin-top: 1px"><path d="M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18ZM12 11v5M12 8v.5"/></svg>
    <span>この画面は本人が記録した事実を表示します。健康状態や安否の判定、緊急通報の代わりにはなりません。（タップで説明を読む）</span>
  </button>
</div>
</x-dc>
<script type="text/x-dc" data-dc-script data-props='{"$preview":{"width":390,"height":844}}'>
class Component extends DCLogic {
  renderVals() {
    return { yes: true };
  }
}
</script>
</body>
</html>

```
