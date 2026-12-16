/**
 * ペットの成長ポイント（純関数）。班の決定 2026-12-16。
 *
 *   - 新しい記録 1 件で 1 点（1 時間以内の押し直しは同じドキュメントの更新なので増えない）
 *   - おはよう・おやすみは続けて押せるので、1 日にそれぞれ 2 点まで
 *   - おくすりは 0 点（点を目当てに二度飲みしたり、飲まずに押したりする理由を作らない）
 *   - 1 日 8 点まで。休んでも減らない
 *
 * 加算・減算ではなく「その日の点」を毎回数え直し、前回との差を合計に足す。
 * 同じイベントを何度処理しても合計は変わらず、「とりけす」は数え直すだけで戻る。
 * 何点で進化するかはアプリが決める（サーバーは合計だけを持つ）。
 */
import { isCareType, type CareType } from "./careType";

export const MAX_POINTS_PER_DAY = 8;

const MAX_POINTS_BY_TYPE: Record<CareType, number> = {
  wake: 2,
  sleep: 2,
  meal: MAX_POINTS_PER_DAY,
  walk: MAX_POINTS_PER_DAY,
  medicine: 0,
};

/**
 * 日ごとの点を覚えておき、数え直しを受け付ける日数。
 * careEvents は 90 日で自動削除され、その削除でも Functions が動く。
 * 必ず 90 より十分小さくし、期限切れの削除で点が減らないようにする。
 */
export const RECOUNT_DAYS = 30;

export interface Growth {
  /** これまでの合計 */
  points: number;
  /** 直近 RECOUNT_DAYS 日の点（"YYYY-MM-DD" → 点）。古い日は合計に残したまま落とす */
  days: Record<string, number>;
}

export const EMPTY_GROWTH: Growth = { points: 0, days: {} };

/** その日の記録（全件）から点を数える */
export function pointsForDay(events: readonly { type: string }[]): number {
  const counts = new Map<CareType, number>();
  for (const { type } of events) {
    if (isCareType(type)) counts.set(type, (counts.get(type) ?? 0) + 1);
  }
  let total = 0;
  for (const [type, count] of counts) total += Math.min(count, MAX_POINTS_BY_TYPE[type]);
  return Math.min(total, MAX_POINTS_PER_DAY);
}

/**
 * localDate の点を dayPoints に置き換えた成長を返す。変わらない・対象外の日なら null（書き込み不要）。
 *
 * @param today グループの timezone での今日
 */
export function applyDay(current: Growth, localDate: string, dayPoints: number, today: string): Growth | null {
  // 端末とグループの timezone のずれを見込んで、明日の日付までは受け付ける
  const age = daysBetween(localDate, today);
  if (age === null || age > RECOUNT_DAYS || age < -1) return null;

  const delta = dayPoints - (current.days[localDate] ?? 0);
  if (delta === 0) return null;

  const days: Record<string, number> = {};
  for (const [date, points] of Object.entries({ ...current.days, [localDate]: dayPoints })) {
    const a = daysBetween(date, today);
    if (a !== null && a <= RECOUNT_DAYS && points > 0) days[date] = points;
  }
  return { points: Math.max(0, current.points + delta), days };
}

/** from から to までの日数（to が後なら正）。形式が不正なら null */
function daysBetween(from: string, to: string): number | null {
  const a = dayNumber(from);
  const b = dayNumber(to);
  return a === null || b === null ? null : b - a;
}

function dayNumber(date: string): number | null {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(date)) return null;
  const ms = Date.parse(`${date}T00:00:00Z`);
  return Number.isNaN(ms) ? null : Math.round(ms / 86_400_000);
}
