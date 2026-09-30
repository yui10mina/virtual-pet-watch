# 決定記録

設計上の決定と理由を時系列で残します。変更する場合は取り消し線ではなく、新しい行を追加して「置き換え」と書きます。

| 日付 | ID | 決定 | 理由 | 影響するdocs |
| --- | --- | --- | --- | --- |
| 2026-09-02 | D1 | FirebaseをBlazeプランにする。予算アラート500円を設定済み | Cloud Functions・Cloud Scheduler・サーバー送信FCMがSparkでは使えない。想定利用量は無料枠内 | security.md、schedule-2026-09.md §6（Plan Bは不採用） |
| 2026-09-02 | D2 | Cloud FunctionsはTypeScript。同一リポジトリ`functions/`、リージョン`asia-northeast1` | 公式サンプルがTypeScript中心。型でフィールド名の誤りを検出できる。ルール・Android・Functionsを同じPRで変更できる | architecture-v2.md §7 |
| 2026-09-02 | D3 | 「高齢者のUID＝groupId」を正式仕様にする。別のグループ作成フローは作らない | グループは常に高齢者1人＋家族なのでUIDで一意になる。移行に約1週間かかる工数をW2の家族タイムラインに回す。制約：高齢者1人につき1グループ | architecture-v2.md §5、firebase-firestore.md |
| 2026-09-02 | D4 | 高齢者側のボタンは4つ（起床・ごはん・おさんぽ・おやすみ）。企画書の2ボタン案は不採用 | 起床の記録が確認通知の判定に必須。おやすみは就寝後のおねがい通知停止に使う | requirements.md FR-03、architecture-v2.md §3 |
| 2026-09-02 | D5 | 歩数計（Foreground Service）はMVPから外す。M3（10/18）以降に余裕があれば「おさんぽ」の補助情報として検討 | Android 14以降のFGS種別・常駐通知・身体活動権限の対応で1〜2週間かかる。間接センシングの方針とも境界が曖昧 | architecture-v2.md §13 |
| 2026-09-02 | D6 | ペットは空腹・通常・就寝の3状態GIFをGlideで表示。画像が揃うまでは絵文字で状態切替ロジックだけ先行実装 | minSdk 26のまま依存1つで済む。画像は後から差し替え可能 | architecture-v2.md §3、schedule-2026-09.md A-04 |
| 2026-09-28 | D6-2 | ペットの絵は班で描いた VectorDrawable 4 枚（ふつう・うれしい・おなかがすいた・ねむり）。GIF と Glide は使わない | 素材の当てが無かったため。ベクターならライセンスの心配がなく、依存を増やさず、どの画面でもにじまない。差し替えは drawable/pet_*.xml を置き換えるだけ | PR #73 |

## 未決定（次に決めるもの）

- 許容遅延の既定値（案：起床90分、ごはん120分、おさんぽ180分、おやすみは判定なし）
- 未同期とみなす閾値（案：`devices.lastSeenAt`から6時間）
- 実験参加者への配布方法（App DistributionかAPK直接）
- 最終発表の日程
