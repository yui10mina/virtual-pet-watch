import { describe, expect, it } from "vitest";
import { isValidTimeZone, localDateString, localMinutes } from "./time";

describe("time helpers", () => {
  const instant = new Date("2026-09-03T23:30:00Z"); // 08:30 JST on 9/4

  it("computes local date and minutes in Asia/Tokyo", () => {
    expect(localDateString(instant, "Asia/Tokyo")).toBe("2026-09-04");
    expect(localMinutes(instant, "Asia/Tokyo")).toBe(8 * 60 + 30);
  });

  it("handles midnight (hour 24 quirk) correctly", () => {
    const midnight = new Date("2026-09-03T15:00:00Z"); // 00:00 JST 9/4
    expect(localDateString(midnight, "Asia/Tokyo")).toBe("2026-09-04");
    expect(localMinutes(midnight, "Asia/Tokyo")).toBe(0);
  });

  it("differs by timezone", () => {
    expect(localDateString(instant, "UTC")).toBe("2026-09-03");
  });

  it("validates timezone names", () => {
    expect(isValidTimeZone("Asia/Tokyo")).toBe(true);
    expect(isValidTimeZone("Mars/Olympus")).toBe(false);
    expect(isValidTimeZone(undefined)).toBe(false);
  });
});
