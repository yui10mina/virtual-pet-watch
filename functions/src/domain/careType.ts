/**
 * 行動種別。Android 側の domain/CareType.java と同じ 4 種。
 * Firestore の careEvents.type / routines/{id} の値。
 */
export const CARE_TYPES = ["wake", "meal", "walk", "sleep"] as const;
export type CareType = (typeof CARE_TYPES)[number];

export function isCareType(value: unknown): value is CareType {
  return typeof value === "string" && (CARE_TYPES as readonly string[]).includes(value);
}
