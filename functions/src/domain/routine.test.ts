import { describe, expect, it } from "vitest";
import {
  dedupeKey,
  evaluateRoutine,
  evaluateSlot,
  isWithinNotifyWindow,
  parseSlotKey,
  parseTimeToMinutes,
  recordedType,
  slotKey,
  type Routine,
  type RoutineSlot,
} from "./routine";

const wakeSlot: RoutineSlot = { expectedTime: "07:30", graceMinutes: 90, enabled: true };
const none = new Set<string>();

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

describe("slotKey / parseSlotKey", () => {
  it("first slot is the type itself, later slots get an index", () => {
    expect(slotKey("meal", 0)).toBe("meal");
    expect(slotKey("meal", 2)).toBe("meal_2");
    expect(parseSlotKey("meal")).toEqual({ type: "meal", index: 0 });
    expect(parseSlotKey("meal_2")).toEqual({ type: "meal", index: 2 });
    expect(parseSlotKey("medicine_1")).toEqual({ type: "medicine", index: 1 });
  });
  it("rejects unknown types and malformed keys", () => {
    expect(parseSlotKey("snack")).toBeNull();
    expect(parseSlotKey("meal_0")).toBeNull();
    expect(parseSlotKey("meal_x")).toBeNull();
  });
  it("recordedType matches any slot of the type", () => {
    expect(recordedType(new Set(["meal_1"]), "meal")).toBe(true);
    expect(recordedType(new Set(["meal_1"]), "wake")).toBe(false);
  });
});

describe("evaluateSlot", () => {
  it("is waiting before the deadline", () => {
    expect(evaluateSlot("wake", 0, wakeSlot, 8 * 60 + 59, none).status).toBe("waiting");
  });
  it("is still waiting exactly at the deadline", () => {
    expect(evaluateSlot("wake", 0, wakeSlot, 9 * 60, none).status).toBe("waiting");
  });
  it("is unconfirmed after the deadline", () => {
    expect(evaluateSlot("wake", 0, wakeSlot, 9 * 60 + 1, none).status).toBe("unconfirmed");
  });
  it("is done once recorded, even after the deadline", () => {
    expect(evaluateSlot("wake", 0, wakeSlot, 12 * 60, new Set(["wake"])).status).toBe("done");
  });
  it("is disabled when the slot is off", () => {
    expect(evaluateSlot("wake", 0, { ...wakeSlot, enabled: false }, 23 * 60, none).status).toBe("disabled");
  });
  it("clamps grace to 0..240", () => {
    expect(evaluateSlot("wake", 0, { ...wakeSlot, graceMinutes: 999 }, 0, none).deadlineMinutes).toBe(450 + 240);
    expect(evaluateSlot("wake", 0, { ...wakeSlot, graceMinutes: -5 }, 0, none).deadlineMinutes).toBe(450);
  });
  it("throws on malformed expectedTime", () => {
    expect(() => evaluateSlot("wake", 0, { ...wakeSlot, expectedTime: "7:30" }, 0, none)).toThrow();
  });
});

describe("evaluateRoutine (multiple slots)", () => {
  const meal: Routine = {
    type: "meal",
    slots: [
      { expectedTime: "08:00", graceMinutes: 60, enabled: true },
      { expectedTime: "12:00", graceMinutes: 60, enabled: true },
      { expectedTime: "18:00", graceMinutes: 60, enabled: false },
    ],
  };
  it("evaluates each slot with its own key and only its own record", () => {
    const result = evaluateRoutine(meal, 13 * 60 + 30, new Set(["meal"]));
    expect(result.map((r) => [r.slotKey, r.status])).toEqual([
      ["meal", "done"],
      ["meal_1", "unconfirmed"],
      ["meal_2", "disabled"],
    ]);
  });
  it("a record for a later slot does not satisfy an earlier one", () => {
    const result = evaluateRoutine(meal, 13 * 60 + 30, new Set(["meal_1"]));
    expect(result[0].status).toBe("unconfirmed");
    expect(result[1].status).toBe("done");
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
  it("is stable per day, slot and kind", () => {
    expect(dedupeKey("2026-09-02", "wake", "routine_unconfirmed")).toBe("2026-09-02_wake_routine_unconfirmed");
    expect(dedupeKey("2026-09-02", "meal_1", "routine_unconfirmed")).toBe("2026-09-02_meal_1_routine_unconfirmed");
  });
});
