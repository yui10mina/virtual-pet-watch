/**
 * Firestore を読んで buildDailySummary に渡し、結果を dailySummaries に書く。
 * 差分更新ではなく毎回全件から再計算するので、同じイベントを何度処理しても壊れない。
 */
import { FieldValue, Timestamp, type Firestore } from "firebase-admin/firestore";
import type { CareType } from "./domain/careType";
import type { Routine } from "./domain/routine";
import { buildDailySummary, type CareEventInput } from "./domain/summary";
import { localMinutes } from "./domain/time";
import { readElderLastSeen, readEventsOn, readRoutines, timeZoneOf } from "./readers";

export interface RecomputeResult {
  items: number;
  petState: string;
  deviceSync: string;
}

/** 呼び出し側が読み終えている値。渡すと Firestore を読み直さない（checkRoutines の読み取り削減） */
export interface SummarySource {
  timeZone: string;
  routines: Partial<Record<CareType, Routine>>;
  events: CareEventInput[];
  elderLastSeenAt: Date | null;
}

export async function recomputeDailySummary(
  db: Firestore,
  groupId: string,
  localDate: string,
  now: Date,
  source?: SummarySource,
): Promise<RecomputeResult> {
  const groupRef = db.collection("groups").doc(groupId);

  const { timeZone, routines, events, elderLastSeenAt } = source ?? (await readSource(db, groupRef, groupId, localDate));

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

async function readSource(
  db: Firestore,
  groupRef: FirebaseFirestore.DocumentReference,
  groupId: string,
  localDate: string,
): Promise<SummarySource> {
  const [groupSnap, routines, events, elderLastSeenAt] = await Promise.all([
    groupRef.get(),
    readRoutines(groupRef, groupId),
    readEventsOn(groupRef, localDate),
    readElderLastSeen(db, groupId),
  ]);
  return { timeZone: timeZoneOf(groupSnap.data()), routines, events, elderLastSeenAt };
}
