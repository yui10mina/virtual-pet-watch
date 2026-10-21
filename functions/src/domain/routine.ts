/**
 * 生活リズムの確認判定（純関数）。
 *
 * 1 つの種別に複数の予定（枠 = slot）を持てる（例: ごはん 8:00 / 12:00 / 18:00）。
 * 枠は routines/{type}.slots の配列で、先頭の枠だけは旧形式（expectedTime などの直下フィールド）でも読める。
 * 枠の識別子（slotKey）は先頭が type そのもの（"meal"）、2 つ目以降が "meal_1", "meal_2"…。
 * careEvents.routineId・dailySummaries.routineStatus のキー・notifications の dedupeKey に使う。
 *
 * Android 側の RoutineSchedule と同じ規則:
 *   期限 = 予定時刻 + 許容遅延。期限を過ぎて記録が無ければ unconfirmed。
 * Firestore や時刻の取得はここでは行わず、呼び出し側（checkRoutines）が渡す。
 */
import { isCareType, type CareType } from "./careType";

export interface RoutineSlot {
  /** "07:30" 形式（グループの timezone で解釈） */
  expectedTime: string;
  graceMinutes: number;
  /** 家族への確認通知を出すか */
  enabled: boolean;
  /** 本人端末のおねがい通知を出すか（サーバーでは使わない。読み書きの往復のため保持） */
  promptEnabled?: boolean;
}

export interface Routine {
  type: CareType;
  /** 1〜5 件。時刻順 */
  slots: RoutineSlot[];
}

export type RoutineStatus = "done" | "waiting" | "unconfirmed" | "disabled";

export interface RoutineEvaluation {
  type: CareType;
  /** 枠の識別子（"meal", "meal_1" …） */
  slotKey: string;
  index: number;
  status: RoutineStatus;
  expectedMinutes: number;
  /** その日の期限（分単位の壁時計、0〜1439 + grace） */
  deadlineMinutes: number;
}

export const MIN_GRACE_MINUTES = 0;
export const MAX_GRACE_MINUTES = 240;
export const MAX_SLOTS = 5;

// 枠の添字は保存時の並び。アプリ（RoutineSettingsActivity）は時刻順に並べて保存する。
// 家族が当日に枠を並べ替え・削除すると、その日の記録（routineId）と枠の対応が入れ替わりうる（許容。architecture-v2 §5）

/** "HH:mm" → 0 時からの分。形式不正なら null。 */
export function parseTimeToMinutes(text: string): number | null {
  const match = /^([01]\d|2[0-3]):([0-5]\d)$/.exec(text.trim());
  if (!match) return null;
  return Number(match[1]) * 60 + Number(match[2]);
}

/** 枠の識別子。先頭の枠は type そのもの（旧形式のデータと同じ値になる） */
export function slotKey(type: CareType, index: number): string {
  return index === 0 ? type : `${type}_${index}`;
}

/** "meal_2" → { type: "meal", index: 2 }、"meal" → index 0。不正なら null */
export function parseSlotKey(key: string): { type: CareType; index: number } | null {
  const match = /^([a-z]+)(?:_([1-9]\d*))?$/.exec(key);
  if (!match || !isCareType(match[1])) return null;
  return { type: match[1], index: match[2] === undefined ? 0 : Number(match[2]) };
}

/** その種別のどれかの枠が記録済みか */
export function recordedType(recorded: ReadonlySet<string>, type: CareType): boolean {
  for (const key of recorded) {
    const parsed = parseSlotKey(key);
    if (parsed && parsed.type === type) return true;
  }
  return false;
}

/**
 * 1 つの枠を判定する。
 * @param nowMinutes その日の現在時刻（0 時からの分、グループの timezone）
 * @param recorded その日に記録済みの枠の識別子（careEvents.routineId）
 */
export function evaluateSlot(
  type: CareType,
  index: number,
  slot: RoutineSlot,
  nowMinutes: number,
  recorded: ReadonlySet<string>,
): RoutineEvaluation {
  const expected = parseTimeToMinutes(slot.expectedTime);
  if (expected === null) {
    throw new Error(`expectedTime が不正です: ${slot.expectedTime}`);
  }
  const grace = Math.min(MAX_GRACE_MINUTES, Math.max(MIN_GRACE_MINUTES, slot.graceMinutes));
  const deadlineMinutes = expected + grace;
  const key = slotKey(type, index);
  const base = { type, slotKey: key, index, expectedMinutes: expected, deadlineMinutes };

  if (!slot.enabled) {
    return { ...base, status: "disabled" };
  }
  if (recorded.has(key)) {
    return { ...base, status: "done" };
  }
  // 期限ちょうどはまだ待ち（Android 側の isOverdue と同じ境界）
  if (nowMinutes > deadlineMinutes) {
    return { ...base, status: "unconfirmed" };
  }
  return { ...base, status: "waiting" };
}

/** 種別の全枠を判定する（枠の順） */
export function evaluateRoutine(
  routine: Routine,
  nowMinutes: number,
  recorded: ReadonlySet<string>,
): RoutineEvaluation[] {
  return routine.slots.map((slot, index) => evaluateSlot(routine.type, index, slot, nowMinutes, recorded));
}

/**
 * 通知を送ってよい時間帯（08:00〜21:00）。夜間に家族を起こさない。
 *
 * 半開区間 [08:00, 21:00)。21:00 ちょうどは送らない。
 * 期限判定（evaluateSlot）は「期限ちょうどはまだ待ち」で境界の向きが逆なので混同しないこと。
 * Android 側 RoutineSchedule.parseTime と同様、時刻文字列は前後の空白を許容する。
 */
export const NOTIFY_WINDOW = { startMinutes: 8 * 60, endMinutes: 21 * 60 } as const;

export function isWithinNotifyWindow(nowMinutes: number): boolean {
  return nowMinutes >= NOTIFY_WINDOW.startMinutes && nowMinutes < NOTIFY_WINDOW.endMinutes;
}

/** notifications/{dedupeKey}。同じ日・同じ枠・同じ種類の通知は 1 回だけ。 */
export function dedupeKey(
  localDate: string,
  routineId: string,
  kind: "routine_unconfirmed" | "sync_unconfirmed",
): string {
  return `${localDate}_${routineId}_${kind}`;
}
