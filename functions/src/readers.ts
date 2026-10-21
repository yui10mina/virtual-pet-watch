/**
 * Firestore の読み取りを 1 か所にまとめる（summaryWriter と routineChecker で共用）。
 */
import { Timestamp, type DocumentReference, type Firestore } from "firebase-admin/firestore";
import { logger } from "firebase-functions";
import { isCareType, type CareType } from "./domain/careType";
import { MAX_SLOTS, parseTimeToMinutes, type Routine, type RoutineSlot } from "./domain/routine";
import type { CareEventInput } from "./domain/summary";
import { DEFAULT_TIME_ZONE, isValidTimeZone } from "./domain/time";

export function toDate(value: unknown): Date | null {
  if (value instanceof Timestamp) return value.toDate();
  if (value instanceof Date) return value;
  return null;
}

export function timeZoneOf(groupData: FirebaseFirestore.DocumentData | undefined): string {
  const tz = groupData?.timezone;
  return isValidTimeZone(tz) ? tz : DEFAULT_TIME_ZONE;
}

/**
 * routines/{type}。`slots` 配列があればそれを、無ければ直下の expectedTime などを先頭の枠として読む。
 * 不正な枠は捨て、1 件も残らなければ既定値に戻す（1 件で全体を止めない）。
 */
export async function readRoutines(
  groupRef: DocumentReference,
  groupId: string,
): Promise<Partial<Record<CareType, Routine>>> {
  const snap = await groupRef.collection("routines").get();
  const routines: Partial<Record<CareType, Routine>> = {};
  for (const doc of snap.docs) {
    const type = doc.id;
    if (!isCareType(type)) continue;
    const data = doc.data();
    const raw: unknown[] = Array.isArray(data.slots) && data.slots.length > 0 ? data.slots : [data];
    const slots: RoutineSlot[] = [];
    let valid = 0;
    for (const item of raw.slice(0, MAX_SLOTS)) {
      const slot = toSlot(item);
      if (slot) {
        slots.push(slot);
        valid += 1;
      } else {
        // 位置を保ったまま無効にする（飛ばすと後ろの枠の識別子がずれ、本人の記録と食い違う）
        logger.warn("invalid routine slot; disabled in place", { groupId, type, slot: item });
        slots.push({ expectedTime: "00:00", graceMinutes: 0, enabled: false, promptEnabled: false });
      }
    }
    if (valid === 0) continue;
    routines[type] = { type, slots };
  }
  return routines;
}

function toSlot(value: unknown): RoutineSlot | null {
  if (!value || typeof value !== "object") return null;
  const data = value as Record<string, unknown>;
  if (typeof data.expectedTime !== "string" || parseTimeToMinutes(data.expectedTime) === null) return null;
  return {
    expectedTime: data.expectedTime,
    graceMinutes: typeof data.graceMinutes === "number" ? data.graceMinutes : 0,
    enabled: data.enabled !== false,
    promptEnabled: data.promptEnabled !== false,
  };
}

export async function readEventsOn(groupRef: DocumentReference, localDate: string): Promise<CareEventInput[]> {
  const snap = await groupRef.collection("careEvents").where("localDate", "==", localDate).get();
  return snap.docs.map((doc) => {
    const data = doc.data();
    return {
      type: String(data.type ?? ""),
      routineId: typeof data.routineId === "string" ? data.routineId : undefined,
      label: typeof data.label === "string" ? data.label : undefined,
      occurredAt: toDate(data.occurredAt),
      createdAt: toDate(data.createdAt),
    };
  });
}

/** 高齢者端末の最新ハートビート。無ければ null */
export async function readElderLastSeen(db: Firestore, groupId: string): Promise<Date | null> {
  const snap = await db.collection("devices")
    .where("groupId", "==", groupId)
    .where("role", "==", "elder")
    .get();
  let latest: Date | null = null;
  for (const doc of snap.docs) {
    const seen = toDate(doc.get("lastSeenAt"));
    if (seen && (!latest || seen > latest)) latest = seen;
  }
  return latest;
}

export interface FamilyToken {
  deviceRef: DocumentReference;
  token: string;
}

/** 家族端末の FCM トークン */
export async function readFamilyTokens(db: Firestore, groupId: string): Promise<FamilyToken[]> {
  const snap = await db.collection("devices")
    .where("groupId", "==", groupId)
    .where("role", "==", "family")
    .get();
  const tokens: FamilyToken[] = [];
  for (const doc of snap.docs) {
    const token = doc.get("fcmToken");
    if (typeof token === "string" && token.length > 0) {
      tokens.push({ deviceRef: doc.ref, token });
    }
  }
  return tokens;
}
