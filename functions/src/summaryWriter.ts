/**
 * Firestore を読んで buildDailySummary に渡し、結果を dailySummaries に書く。
 * 差分更新ではなく毎回全件から再計算するので、同じイベントを何度処理しても壊れない。
 */
import { FieldValue, Timestamp, type Firestore } from "firebase-admin/firestore";
import { logger } from "firebase-functions";
import { isCareType, type CareType } from "./domain/careType";
import { parseTimeToMinutes, type Routine } from "./domain/routine";
import { buildDailySummary, type CareEventInput } from "./domain/summary";
import { DEFAULT_TIME_ZONE, isValidTimeZone, localMinutes } from "./domain/time";

export interface RecomputeResult {
  items: number;
  petState: string;
  deviceSync: string;
}

export async function recomputeDailySummary(
  db: Firestore,
  groupId: string,
  localDate: string,
  now: Date,
): Promise<RecomputeResult> {
  const groupRef = db.collection("groups").doc(groupId);

  const [groupSnap, routinesSnap, eventsSnap, devicesSnap] = await Promise.all([
    groupRef.get(),
    groupRef.collection("routines").get(),
    groupRef.collection("careEvents").where("localDate", "==", localDate).get(),
    db.collection("devices").where("groupId", "==", groupId).where("role", "==", "elder").get(),
  ]);

  const tzRaw = groupSnap.get("timezone");
  const timeZone = isValidTimeZone(tzRaw) ? tzRaw : DEFAULT_TIME_ZONE;

  const routines: Partial<Record<CareType, Routine>> = {};
  for (const doc of routinesSnap.docs) {
    const type = doc.id;
    if (!isCareType(type)) continue;
    const data = doc.data();
    // 不正な expectedTime が 1 件でもあると evaluateRoutine が throw して、そのグループの
    // 要約更新が以後すべて失敗し続ける。ここで検証し、不正なら既定値に戻して続行する。
    if (typeof data.expectedTime !== "string" || parseTimeToMinutes(data.expectedTime) === null) {
      logger.warn("invalid routine expectedTime; using default", { groupId, type, expectedTime: data.expectedTime });
      continue;
    }
    routines[type] = {
      type,
      expectedTime: data.expectedTime,
      graceMinutes: typeof data.graceMinutes === "number" ? data.graceMinutes : 0,
      enabled: data.enabled !== false,
    };
  }

  const events: CareEventInput[] = eventsSnap.docs.map((doc) => {
    const data = doc.data();
    return {
      type: String(data.type ?? ""),
      label: typeof data.label === "string" ? data.label : undefined,
      occurredAt: toDate(data.occurredAt),
      createdAt: toDate(data.createdAt),
    };
  });

  let elderLastSeenAt: Date | null = null;
  for (const doc of devicesSnap.docs) {
    const seen = toDate(doc.get("lastSeenAt"));
    if (seen && (!elderLastSeenAt || seen > elderLastSeenAt)) elderLastSeenAt = seen;
  }

  const summary = buildDailySummary({
    localDate,
    events,
    routines,
    nowMinutes: localMinutes(now, timeZone),
    elderLastSeenAt,
    now,
  });

  await groupRef
    .collection("dailySummaries")
    .doc(localDate)
    .set({
      localDate: summary.localDate,
      items: summary.items.map((item) => ({
        type: item.type,
        label: item.label,
        occurredAt: Timestamp.fromDate(item.occurredAt),
        syncDelaySec: item.syncDelaySec,
      })),
      routineStatus: summary.routineStatus,
      petState: summary.petState,
      deviceSync: summary.deviceSync,
      completedCount: summary.completedCount,
      unconfirmedCount: summary.unconfirmedCount,
      timeZone,
      updatedAt: FieldValue.serverTimestamp(),
    });

  return { items: summary.items.length, petState: summary.petState, deviceSync: summary.deviceSync };
}

function toDate(value: unknown): Date | null {
  if (value instanceof Timestamp) return value.toDate();
  if (value instanceof Date) return value;
  return null;
}
