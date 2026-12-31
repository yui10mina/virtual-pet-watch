---
paths:
  - "firestore.rules"
  - "tests/rules/**"
  - "app/src/main/java/jp/ac/example/virtualpetwatch/data/**"
  - "functions/src/**"
---

# データとルールを変えるときのルール

- `firestore.rules` を変えたら、同じ PR で `tests/rules` にテストを足す。許可と拒否の両方を書く
- PR はサーバー（ルール・Functions）→ アプリ → 文書の順に分ける。アプリは、配備済みのルールで動く形にする
- 配布済みの版と食い違わないよう、フィールドの追加は「無くても読める」形にする。名前の変更・削除はしない
- 記録する項目を増やすときは、同意書（`docs/experiment-kit/03-consent.md`）、説明画面（`strings.xml` の `consent_*`、`ConsentStore.CURRENT_VERSION` を上げる）、実装を同じ PR 群で変える
- Firestore の読み取り回数が増える変更は、PR の本文に見積もりを書く（無料枠 1 日 5 万件、予算アラート ¥500）
- マージしても本番は変わらない。配備は、本人が PR 番号を挙げて指示したときだけ。配備の前に main でテストとスモークを通す
- 文書は `docs/architecture-v2.md` §5〜§7、`docs/security.md`、`docs/decisions.md` を見直す
