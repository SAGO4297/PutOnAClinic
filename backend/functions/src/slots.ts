import { DateTime } from "luxon";
import { ClinicSettings } from "./types";

export interface Slot {
  /** "YYYY-MM-DDTHH:mm" in clinic time. Also used as the appointment document id. */
  key: string;
  startMillis: number;
  /** e.g. "10:30 AM" */
  label: string;
}

export interface DayAvailability {
  date: string; // "YYYY-MM-DD"
  label: string; // "Fri 5 Dec"
  slots: Slot[];
}

/**
 * Lists free slots for each open day in the booking window.
 * [bookedStarts] are start times (millis) of appointments that block a slot.
 */
export function availableDays(settings: ClinicSettings, nowMillis: number, bookedStarts: Set<number>): DayAvailability[] {
  const zone = settings.timeZone;
  const now = DateTime.fromMillis(nowMillis, { zone });
  const earliest = nowMillis + settings.minNoticeMinutes * 60_000;
  const days: DayAvailability[] = [];

  for (let i = 0; i < settings.bookingDaysAhead; i++) {
    const day = now.startOf("day").plus({ days: i });
    const date = day.toISODate()!;
    if (settings.closedDates.includes(date)) continue;
    const periods = settings.workingHours[String(day.weekday)] ?? [];
    const slots: Slot[] = [];
    for (const p of periods) {
      let t = atTime(day, p.start);
      const end = atTime(day, p.end);
      while (t.plus({ minutes: settings.slotMinutes }) <= end) {
        const ms = t.toMillis();
        if (ms >= earliest && !bookedStarts.has(ms)) {
          slots.push({ key: slotKey(t), startMillis: ms, label: t.toFormat("h:mm a") });
        }
        t = t.plus({ minutes: settings.slotMinutes });
      }
    }
    if (slots.length > 0) days.push({ date, label: day.toFormat("ccc d LLL"), slots });
  }
  return days;
}

export function slotKey(t: DateTime): string {
  return t.toFormat("yyyy-LL-dd'T'HH:mm");
}

/** Parses a slot key back into millis in the clinic time zone, or null if malformed. */
export function parseSlotKey(key: string, zone: string): number | null {
  const t = DateTime.fromFormat(key, "yyyy-LL-dd'T'HH:mm", { zone });
  return t.isValid ? t.toMillis() : null;
}

function atTime(day: DateTime, hhmm: string): DateTime {
  const [h, m] = hhmm.split(":").map(Number);
  return day.set({ hour: h, minute: m, second: 0, millisecond: 0 });
}
