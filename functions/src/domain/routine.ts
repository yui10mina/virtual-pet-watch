/**
 * 生活リズムの確認判定（純関数）。
 *
 * Android 側の RoutineSchedule と同じ規則:
 *   期限 = 予定時刻 + 許容遅延。期限を過ぎて記録が無ければ unconfirmed。
 * Firestore や時刻の取得はここでは行わず、呼び出し側（checkRoutines）が渡す。
 */
import type { CareType } from "./careType";

export interface Routine {
  type: CareType;
  /** "07:30" 形式（グループの timezone で解釈） */
  expectedTime: string;
  graceMinutes: number;
  enabled: boolean;
}

export type RoutineStatus = "done" | "waiting" | "unconfirmed" | "disabled";

export interface RoutineEvaluation {
  type: CareType;
  status: RoutineStatus;
  /** その日の期限（分単位の壁時計、0〜1439 + grace） */
  deadlineMinutes: number;
}

export const MIN_GRACE_MINUTES = 0;
export const MAX_GRACE_MINUTES = 240;

/** "HH:mm" → 0 時からの分。形式不正なら null。 */
export function parseTimeToMinutes(text: string): number | null {
  const match = /^([01]\d|2[0-3]):([0-5]\d)$/.exec(text.trim());
  if (!match) return null;
  return Number(match[1]) * 60 + Number(match[2]);
}

/**
 * 1 件の生活リズムを判定する。
 * @param nowMinutes その日の現在時刻（0 時からの分、グループの timezone）
 * @param recordedTypes その日に記録済みの種別
 */
export function evaluateRoutine(
  routine: Routine,
  nowMinutes: number,
  recordedTypes: ReadonlySet<CareType>,
): RoutineEvaluation {
  const expected = parseTimeToMinutes(routine.expectedTime);
  if (expected === null) {
    throw new Error(`expectedTime が不正です: ${routine.expectedTime}`);
  }
  const grace = Math.min(MAX_GRACE_MINUTES, Math.max(MIN_GRACE_MINUTES, routine.graceMinutes));
  const deadlineMinutes = expected + grace;

  if (!routine.enabled) {
    return { type: routine.type, status: "disabled", deadlineMinutes };
  }
  if (recordedTypes.has(routine.type)) {
    return { type: routine.type, status: "done", deadlineMinutes };
  }
  // 期限ちょうどはまだ待ち（Android 側の isOverdue と同じ境界）
  if (nowMinutes > deadlineMinutes) {
    return { type: routine.type, status: "unconfirmed", deadlineMinutes };
  }
  return { type: routine.type, status: "waiting", deadlineMinutes };
}

/**
 * 通知を送ってよい時間帯（08:00〜21:00）。夜間に家族を起こさない。
 *
 * 半開区間 [08:00, 21:00)。21:00 ちょうどは送らない。
 * 期限判定（evaluateRoutine）は「期限ちょうどはまだ待ち」で境界の向きが逆なので混同しないこと。
 * Android 側 RoutineSchedule.parseTime と同様、時刻文字列は前後の空白を許容する。
 */
export const NOTIFY_WINDOW = { startMinutes: 8 * 60, endMinutes: 21 * 60 } as const;

export function isWithinNotifyWindow(nowMinutes: number): boolean {
  return nowMinutes >= NOTIFY_WINDOW.startMinutes && nowMinutes < NOTIFY_WINDOW.endMinutes;
}

/** notifications/{dedupeKey}。同じ日・同じ予定・同じ種類の通知は 1 回だけ。 */
export function dedupeKey(
  localDate: string,
  routineId: string,
  kind: "routine_unconfirmed" | "sync_unconfirmed",
): string {
  return `${localDate}_${routineId}_${kind}`;
}
