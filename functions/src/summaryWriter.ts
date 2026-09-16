/**
 * Firestore を読んで buildDailySummary に渡し、結果を dailySummaries に書く。
 * 差分更新ではなく毎回全件から再計算するので、同じイベントを何度処理しても壊れない。
 */
import { FieldValue, Timestamp, type Firestore } from "firebase-admin/firestore";
import { buildDailySummary } from "./domain/summary";
import { localMinutes } from "./domain/time";
import { readElderLastSeen, readEventsOn, readRoutines, timeZoneOf } from "./readers";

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

  const [groupSnap, routines, events, elderLastSeenAt] = await Promise.all([
    groupRef.get(),
    readRoutines(groupRef, groupId),
    readEventsOn(groupRef, localDate),
    readElderLastSeen(db, groupId),
  ]);
  const timeZone = timeZoneOf(groupSnap.data());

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
