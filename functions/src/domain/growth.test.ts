import { describe, expect, it } from "vitest";
import { applyDay, EMPTY_GROWTH, pointsForDay, RECOUNT_DAYS, type Growth } from "./growth";

const ev = (...types: string[]) => types.map((type) => ({ type }));
const TODAY = "2026-12-16";

describe("pointsForDay", () => {
  it("記録 1 件で 1 点", () => {
    expect(pointsForDay([])).toBe(0);
    expect(pointsForDay(ev("wake", "meal", "walk", "meal", "meal", "sleep"))).toBe(6);
  });
  it("おはよう・おやすみは続けて押しても、それぞれ 2 点まで", () => {
    expect(pointsForDay(ev("wake", "sleep", "wake", "sleep", "wake", "sleep", "wake", "sleep", "wake", "sleep"))).toBe(4);
  });
  it("おくすりは点にならない", () => {
    expect(pointsForDay(ev("medicine", "medicine", "medicine"))).toBe(0);
    expect(pointsForDay(ev("medicine", "meal"))).toBe(1);
  });
  it("1 日 8 点まで", () => {
    expect(pointsForDay(ev("meal", "meal", "meal", "meal", "walk", "walk", "walk", "walk"))).toBe(8);
    expect(pointsForDay(ev("meal", "meal", "meal", "meal", "meal", "walk", "walk", "walk", "walk", "walk", "wake"))).toBe(8);
  });
  it("知らない種別は数えない", () => {
    expect(pointsForDay(ev("snack", ""))).toBe(0);
  });
});

describe("applyDay", () => {
  it("最初の記録で 1 点になる", () => {
    expect(applyDay(EMPTY_GROWTH, TODAY, 1, TODAY)).toEqual({ points: 1, days: { [TODAY]: 1 } });
  });
  it("同じ内容を何度処理しても増えない", () => {
    const g = applyDay(EMPTY_GROWTH, TODAY, 3, TODAY)!;
    expect(applyDay(g, TODAY, 3, TODAY)).toBeNull();
  });
  it("とりけすと、その分だけ戻る", () => {
    const g: Growth = { points: 20, days: { "2026-12-15": 5, [TODAY]: 3 } };
    expect(applyDay(g, TODAY, 2, TODAY)).toEqual({ points: 19, days: { "2026-12-15": 5, [TODAY]: 2 } });
  });
  it("その日の唯一の記録をとりけしても、前の日までの点は残る", () => {
    const g: Growth = { points: 6, days: { "2026-12-15": 5, [TODAY]: 1 } };
    expect(applyDay(g, TODAY, 0, TODAY)).toEqual({ points: 5, days: { "2026-12-15": 5 } });
  });
  it("何日休んでも減らず、古い日は合計に残したまま覚えを落とす", () => {
    const g: Growth = { points: 12, days: { "2026-10-01": 5, "2026-12-01": 7 } };
    expect(applyDay(g, TODAY, 1, TODAY)).toEqual({ points: 13, days: { "2026-12-01": 7, [TODAY]: 1 } });
  });
  it("オフラインで遅れて届いた前の日の記録も数える", () => {
    expect(applyDay({ points: 4, days: { [TODAY]: 4 } }, "2026-12-13", 2, TODAY)?.points).toBe(6);
  });
  it("90 日の自動削除（期限切れの日の数え直し）では減らない", () => {
    const g: Growth = { points: 60, days: {} };
    expect(applyDay(g, "2026-09-17", 0, TODAY)).toBeNull();
    expect(applyDay(g, "2026-09-17", 3, TODAY)).toBeNull();
    expect(RECOUNT_DAYS).toBeLessThan(90);
  });
  it("境界: 30 日前は数え直し、31 日前は対象外", () => {
    expect(applyDay(EMPTY_GROWTH, "2026-11-16", 1, TODAY)?.points).toBe(1);
    expect(applyDay(EMPTY_GROWTH, "2026-11-15", 1, TODAY)).toBeNull();
  });
  it("明日までは受け付け、それより先の日付や不正な形式は無視する", () => {
    expect(applyDay(EMPTY_GROWTH, "2026-12-17", 1, TODAY)?.points).toBe(1);
    expect(applyDay(EMPTY_GROWTH, "2026-12-18", 1, TODAY)).toBeNull();
    expect(applyDay(EMPTY_GROWTH, "2026/12/16", 1, TODAY)).toBeNull();
  });
});
