/**
 * Firestore を読んで buildDailySummary に渡し、結果を dailySummaries に書く。
 * 差分更新ではなく毎回全件から再計算するので、同じイベントを何度処理しても壊れない。
 */
import { FieldValue, Timestamp, type DocumentReference, type Firestore } from "firebase-admin/firestore";
import { logger } from "firebase-functions";
import type { CareType } from "./domain/careType";
import type { Routine } from "./domain/routine";
import { pickResolvable, type StoredNotification } from "./domain/notify";
import { buildDailySummary, type CareEventInput } from "./domain/summary";
import { localMinutes } from "./domain/time";
import { readElderLastSeen, readEventsOn, readRoutines, timeZoneOf } from "./readers";

export interface RecomputeResult {
  items: number;
  petState: string;
  deviceSync: string;
  /** F-08: この更新で resolved にした通知の数 */
  resolved: number;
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
        routineId: item.routineId,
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

  // F-08: 通知後に記録が届いた／端末と連絡が取れたら、その日の通知を resolved にする
  const resolved = await resolveNotifications(groupRef, localDate, summary.routineStatus, summary.deviceSync);

  return { items: summary.items.length, petState: summary.petState, deviceSync: summary.deviceSync, resolved };
}

async function resolveNotifications(
  groupRef: DocumentReference,
  localDate: string,
  routineStatus: Partial<Record<string, string>>,
  deviceSync: string,
): Promise<number> {
  // 等価条件のみ（== と in）なので複合インデックスは不要。要約更新のたびに 1 クエリ増える
  // （通知が無い日は空結果 = 読取 1 件分）。15 分 × グループ数でも無料枠に対して十分小さい
  const snap = await groupRef.collection("notifications")
    .where("localDate", "==", localDate)
    .where("state", "in", ["sent", "failed"])
    .get();
  if (snap.empty) return 0;
  const stored: StoredNotification[] = snap.docs.map((d) => ({
    id: d.id,
    kind: d.get("kind"),
    routineId: String(d.get("routineId") ?? ""),
    state: d.get("state"),
  }));
  const ids = pickResolvable(stored, routineStatus, deviceSync);
  if (ids.length === 0) return 0;
  const batch = groupRef.firestore.batch();
  for (const id of ids) {
    batch.update(groupRef.collection("notifications").doc(id), {
      state: "resolved",
      resolvedAt: FieldValue.serverTimestamp(),
    });
  }
  await batch.commit();
  logger.info("notifications resolved", { groupId: groupRef.id, localDate, ids });
  return ids.length;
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
