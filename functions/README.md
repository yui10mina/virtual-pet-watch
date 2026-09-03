# Cloud Functions

`docs/architecture-v2.md` §7 のサーバー処理。TypeScript、リージョン `asia-northeast1`。

| 関数 | トリガ | 状態 |
| --- | --- | --- |
| `onCareEventWritten` | `groups/{g}/careEvents/{e}` の書込 | 雛形（F-03 で dailySummaries 再計算を実装） |
| `checkRoutines` | 15 分ごと（Cloud Scheduler、JST） | 雛形（F-05 / F-07 で確認判定・FCM を実装） |

判定ロジックは `src/domain/` に純関数で置き、Vitest でテストする。Android 側の `domain/RoutineSchedule.java` と同じ規則（期限＝予定時刻＋許容遅延、期限ちょうどは待ち）。

## 開発

```bash
cd functions
npm ci
npm test          # 純関数のテスト
npm run build     # lib/ に出力
```

エミュレータで動かす（リポジトリ直下で）:

```bash
firebase emulators:start --only functions,firestore
```

## デプロイ

Blaze プランと `firebase login` が必要。デプロイした人は PR に日時を書く。

```bash
firebase deploy --only functions
```

`maxInstances: 2`・`timeoutSeconds: 60` を固定しているので、不具合で暴走しても課金は小さく抑えられる。予算アラート（500 円）は Google Cloud 側で設定済み。
