# 実験キット（Q-05）

3 週間の実証実験（`docs/evaluation.md`）を始めるために、班が用意・配布・運用するものをまとめる。
日付は `docs/schedule-2026-09.md` の計画どおり。前倒しする場合は班で決めて、この表だけ書き換える。

## 1. 流れと日程

| 時期 | やること | 担当 | 文書 |
| --- | --- | --- | --- |
| 〜10/25 | 班のフィードバック反映（お薬・1 ボタン・複数時刻・とりけす）と配備 | 開発 | `docs/design-principles.md` §4 |
| 〜11/1 | 参加ペアの確保、participantId の採番、実験用アカウントの作成。フィーチャーフリーズ・RC | PM | 本書 §3、[04-setup.md](04-setup.md) §1 |
| 11/2〜11/8 | 同意書の取得、端末のセットアップ訪問（1 ペア 30〜45 分） | PM＋班員 1 名 | [03-consent.md](03-consent.md)、[04-setup.md](04-setup.md) |
| 11/9 | 実験開始（3 週間） | 全員 | [06-operations.md](06-operations.md) |
| 11/9〜11/29 | 週次チェック、問い合わせ対応 | 当番制 | [05-support.md](05-support.md)、[06-operations.md](06-operations.md) |
| 11/16〜11/22 | 中間ヒアリング（電話 1 本） | PM | [06-operations.md](06-operations.md) §3 |
| 11/29 | 実験終了、データ凍結 | PM＋Firebase 担当 | [06-operations.md](06-operations.md) §4 |
| 11/30〜12/6 | インタビュー、CSV 出力、削除依頼への対応 | PM | `docs/evaluation.md` §4〜5 |

## 2. 配るもの・使うもの

| もの | 誰に | 文書・場所 |
| --- | --- | --- |
| 本人向けの説明書（大きい字で印刷、A4 1 枚） | 本人 | [01-guide-elder.md](01-guide-elder.md) |
| 家族向けの説明書（A4 2 枚） | 家族 | [02-guide-family.md](02-guide-family.md) |
| 研究参加の説明書と同意書（2 部作成し 1 部を渡す） | 本人・家族 | [03-consent.md](03-consent.md) |
| アカウントのお知らせ（ログイン ID とパスワードを書いた紙） | 本人・家族 | [04-setup.md](04-setup.md) §1 の様式 |
| 問い合わせ先カード | 本人・家族 | [05-support.md](05-support.md) §1 |
| アプリ（release 署名の APK） | 本人端末・家族端末 | `docs/release.md` §2〜3 |
| セットアップ記録表・対応表（participantId と uid） | 班内のみ | **リポジトリに置かない**（§4） |

## 3. participantId の決め方

- ペアごとに `P01`, `P02`, … を振る。本人は `P01`、家族は `P01-F1`（家族が 2 人なら `P01-F2`）
- 実名・学籍番号・電話番号を participantId に含めない
- 実験用アカウントのログイン ID も participantId から作る（[04-setup.md](04-setup.md) §1）。Firebase に実名やふだんのメールアドレスを入れないため

## 4. 班内だけで持つもの（リポジトリに置かない）

次のファイルは班の共有ドライブの、参加者対応をする班員だけが開けるフォルダに置く。GitHub には上げない（`.gitignore` にも `participants*.json` と `export/` を追加済み）。

| ファイル | 中身 | 使う場面 |
| --- | --- | --- |
| `participants.json` | `{ "<本人の uid>": "P01", "<家族の uid>": "P01-F1" }` | 匿名エクスポート（`functions/scripts/export-evaluation.mjs`）、削除依頼 |
| セットアップ記録表 | participantId、訪問日、端末の機種と Android の版、確認項目の結果 | 問い合わせ対応 |
| 同意書の原本 | 署名済みの紙 | 保管のみ。実験終了後の扱いは所属の規程に従う |
| 連絡先の控え | participantId と連絡先 | 問い合わせ・中間ヒアリング |

uid は Firebase Console → Authentication のユーザー一覧で、ログイン ID から調べられる。

## 5. 開始前チェック

- [ ] 削除スクリプト（`functions/scripts/delete-participant.mjs`）が main にあり、担当者がエミュレータの確認（`delete-participant.smoke.mjs`）を一度流している。**揃うまで実験を始めない**（同意書で約束した削除依頼に応えられないため）
- [ ] 同意書が全ペアぶん揃っている（本人・家族それぞれ）
- [ ] 全端末でセットアップ記録表の確認項目が○（[04-setup.md](04-setup.md) §4）
- [ ] `participants.json` に全員の uid が入っている
- [ ] 配った APK が release 鍵で署名された RC（`v0.9.0` 以降）である。説明画面の保存期間の文言が同意書 §5 と一致している
- [ ] Firebase の予算アラートが有効（`docs/security.md` §9）
- [ ] 問い合わせ当番の表が班内で共有されている（[05-support.md](05-support.md) §2）
- [ ] テスト用アカウント（eldertest など）で通知が参加者に飛ばないことを確認（テスト用グループは参加者のグループと別なので通常は起きない）
