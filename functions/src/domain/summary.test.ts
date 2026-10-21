import { describe, expect, it } from "vitest";
import { buildDailySummary, deviceSyncOf, isAsleep, petStateOf, type CareEventInput } from "./summary";

const now = new Date("2026-09-04T03:00:00Z"); // 12:00 JST
const at = (iso: string) => new Date(iso);

function event(type: string, occurred: string, created = occurred, label?: string, routineId?: string): CareEventInput {
  return { type, routineId, label, occurredAt: at(occurred), createdAt: at(created) };
}

describe("buildDailySummary", () => {
  it("lists items in time order with labels and sync delay", () => {
    const summary = buildDailySummary({
      localDate: "2026-09-04",
      events: [
        event("meal", "2026-09-03T23:10:00Z", "2026-09-03T23:10:05Z", "ごはん"),
        event("wake", "2026-09-03T22:45:00Z", "2026-09-03T23:00:00Z", "起床"),
      ],
      routines: {},
      nowMinutes: 12 * 60,
      elderLastSeenAt: now,
      now,
    });
    expect(summary.items.map((i) => i.type)).toEqual(["wake", "meal"]);
    expect(summary.items[0].label).toBe("起床");
    expect(summary.items[0].routineId).toBe("wake");
    expect(summary.items[0].syncDelaySec).toBe(15 * 60);
    expect(summary.items[1].syncDelaySec).toBe(5);
  });

  it("evaluates routine status against defaults and counts", () => {
    const summary = buildDailySummary({
      localDate: "2026-09-04",
      events: [event("wake", "2026-09-03T22:45:00Z")],
      routines: {},
      nowMinutes: 12 * 60, // meal deadline 10:00 passed, walk not yet
      elderLastSeenAt: now,
      now,
    });
    expect(summary.routineStatus).toEqual({
      wake: "done",
      meal: "unconfirmed",
      meal_1: "disabled",
      meal_2: "disabled",
      walk: "waiting",
      sleep: "disabled",
      medicine: "disabled",
    });
    expect(summary.completedCount).toBe(1);
    expect(summary.unconfirmedCount).toBe(1);
    expect(summary.petState).toBe("hungry");
  });

  it("uses group routines when present, with one status per slot", () => {
    const summary = buildDailySummary({
      localDate: "2026-09-04",
      events: [event("meal", "2026-09-03T23:05:00Z", undefined, "ごはん", "meal")],
      routines: {
        meal: {
          type: "meal",
          slots: [
            { expectedTime: "08:00", graceMinutes: 60, enabled: true },
            { expectedTime: "13:00", graceMinutes: 60, enabled: true },
          ],
        },
      },
      nowMinutes: 12 * 60,
      elderLastSeenAt: now,
      now,
    });
    expect(summary.routineStatus.meal).toBe("done");
    expect(summary.routineStatus.meal_1).toBe("waiting");
    expect(summary.petState).toBe("normal");
  });

  it("treats a legacy event without routineId, or with a mismatched one, as the first slot", () => {
    const summary = buildDailySummary({
      localDate: "2026-09-04",
      events: [
        event("walk", "2026-09-04T00:00:00Z"),
        event("meal", "2026-09-03T23:05:00Z", undefined, undefined, "walk_1"),
      ],
      routines: {},
      nowMinutes: 12 * 60,
      elderLastSeenAt: now,
      now,
    });
    expect(summary.items.map((i) => i.routineId)).toEqual(["meal", "walk"]);
  });

  it("ignores unknown types and events without occurredAt", () => {
    const summary = buildDailySummary({
      localDate: "2026-09-04",
      events: [
        { type: "snack", occurredAt: now, createdAt: now },
        { type: "meal", occurredAt: null, createdAt: now },
      ],
      routines: {},
      nowMinutes: 12 * 60,
      elderLastSeenAt: now,
      now,
    });
    expect(summary.items).toEqual([]);
  });

  it("marks device unknown when heartbeat is stale or missing", () => {
    expect(deviceSyncOf(null, now)).toBe("unknown");
    expect(deviceSyncOf(new Date(now.getTime() - 6 * 3600 * 1000), now)).toBe("synced");
    expect(deviceSyncOf(new Date(now.getTime() - 6 * 3600 * 1000 - 1), now)).toBe("unknown");
  });
});

describe("petStateOf", () => {
  const none = new Set<string>();
  const threeMeals = {
    meal: {
      type: "meal" as const,
      slots: [
        { expectedTime: "08:00", graceMinutes: 60, enabled: true },
        { expectedTime: "12:00", graceMinutes: 60, enabled: true },
        { expectedTime: "18:00", graceMinutes: 60, enabled: true },
      ],
    },
  };
  it("sleeping before wake time", () => {
    expect(petStateOf(6 * 60, none, {})).toBe("sleeping");
  });
  it("normal when woke early", () => {
    expect(petStateOf(6 * 60, new Set(["wake"]), {})).toBe("normal");
  });
  it("hungry after meal time without meal", () => {
    expect(petStateOf(9 * 60, none, {})).toBe("hungry");
  });
  it("hungry again when a later meal slot is due and unrecorded", () => {
    expect(petStateOf(11 * 60, new Set(["wake", "meal"]), threeMeals)).toBe("normal");
    expect(petStateOf(12 * 60, new Set(["wake", "meal"]), threeMeals)).toBe("hungry");
    expect(petStateOf(12 * 60, new Set(["wake", "meal", "meal_1"]), threeMeals)).toBe("normal");
  });
  it("only the latest due meal slot matters (a skipped earlier slot does not keep the pet hungry)", () => {
    expect(petStateOf(13 * 60, new Set(["wake", "meal_1"]), threeMeals)).toBe("normal");
    expect(petStateOf(7 * 60, new Set(["wake"]), threeMeals)).toBe("normal");
    expect(petStateOf(18 * 60, new Set(["wake", "meal", "meal_1"]), threeMeals)).toBe("hungry");
  });
  it("sleeping once sleep recorded", () => {
    expect(petStateOf(10 * 60, new Set(["sleep"]), {})).toBe("sleeping");
  });
  it("wakes again after a nap when the latest wake/sleep record is a wake", () => {
    // 既定のごはんは 3 枠なので、昼（meal_1）も記録済みにしておく
    expect(petStateOf(14 * 60 + 30, new Set(["wake", "meal", "meal_1", "sleep", "wake_1"]), {}, false)).toBe("normal");
    expect(petStateOf(13 * 60, new Set(["wake", "meal", "sleep"]), {}, true)).toBe("sleeping");
  });
});

describe("isAsleep", () => {
  const item = (type: string, minutes: number) => ({
    type,
    routineId: type,
    occurredAt: new Date(Date.UTC(2026, 8, 4, 0, minutes)),
    createdAt: null,
    syncDelaySec: null,
  });
  it("follows the latest wake/sleep record (nap)", () => {
    expect(isAsleep([])).toBe(false);
    expect(isAsleep([item("wake", 0), item("sleep", 240)])).toBe(true);
    expect(isAsleep([item("wake", 0), item("sleep", 240), item("wake_1", 330)].map((i) => ({ ...i, type: i.type.replace(/_\d$/, "") })))).toBe(false);
  });
});
