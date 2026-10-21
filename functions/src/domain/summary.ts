/**
 * dailySummaries/{localDate} の内容を純関数で組み立てる。
 *
 * 家族画面はこのドキュメントだけを読む（生の careEvents は読まない）。
 * 健康状態の推測値は含めず、「何時に何をしたか」「予定に対して待ち／未確認か」
 * 「端末と連絡が取れているか」だけを載せる（architecture-v2.md §5, §9）。
 * routineStatus は枠（slotKey）ごと: { wake: "done", meal: "done", meal_1: "waiting", ... }
 */
import { CARE_TYPES, isCareType, type CareType } from "./careType";
import {
  evaluateRoutine,
  parseSlotKey,
  parseTimeToMinutes,
  recordedType,
  type Routine,
  type RoutineStatus,
} from "./routine";

/** careEvents の 1 件（Firestore から読んだ後、Date に変換済み） */
export interface CareEventInput {
  type: string;
  /** 枠の識別子（"meal_1" など）。無ければ type と同じ（旧形式） */
  routineId?: string;
  label?: string;
  occurredAt: Date | null;
  createdAt: Date | null;
}

export interface SummaryItem {
  type: CareType;
  routineId: string;
  label: string;
  occurredAt: Date;
  /** サーバー到着が端末操作よりどれだけ遅れたか（秒）。10 分以上なら「あとから届いた」表示に使う */
  syncDelaySec: number | null;
}

export type PetState = "hungry" | "normal" | "sleeping";
export type DeviceSync = "synced" | "unknown";

export interface DailySummary {
  localDate: string;
  items: SummaryItem[];
  /** 枠ごとの状態（キーは slotKey） */
  routineStatus: Record<string, RoutineStatus>;
  petState: PetState;
  deviceSync: DeviceSync;
  completedCount: number;
  unconfirmedCount: number;
}

/** 既定値（Android 側 RoutineSchedule.defaultFor と同じ）。おくすりは家族が設定するまで判定しない */
export const DEFAULT_ROUTINES: Record<CareType, Routine> = {
  wake: { type: "wake", slots: [{ expectedTime: "07:30", graceMinutes: 90, enabled: true, promptEnabled: true }] },
  // ごはんは朝・昼・晩の 3 枠が既定（家族が設定しなくても 1 日 3 回記録できる）。確認のお知らせは朝だけ
  meal: {
    type: "meal",
    slots: [
      { expectedTime: "08:00", graceMinutes: 120, enabled: true, promptEnabled: true },
      { expectedTime: "12:00", graceMinutes: 120, enabled: false, promptEnabled: true },
      { expectedTime: "18:00", graceMinutes: 120, enabled: false, promptEnabled: true },
    ],
  },
  walk: { type: "walk", slots: [{ expectedTime: "15:00", graceMinutes: 180, enabled: true, promptEnabled: true }] },
  sleep: { type: "sleep", slots: [{ expectedTime: "21:30", graceMinutes: 0, enabled: false, promptEnabled: false }] },
  medicine: { type: "medicine", slots: [{ expectedTime: "08:30", graceMinutes: 120, enabled: false, promptEnabled: false }] },
};

/** 端末と連絡が取れていないとみなす閾値（案: 6 時間） */
export const UNREACHABLE_AFTER_MS = 6 * 60 * 60 * 1000;

/** 「あとから届いた」とみなす同期遅延（10 分） */
export const LATE_SYNC_AFTER_SEC = 10 * 60;

export interface BuildInput {
  localDate: string;
  events: CareEventInput[];
  /** グループの routines（無い種別は既定値で補う） */
  routines: Partial<Record<CareType, Routine>>;
  /** その日の現在時刻（0 時からの分、グループの timezone） */
  nowMinutes: number;
  /** 高齢者端末の最終ハートビート。無ければ null */
  elderLastSeenAt: Date | null;
  now: Date;
}

export function buildDailySummary(input: BuildInput): DailySummary {
  const items = normalizeEvents(input.events);
  const recorded = new Set<string>(items.map((item) => item.routineId));

  const routineStatus: Record<string, RoutineStatus> = {};
  let completedCount = 0;
  let unconfirmedCount = 0;
  for (const type of CARE_TYPES) {
    const routine = input.routines[type] ?? DEFAULT_ROUTINES[type];
    for (const evaluation of evaluateRoutine(routine, input.nowMinutes, recorded)) {
      routineStatus[evaluation.slotKey] = evaluation.status;
      if (evaluation.status === "done") completedCount += 1;
      if (evaluation.status === "unconfirmed") unconfirmedCount += 1;
    }
  }

  return {
    localDate: input.localDate,
    items,
    routineStatus,
    petState: petStateOf(input.nowMinutes, recorded, input.routines, isAsleep(items)),
    deviceSync: deviceSyncOf(input.elderLastSeenAt, input.now),
    completedCount,
    unconfirmedCount,
  };
}

/**
 * Android 側 PetStateCalculator と同じ規則（朝の起床待ちは画面だけの表現なので含めない）。
 * 空腹は「直近の過ぎたごはんの枠が未記録」（朝を飛ばして昼を記録すれば平常）。
 *
 * @param asleep いま寝ているか（今日最後に押した起床／就寝が「おやすみ」）。省略時は「おやすみの記録があれば寝ている」。
 *               本人画面と同じ規則（昼寝: おやすみで寝て、次のおはようで起きる）
 */
export function petStateOf(
  nowMinutes: number,
  recorded: ReadonlySet<string>,
  routines: Partial<Record<CareType, Routine>>,
  asleep: boolean = recordedType(recorded, "sleep"),
): PetState {
  if (asleep) return "sleeping";
  const wakeAt = parseTimeToMinutes((routines.wake ?? DEFAULT_ROUTINES.wake).slots[0].expectedTime) ?? 0;
  if (!recordedType(recorded, "wake") && nowMinutes < wakeAt) return "sleeping";
  // 空腹は「いま一番近い過ぎたごはんの枠」だけで決める（過去の枠を飛ばしても次を食べれば満腹）。
  // 本人端末の判定（PetStateCalculator）と、ボタンがどの枠に記録するか（Routines.targetSlot）と同じ規則
  const meal = routines.meal ?? DEFAULT_ROUTINES.meal;
  let latestDue: { minutes: number; key: string } | null = null;
  for (const [index, slot] of meal.slots.entries()) {
    const mealAt = parseTimeToMinutes(slot.expectedTime);
    if (mealAt === null || nowMinutes < mealAt) continue;
    if (latestDue === null || mealAt >= latestDue.minutes) {
      latestDue = { minutes: mealAt, key: index === 0 ? "meal" : `meal_${index}` };
    }
  }
  if (latestDue !== null && !recorded.has(latestDue.key)) return "hungry";
  return "normal";
}

/** 今日最後に記録した起床／就寝が「おやすみ」か（昼寝も同じ扱い）。items は時刻順 */
export function isAsleep(items: readonly SummaryItem[]): boolean {
  let asleep = false;
  for (const item of items) {
    if (item.type === "sleep") asleep = true;
    else if (item.type === "wake") asleep = false;
  }
  return asleep;
}

export function deviceSyncOf(lastSeenAt: Date | null, now: Date): DeviceSync {
  if (!lastSeenAt) return "unknown";
  return now.getTime() - lastSeenAt.getTime() > UNREACHABLE_AFTER_MS ? "unknown" : "synced";
}

function normalizeEvents(events: CareEventInput[]): SummaryItem[] {
  const items: SummaryItem[] = [];
  for (const event of events) {
    if (!isCareType(event.type) || !event.occurredAt) continue;
    const parsedKey = event.routineId ? parseSlotKey(event.routineId) : null;
    const routineId = parsedKey && parsedKey.type === event.type ? event.routineId! : event.type;
    const delay =
      event.createdAt === null
        ? null
        : Math.max(0, Math.round((event.createdAt.getTime() - event.occurredAt.getTime()) / 1000));
    items.push({
      type: event.type,
      routineId,
      label: event.label ?? event.type,
      occurredAt: event.occurredAt,
      syncDelaySec: delay,
    });
  }
  items.sort((a, b) => a.occurredAt.getTime() - b.occurredAt.getTime());
  return items;
}
