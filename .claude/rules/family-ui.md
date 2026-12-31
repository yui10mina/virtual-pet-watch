---
paths:
  - "app/src/main/java/jp/ac/example/virtualpetwatch/ui/family/**"
  - "app/src/main/res/layout/activity_family_home.xml"
  - "app/src/main/res/layout/activity_notifications.xml"
  - "app/src/main/res/layout/activity_routine_settings.xml"
  - "app/src/main/res/layout/item_timeline_row.xml"
  - "functions/src/domain/notify.ts"
---

# 家族画面と家族へのお知らせのルール

家族側を変えるときに守る。根拠は `docs/design-principles.md` の P6〜P8。

- 出すのは本人が押した事実だけ（「起きたよ 7:45」）。推測・評価・達成率を出さない。「異常・健康・安否」の語を使わない
- 未同期（通信の話）と確認待ち（記録が無い話）は、文字・アイコン・色のすべてで分ける
- 家族が読むのは `dailySummaries` だけ。`careEvents`、`triggerSource`、ペットの種類・成長・小物は読まない・出さない
- 確認のお知らせは、同じ日・同じ予定につき 1 回、8〜21 時だけ。お薬は「押されていない」の意味で、飲み忘れの判定ではない
- 画面や文言を変えたら、`docs/architecture-v2.md` §3、`docs/experiment-kit/02-guide-family.md`、`docs/acceptance-checklist.md` の F を見直す
