/**
 * 行動種別。Android 側の domain/CareType.java と同じ 5 種。
 * Firestore の careEvents.type / routines/{id} の値。
 *
 * medicine（おくすり）は 2026-10 に追加。本人には「ペットも元気のもとを飲む」演出で伝え、
 * 家族には他の種別と同じく「押した時刻」だけを見せる（服薬管理ではない）。
 */
export const CARE_TYPES = ["wake", "meal", "walk", "sleep", "medicine"] as const;
export type CareType = (typeof CARE_TYPES)[number];

export function isCareType(value: unknown): value is CareType {
  return typeof value === "string" && (CARE_TYPES as readonly string[]).includes(value);
}
