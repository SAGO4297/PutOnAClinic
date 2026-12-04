import { DateTime } from "luxon";
import { describe, expect, it } from "vitest";
import { availableDays, parseSlotKey } from "../src/slots";
import { DEFAULT_SETTINGS } from "../src/types";

const zone = "Asia/Kolkata";
const at = (iso: string) => DateTime.fromISO(iso, { zone }).toMillis();

describe("availableDays", () => {
  // Friday 4 Dec 2026, 11:00 IST
  const now = at("2026-12-04T11:00");

  it("skips past slots and respects minimum notice", () => {
    const days = availableDays(DEFAULT_SETTINGS, now, new Set());
    expect(days[0].date).toBe("2026-12-04");
    // 60 min notice: first free slot today is 12:00
    expect(days[0].slots[0].key).toBe("2026-12-04T12:00");
    expect(days[0].slots[0].label).toBe("12:00 PM");
  });

  it("closes on Sundays and on closed dates", () => {
    const days = availableDays({ ...DEFAULT_SETTINGS, closedDates: ["2026-12-05"] }, now, new Set());
    const dates = days.map((d) => d.date);
    expect(dates).not.toContain("2026-12-05"); // closed date (Saturday)
    expect(dates).not.toContain("2026-12-06"); // Sunday
    expect(dates).toContain("2026-12-07");
  });

  it("removes booked slots", () => {
    const booked = new Set([at("2026-12-07T10:00")]);
    const monday = availableDays(DEFAULT_SETTINGS, now, booked).find((d) => d.date === "2026-12-07")!;
    expect(monday.slots[0].key).toBe("2026-12-07T10:15");
    // 10-13 and 17-20 at 15 min = 24 slots, minus one booked
    expect(monday.slots.length).toBe(23);
  });

  it("round-trips slot keys in the clinic time zone", () => {
    expect(parseSlotKey("2026-12-07T10:00", zone)).toBe(at("2026-12-07T10:00"));
    expect(parseSlotKey("nonsense", zone)).toBeNull();
  });
});
