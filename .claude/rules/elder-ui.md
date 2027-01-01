---
paths:
  - "app/src/main/java/jp/ac/example/virtualpetwatch/ui/elder/**"
  - "app/src/main/res/layout/activity_pet.xml"
  - "app/src/main/res/layout/activity_choose_pet.xml"
  - "app/src/main/res/layout/item_care_button.xml"
  - "app/src/main/res/layout/item_diary_row.xml"
  - "app/src/main/res/values/strings.xml"
---

# 本人画面のルール

本人画面（ペットを育てる側）を変えるときに守る。根拠は `docs/design-principles.md` の P1〜P4。

- 文言はペット目線。本人に見せないもの: 同期の状態、件数、点数、達成率、連続日数、家族への言及、健康の推測
- 記録は 1 タップ。押す前の確認・入力・写真を挟まない。押し間違いは 10 秒の「とりけす」で救う
- 4 枠のボタンは位置と種別を変えない（左上だけ おはよう／おやすみ を交互）。88dp 以上、間隔 24dp、文字 22sp 以上。色だけで状態を伝えない
- レイアウトを変えたら、Pixel 4 の標準だけでなく、幅 360dp と文字 1.3 倍でも画面を撮って確かめる（変え方は `docs/dogfooding.md` §3、受け入れ E16）。お世話ボタンの文字は 24sp で、入らないときだけ縮む
- 縦が足りないときの順番: 4 つのボタン → 日記のいちばん新しい行と「とりけす」 → ペット → 部屋の小物。小物は隠れてよい
- 吹き出しの言葉を長くしたら、`PetActivity.BUBBLE_LONGEST` を見直す。言葉によってボタンの位置が動く作りにしない
- 催促は「ペットのおねがい」。押し忘れを責める言葉を書かない
- おくすりで点や小物を増やさない（飲む回数を増やす動機を作らない）
- 新しい演出は、家族画面に出ないことを確かめる。出るなら `vpw-design-check` で判定してから
- 画面や文言を変えたら、`docs/architecture-v2.md` §3、`docs/experiment-kit/01-guide-elder.md`、`docs/acceptance-checklist.md` の E を見直す
