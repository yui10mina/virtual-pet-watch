import { describe, expect, it } from "vitest";
import { buildDailySummary, deviceSyncOf, petStateOf, type CareEventInput } from "./summary";

const now = new Date("2026-09-04T03:00:00Z"); // 12:00 JST
const at = (iso: string) => new Date(iso);

function event(type: string, occurred: string, created = occurred, label?: string): CareEventInput {
  return { type, label, occurredAt: at(occurred), createdAt: at(created) };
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
      walk: "waiting",
      sleep: "disabled",
    });
    expect(summary.completedCount).toBe(1);
    expect(summary.unconfirmedCount).toBe(1);
    expect(summary.petState).toBe("hungry");
  });

  it("uses group routines when present", () => {
    const summary = buildDailySummary({
      localDate: "2026-09-04",
      events: [],
      routines: { meal: { type: "meal", expectedTime: "13:00", graceMinutes: 60, enabled: true } },
      nowMinutes: 12 * 60,
      elderLastSeenAt: now,
      now,
    });
    expect(summary.routineStatus.meal).toBe("waiting");
    expect(summary.petState).toBe("normal");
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
  const none = new Set<"wake" | "meal" | "walk" | "sleep">();
  it("sleeping before wake time", () => {
    expect(petStateOf(6 * 60, none, {})).toBe("sleeping");
  });
  it("normal when woke early", () => {
    expect(petStateOf(6 * 60, new Set(["wake"]), {})).toBe("normal");
  });
  it("hungry after meal time without meal", () => {
    expect(petStateOf(9 * 60, none, {})).toBe("hungry");
  });
  it("sleeping once sleep recorded", () => {
    expect(petStateOf(10 * 60, new Set(["sleep"]), {})).toBe("sleeping");
  });
});
