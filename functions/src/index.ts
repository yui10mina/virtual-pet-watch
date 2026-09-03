/**
 * Cloud Functions のエントリ。
 *
 *   - onCareEventWritten → dailySummaries/{localDate} を毎回再計算（F-03）
 *   - checkRoutines      → F-05 / F-07 で実装（確認判定・FCM・未同期判定）
 *
 * コスト対策として maxInstances と timeoutSeconds を小さく固定する。
 */
import { initializeApp } from "firebase-admin/app";
import { getFirestore } from "firebase-admin/firestore";
import { setGlobalOptions } from "firebase-functions/v2";
import { onDocumentWritten } from "firebase-functions/v2/firestore";
import { onSchedule } from "firebase-functions/v2/scheduler";
import { logger } from "firebase-functions";
import { recomputeDailySummary } from "./summaryWriter";

initializeApp();

setGlobalOptions({
  region: "asia-northeast1",
  maxInstances: 2,
  timeoutSeconds: 60,
  memory: "256MiB",
});

/** careEvents が書かれたら当日の dailySummaries を再計算する。 */
export const onCareEventWritten = onDocumentWritten(
  "groups/{groupId}/careEvents/{eventId}",
  async (event) => {
    const { groupId, eventId } = event.params;
    const after = event.data?.after;
    const before = event.data?.before;
    const localDate =
      (after?.exists ? after.get("localDate") : undefined) ??
      (before?.exists ? before.get("localDate") : undefined);
    if (typeof localDate !== "string") {
      logger.warn("careEvent without localDate", { groupId, eventId });
      return;
    }
    const result = await recomputeDailySummary(getFirestore(), groupId, localDate, new Date());
    logger.info("dailySummary updated", { groupId, localDate, ...result });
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
