/**
 * Cloud Functions のエントリ。
 *
 *   - onCareEventWritten → dailySummaries/{localDate} を毎回再計算（F-03）。ペットの成長 pet/growth も数え直す
 *   - checkRoutines      → 15 分ごとの確認判定・FCM・未同期判定（F-05 / F-06 / F-07）
 *
 * コスト対策として maxInstances と timeoutSeconds を小さく固定する。
 */
import { initializeApp } from "firebase-admin/app";
import { getFirestore } from "firebase-admin/firestore";
import { getMessaging } from "firebase-admin/messaging";
import { setGlobalOptions } from "firebase-functions/v2";
import { onDocumentWritten } from "firebase-functions/v2/firestore";
import { onSchedule } from "firebase-functions/v2/scheduler";
import { logger } from "firebase-functions";
import { recomputeGrowth } from "./growthWriter";
import { runRoutineCheck } from "./routineChecker";
import { recomputeDailySummary } from "./summaryWriter";

initializeApp();

setGlobalOptions({
  region: "asia-northeast1",
  maxInstances: 2,
  timeoutSeconds: 60,
  memory: "256MiB",
});

/** careEvents が書かれたら、当日の dailySummaries とペットの成長を再計算する。 */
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

    // 成長の失敗で家族向けの要約まで失敗扱いにしない。次の記録でその日を数え直すので追いつく
    try {
      const points = await recomputeGrowth(getFirestore(), groupId, localDate, new Date());
      if (points !== null) logger.info("pet growth updated", { groupId, localDate, points });
    } catch (error) {
      logger.error("pet growth update failed", { groupId, localDate, error });
    }
  },
);

/**
 * 15 分ごとに生活リズムを確認し、必要なときだけ家族に通知する。
 * 同じ日・同じ予定の通知は notifications/{dedupeKey} で 1 回に抑える。
 */
export const checkRoutines = onSchedule(
  { schedule: "every 15 minutes", timeZone: "Asia/Tokyo" },
  async () => {
    const result = await runRoutineCheck(getFirestore(), getMessaging(), new Date());
    logger.info("checkRoutines done", result);
  },
);
