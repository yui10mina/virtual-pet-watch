/**
 * dailySummaries/{localDate} の内容を純関数で組み立てる。
 *
 * 家族画面はこのドキュメントだけを読む（生の careEvents は読まない）。
 * 健康状態の推測値は含めず、「何時に何をしたか」「予定に対して待ち／未確認か」
 * 「端末と連絡が取れているか」だけを載せる（architecture-v2.md §5, §9）。
 */
import { CARE_TYPES, isCareType, type CareType } from "./careType";
import { evaluateRoutine, type Routine, type RoutineStatus } from "./routine";

/** careEvents の 1 件（Firestore から読んだ後、Date に変換済み） */
export interface CareEventInput {
  type: string;
  label?: string;
  occurredAt: Date | null;
  createdAt: Date | null;
}

export interface SummaryItem {
  type: CareType;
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
  routineStatus: Record<CareType, RoutineStatus>;
  petState: PetState;
  deviceSync: DeviceSync;
  completedCount: number;
  unconfirmedCount: number;
}

/** 決定待ちの既定値案（Android 側 RoutineSchedule.defaultFor と同じ） */
export const DEFAULT_ROUTINES: Record<CareType, Routine> = {
  wake: { type: "wake", expectedTime: "07:30", graceMinutes: 90, enabled: true },
  meal: { type: "meal", expectedTime: "08:00", graceMinutes: 120, enabled: true },
  walk: { type: "walk", expectedTime: "15:00", graceMinutes: 180, enabled: true },
  sleep: { type: "sleep", expectedTime: "21:30", graceMinutes: 0, enabled: false },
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
  const recorded = new Set<CareType>(items.map((item) => item.type));

  const routineStatus = {} as Record<CareType, RoutineStatus>;
  let completedCount = 0;
  let unconfirmedCount = 0;
  for (const type of CARE_TYPES) {
    const routine = input.routines[type] ?? DEFAULT_ROUTINES[type];
    const status = evaluateRoutine(routine, input.nowMinutes, recorded).status;
    routineStatus[type] = status;
    if (status === "done") completedCount += 1;
    if (status === "unconfirmed") unconfirmedCount += 1;
  }

  return {
    localDate: input.localDate,
    items,
    routineStatus,
    petState: petStateOf(input.nowMinutes, recorded, input.routines),
    deviceSync: deviceSyncOf(input.elderLastSeenAt, input.now),
    completedCount,
    unconfirmedCount,
  };
}

/** Android 側 PetStateCalculator と同じ規則 */
export function petStateOf(
  nowMinutes: number,
  recorded: ReadonlySet<CareType>,
  routines: Partial<Record<CareType, Routine>>,
): PetState {
  if (recorded.has("sleep")) return "sleeping";
  const wakeAt = minutesOf((routines.wake ?? DEFAULT_ROUTINES.wake).expectedTime);
  if (!recorded.has("wake") && nowMinutes < wakeAt) return "sleeping";
  const mealAt = minutesOf((routines.meal ?? DEFAULT_ROUTINES.meal).expectedTime);
  if (!recorded.has("meal") && nowMinutes >= mealAt) return "hungry";
  return "normal";
}

export function deviceSyncOf(lastSeenAt: Date | null, now: Date): DeviceSync {
  if (!lastSeenAt) return "unknown";
  return now.getTime() - lastSeenAt.getTime() > UNREACHABLE_AFTER_MS ? "unknown" : "synced";
}

function normalizeEvents(events: CareEventInput[]): SummaryItem[] {
  const items: SummaryItem[] = [];
  for (const event of events) {
    if (!isCareType(event.type) || !event.occurredAt) continue;
    const delay =
      event.createdAt === null
        ? null
        : Math.max(0, Math.round((event.createdAt.getTime() - event.occurredAt.getTime()) / 1000));
    items.push({
      type: event.type,
      label: event.label ?? event.type,
      occurredAt: event.occurredAt,
      syncDelaySec: delay,
    });
  }
  items.sort((a, b) => a.occurredAt.getTime() - b.occurredAt.getTime());
  return items;
}

function minutesOf(text: string): number {
  const [h, m] = text.split(":").map(Number);
  return h * 60 + m;
}
