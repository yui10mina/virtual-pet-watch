import { describe, expect, it } from "vitest";
import {
  dedupeKey,
  evaluateRoutine,
  isWithinNotifyWindow,
  parseTimeToMinutes,
  type Routine,
} from "./routine";

const wake: Routine = { type: "wake", expectedTime: "07:30", graceMinutes: 90, enabled: true };
const none = new Set<"wake" | "meal" | "walk" | "sleep">();

describe("parseTimeToMinutes", () => {
  it("parses HH:mm", () => {
    expect(parseTimeToMinutes("07:30")).toBe(450);
    expect(parseTimeToMinutes(" 23:59 ")).toBe(1439);
    expect(parseTimeToMinutes("00:00")).toBe(0);
  });
  it("rejects garbage", () => {
    expect(parseTimeToMinutes("7:30")).toBeNull();
    expect(parseTimeToMinutes("24:00")).toBeNull();
    expect(parseTimeToMinutes("abc")).toBeNull();
  });
});

describe("evaluateRoutine", () => {
  it("is waiting before the deadline", () => {
    expect(evaluateRoutine(wake, 8 * 60 + 59, none).status).toBe("waiting");
  });
  it("is still waiting exactly at the deadline", () => {
    expect(evaluateRoutine(wake, 9 * 60, none).status).toBe("waiting");
  });
  it("is unconfirmed after the deadline", () => {
    expect(evaluateRoutine(wake, 9 * 60 + 1, none).status).toBe("unconfirmed");
  });
  it("is done once recorded, even after the deadline", () => {
    expect(evaluateRoutine(wake, 12 * 60, new Set(["wake"])).status).toBe("done");
  });
  it("is disabled when the routine is off", () => {
    expect(evaluateRoutine({ ...wake, enabled: false }, 23 * 60, none).status).toBe("disabled");
  });
  it("clamps grace to 0..240", () => {
    expect(evaluateRoutine({ ...wake, graceMinutes: 999 }, 0, none).deadlineMinutes).toBe(450 + 240);
    expect(evaluateRoutine({ ...wake, graceMinutes: -5 }, 0, none).deadlineMinutes).toBe(450);
  });
  it("throws on malformed expectedTime", () => {
    expect(() => evaluateRoutine({ ...wake, expectedTime: "7:30" }, 0, none)).toThrow();
  });
});

describe("notify window", () => {
  it("allows 08:00..20:59 only", () => {
    expect(isWithinNotifyWindow(7 * 60 + 59)).toBe(false);
    expect(isWithinNotifyWindow(8 * 60)).toBe(true);
    expect(isWithinNotifyWindow(20 * 60 + 59)).toBe(true);
    expect(isWithinNotifyWindow(21 * 60)).toBe(false);
  });
});

describe("dedupeKey", () => {
  it("is stable per day, routine and kind", () => {
    expect(dedupeKey("2026-09-02", "wake", "routine_unconfirmed")).toBe(
      "2026-09-02_wake_routine_unconfirmed",
    );
  });
});
