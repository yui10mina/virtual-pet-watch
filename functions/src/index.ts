/**
 * Cloud Functions のエントリ。
 *
 * F-01 では関数の登録と共通設定だけを置く。中身は次の Issue で実装する:
 *   - onCareEventWritten → F-03（dailySummaries の再計算）
 *   - checkRoutines      → F-05 / F-07（確認判定・FCM・未同期判定）
 *
 * コスト対策として maxInstances と timeoutSeconds を小さく固定する。
 */
import { initializeApp } from "firebase-admin/app";
import { setGlobalOptions } from "firebase-functions/v2";
import { onDocumentWritten } from "firebase-functions/v2/firestore";
import { onSchedule } from "firebase-functions/v2/scheduler";
import { logger } from "firebase-functions";

initializeApp();

setGlobalOptions({
  region: "asia-northeast1",
  maxInstances: 2,
  timeoutSeconds: 60,
  memory: "256MiB",
});

/** careEvents が書かれたら当日の dailySummaries を再計算する（F-03 で実装）。 */
export const onCareEventWritten = onDocumentWritten(
  "groups/{groupId}/careEvents/{eventId}",
  async (event) => {
    const { groupId, eventId } = event.params;
    logger.info("careEvent written", { groupId, eventId, exists: event.data?.after.exists });
    // TODO(F-03): 当日の careEvents を全件読み、dailySummaries/{localDate} を再計算する
  },
);

/** 15 分ごとに生活リズムを確認し、必要なときだけ家族に通知する（F-05 / F-07 で実装）。 */
export const checkRoutines = onSchedule(
  { schedule: "every 15 minutes", timeZone: "Asia/Tokyo" },
  async () => {
    logger.info("checkRoutines tick");
    // TODO(F-05): 全グループの routines を評価し、notifications/{dedupeKey} を作成して FCM を送る
    // TODO(F-07): devices.lastSeenAt が古いグループに sync_unconfirmed を 1 回だけ送る
  },
);
