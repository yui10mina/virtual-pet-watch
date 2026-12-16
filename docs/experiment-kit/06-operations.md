# 実験中の運用（班員向け）

## 1. 毎週やること（当番、30 分）

| 見るもの | 場所・コマンド | 正常の目安 | おかしいとき |
| --- | --- | --- | --- |
| 請求・使用量 | Firebase Console → 使用量と請求。予算アラート ¥500 | 無料枠内 | 読み取り回数の急増を PM に報告 |
| クラッシュ | Firebase Console → Crashlytics | 新しい問題 0 件 | Issue にする（ラベル `experiment`） |
| Functions のエラー | `firebase functions:log --project virtual-pet-watch-dev` を `failed` / `error` で絞る | 0 件 | 内容を Issue に。FCM の失敗が続く家族には、アプリを開いてもらう |
| 記録の欠け | 下の §2 のエクスポートで、参加者ごとの記録日数・起動日数を見る | 毎日 1 件以上の記録がある日が多い | 3 日以上記録も起動もないペアは、中間ヒアリング前でも電話で様子を聞く（責めない） |
| 確認のお知らせ | `notifications.csv` の件数と `state` | 同じ日・同じ予定で 1 件まで。`failed` が少ない | `failed` が続く家族はトークン切れの可能性。アプリを開いてもらう |

結果は「週次記録」（班の共有ドライブ）に 1 行で残す（X-01）。

## 2. 途中経過のエクスポート

`participants.json` と、Firebase の読み取り権限を持つサービスアカウント鍵が必要（どちらもリポジトリ外）。

```bash
node functions/scripts/export-evaluation.mjs --project virtual-pet-watch-dev --participants <participants.json のパス> --from 2026-10-26 --to 2026-11-15 --out <出力フォルダ>
```

出力フォルダはリポジトリの外にする（`export/` は `.gitignore` 済みだが、班の共有ドライブに置くのが原則）。列の意味と指標の出し方は `docs/architecture-v2.md` §10。

## 3. 中間ヒアリング（11/16〜11/22、電話 1 本 10 分）

目的は困りごとの早期発見。評価のためのインタビューは終了後に行う。

- アプリで困っていることはありますか（操作・通知・電池）
- ペットの「おねがい」やお知らせの回数は多すぎませんか
- 続けられそうですか（やめても大丈夫であることも伝える）
- 家族へ: 確認のお知らせで不安になったことはありませんか

聞いた内容は参加者番号で対応記録に残す。設定変更の希望があれば、家族の生活リズム画面で一緒に変える。

## 4. 実験終了（11/29）

1. 参加者に終了の連絡をし、インタビューの日程を決める
2. 最終のエクスポートを実行し、出力を「凍結データ」として共有ドライブの読み取り専用フォルダに置く（日時を記録）
3. 確認のお知らせを止める。実験終了後に家族へ通知が届き続けないようにするため

```bash
firebase functions:delete checkRoutines --project virtual-pet-watch-dev --region asia-northeast1
```

   （開発を続けるときは `firebase deploy --only functions` で戻せる）
4. アプリをアンインストールしてよいことを伝える。App Distribution のテスターを外す
5. 削除の扱い: 分析に必要なデータを書き出した後、`groups/{g}` 配下を削除スクリプトで消す（`05-support.md` §4 と同じ手順、全ペア）。`careEvents` と `notifications` は TTL で 90 日後に自動で消えるが、`usage` と `dailySummaries` は消えないため
6. `participants.json` とセットアップ記録表の扱いを、所属の規程に合わせて決める
