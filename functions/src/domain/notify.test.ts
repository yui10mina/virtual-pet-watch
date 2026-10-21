import { describe, expect, it } from "vitest";
import { pickResolvable, planNotifications, ROUTINE_MESSAGES, SYNC_MESSAGE } from "./notify";

const now = new Date("2026-09-16T03:00:00Z"); // 12:00 JST
const base = {
  localDate: "2026-09-16",
  routines: {},
  recorded: new Set<string>(),
  now,
  elderLastSeenAt: now,
};

describe("planNotifications", () => {
  it("plans one routine_unconfirmed per overdue slot, with stable dedupe keys", () => {
    // 12:00: wake (07:30+90 → 09:00) and meal (08:00+120 → 10:00) are overdue, walk is not
    const planned = planNotifications({ ...base, nowMinutes: 12 * 60 });
    expect(planned.map((p) => p.dedupeKey)).toEqual([
      "2026-09-16_wake_routine_unconfirmed",
      "2026-09-16_meal_routine_unconfirmed",
    ]);
    expect(planned[0].message).toBe(ROUTINE_MESSAGES.wake);
  });

  it("skips slots that were recorded", () => {
    const planned = planNotifications({ ...base, nowMinutes: 12 * 60, recorded: new Set(["wake", "meal"]) });
    expect(planned).toEqual([]);
  });

  it("plans per slot when a type has several times", () => {
    const planned = planNotifications({
      ...base,
      nowMinutes: 14 * 60,
      recorded: new Set(["wake", "meal", "walk"]),
      routines: {
        meal: {
          type: "meal",
          slots: [
            { expectedTime: "08:00", graceMinutes: 60, enabled: true },
            { expectedTime: "12:00", graceMinutes: 60, enabled: true },
          ],
        },
        medicine: {
          type: "medicine",
          slots: [
            { expectedTime: "08:30", graceMinutes: 60, enabled: true },
            { expectedTime: "20:00", graceMinutes: 60, enabled: true },
          ],
        },
      },
    });
    expect(planned.map((p) => [p.routineId, p.message])).toEqual([
      ["meal_1", ROUTINE_MESSAGES.meal],
      ["medicine", ROUTINE_MESSAGES.medicine],
    ]);
  });

  it("sends nothing outside the notify window", () => {
    expect(planNotifications({ ...base, nowMinutes: 7 * 60 })).toEqual([]);
    expect(planNotifications({ ...base, nowMinutes: 21 * 60 + 30 })).toEqual([]);
  });

  it("adds sync_unconfirmed when the elder device is silent and something is pending", () => {
    const stale = new Date(now.getTime() - 7 * 3600 * 1000);
    const planned = planNotifications({ ...base, nowMinutes: 8 * 60 + 30, elderLastSeenAt: stale });
    // 08:30: nothing overdue yet (wake deadline 09:00) but wake/meal/walk are waiting
    expect(planned).toEqual([
      expect.objectContaining({
        kind: "sync_unconfirmed",
        dedupeKey: "2026-09-16_device_sync_unconfirmed",
        message: SYNC_MESSAGE,
      }),
    ]);
  });

  it("does not add sync_unconfirmed when nothing is pending", () => {
    const stale = new Date(now.getTime() - 7 * 3600 * 1000);
    const planned = planNotifications({
      ...base,
      nowMinutes: 20 * 60,
      recorded: new Set(["wake", "meal", "walk"]),
      elderLastSeenAt: stale,
    });
    expect(planned).toEqual([]);
  });

  it("respects group routines", () => {
    const planned = planNotifications({
      ...base,
      nowMinutes: 12 * 60,
      routines: {
        wake: { type: "wake", slots: [{ expectedTime: "07:30", graceMinutes: 90, enabled: false }] },
        meal: { type: "meal", slots: [{ expectedTime: "13:00", graceMinutes: 60, enabled: true }] },
      },
    });
    expect(planned).toEqual([]);
  });
});

describe("pickResolvable (F-08)", () => {
  const base = [
    { id: "d_wake_routine_unconfirmed", kind: "routine_unconfirmed" as const, routineId: "wake", state: "sent" as const },
    { id: "d_meal_1_routine_unconfirmed", kind: "routine_unconfirmed" as const, routineId: "meal_1", state: "failed" as const },
    { id: "d_device_sync_unconfirmed", kind: "sync_unconfirmed" as const, routineId: "device", state: "sent" as const },
    { id: "d_walk_routine_unconfirmed", kind: "routine_unconfirmed" as const, routineId: "walk", state: "resolved" as const },
    { id: "d_sleep_routine_unconfirmed", kind: "routine_unconfirmed" as const, routineId: "sleep", state: "pending" as const },
  ];

  it("記録が届いた枠の通知（sent / failed）だけ解消する", () => {
    const ids = pickResolvable(base, { wake: "done", meal: "waiting", meal_1: "done", walk: "done", sleep: "done" }, "unknown");
    expect(ids).toEqual(["d_wake_routine_unconfirmed", "d_meal_1_routine_unconfirmed"]);
  });

  it("端末と連絡が取れたら sync_unconfirmed を解消する", () => {
    const ids = pickResolvable(base, { wake: "unconfirmed" }, "synced");
    expect(ids).toEqual(["d_device_sync_unconfirmed"]);
  });

  it("何も変わらなければ解消しない", () => {
    expect(pickResolvable(base, { wake: "unconfirmed", meal: "waiting" }, "unknown")).toEqual([]);
  });
});
