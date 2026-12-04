import { DateTime } from "luxon";
import { phoneToWaId, waIdToPhone } from "./phone";
import { availableDays, parseSlotKey } from "./slots";
import { ClinicStore } from "./store";
import { Appointment } from "./types";
import { Messenger } from "./whatsapp";

/** The parts of an incoming WhatsApp message the bot uses. */
export interface IncomingMessage {
  /** Sender's WhatsApp id (digits incl. country code). */
  from: string;
  /** Sender's WhatsApp profile name, if shared. */
  profileName?: string;
  /** Free text typed by the patient. */
  text?: string;
  /** Id of the list row the patient tapped. */
  listReplyId?: string;
}

/** Name of the approved template that alerts the doctor about a new booking. Body: {{1}} name, {{2}} phone, {{3}} date & time. */
export const DOCTOR_ALERT_TEMPLATE = "new_booking_alert";

const SLOTS_PER_PAGE = 9;

/**
 * Booking conversation:
 *  1. Any message -> list of days with free slots.
 *  2. Tap a day -> list of times (paged).
 *  3. Tap a time -> slot is booked atomically, patient saved/created, patient gets a confirmation,
 *     doctor gets a WhatsApp alert with the patient's name and number.
 */
export async function handleIncoming(msg: IncomingMessage, store: ClinicStore, wa: Messenger, nowMillis: number): Promise<void> {
  const settings = await store.getSettings();
  const zone = settings.timeZone;
  const reply = msg.listReplyId ?? "";

  if (reply.startsWith("slot:")) {
    await bookSlot(reply.slice("slot:".length), msg, store, wa, nowMillis);
    return;
  }
  if (reply.startsWith("day:") || reply.startsWith("more:")) {
    const [, date, offsetStr] = reply.split(":");
    await sendTimes(msg.from, date, Number(offsetStr ?? 0) || 0, store, wa, nowMillis);
    return;
  }

  // Anything else (a greeting, a question): offer days.
  const phone = waIdToPhone(msg.from);
  const upcoming = await store.nextAppointmentFor(phone, nowMillis);
  const greeting = msg.profileName ? `Hello ${msg.profileName}!` : "Hello!";
  const existing = upcoming
    ? `\nYou already have an appointment on ${fmt(upcoming.startMillis, zone)}.`
    : "";
  await sendDays(msg.from, `${greeting} You can book an appointment at ${settings.clinicName} here.${existing}\nPick a day:`, store, wa, nowMillis);
}

async function sendDays(to: string, body: string, store: ClinicStore, wa: Messenger, nowMillis: number) {
  const settings = await store.getSettings();
  const days = availableDays(settings, nowMillis, await bookedStarts(store, nowMillis, settings.bookingDaysAhead));
  if (days.length === 0) {
    await wa.sendText(to, `Sorry, there are no free slots at ${settings.clinicName} in the next ${settings.bookingDaysAhead} days. Please call the clinic.`);
    return;
  }
  await wa.sendList(to, {
    body,
    button: "Choose a day",
    sectionTitle: "Available days",
    rows: days.slice(0, 10).map((d) => ({
      id: `day:${d.date}`,
      title: d.label,
      description: `${d.slots.length} slot${d.slots.length === 1 ? "" : "s"} free`,
    })),
  });
}

async function sendTimes(to: string, date: string, offset: number, store: ClinicStore, wa: Messenger, nowMillis: number) {
  const settings = await store.getSettings();
  const day = availableDays(settings, nowMillis, await bookedStarts(store, nowMillis, settings.bookingDaysAhead)).find((d) => d.date === date);
  if (!day) {
    await sendDays(to, "Sorry, that day is now full. Please pick another day:", store, wa, nowMillis);
    return;
  }
  const page = day.slots.slice(offset, offset + SLOTS_PER_PAGE);
  const rows = page.map((s) => ({ id: `slot:${s.key}`, title: s.label }));
  if (offset + SLOTS_PER_PAGE < day.slots.length) {
    rows.push({ id: `more:${date}:${offset + SLOTS_PER_PAGE}`, title: "Later times →" });
  }
  await wa.sendList(to, {
    body: `Free times on ${day.label}:`,
    button: "Choose a time",
    sectionTitle: day.label,
    rows,
  });
}

async function bookSlot(key: string, msg: IncomingMessage, store: ClinicStore, wa: Messenger, nowMillis: number) {
  const settings = await store.getSettings();
  const zone = settings.timeZone;
  const start = parseSlotKey(key, zone);
  const stillFree = start !== null &&
    availableDays(settings, nowMillis, await bookedStarts(store, nowMillis, settings.bookingDaysAhead))
      .some((d) => d.slots.some((s) => s.key === key));
  if (start === null || !stillFree) {
    await sendDays(msg.from, "Sorry, that time was just taken. Please pick again:", store, wa, nowMillis);
    return;
  }

  const phone = waIdToPhone(msg.from);
  const { patient, created } = await store.upsertPatient(phone, msg.profileName?.trim() || phone, nowMillis);
  const appt: Appointment = {
    id: key,
    patientPhone: phone,
    patientName: patient.name,
    startMillis: start,
    durationMinutes: settings.slotMinutes,
    status: "SCHEDULED",
    source: "WHATSAPP",
    notes: created ? "New patient, booked via WhatsApp" : "Booked via WhatsApp",
    reminderSentAt: null,
    createdAt: nowMillis,
  };
  if (!(await store.tryCreateAppointment(appt))) {
    await sendDays(msg.from, "Sorry, that time was just taken. Please pick again:", store, wa, nowMillis);
    return;
  }

  const when = fmt(start, zone);
  await wa.sendText(
    msg.from,
    `✅ Booked: ${when} at ${settings.clinicName}` +
      (settings.doctorName ? ` with ${settings.doctorName}` : "") +
      `.\nYou'll get a reminder the day before. To change it, please message or call the clinic.`,
  );

  if (settings.doctorWhatsApp) {
    try {
      await wa.sendTemplate(phoneToWaId(settings.doctorWhatsApp), DOCTOR_ALERT_TEMPLATE, settings.templateLanguage, [
        patient.name,
        phone,
        when,
      ]);
    } catch (e) {
      // The booking stands even if the alert fails (e.g. template not approved yet).
      console.error("Doctor alert failed", e);
    }
  }
}

async function bookedStarts(store: ClinicStore, nowMillis: number, daysAhead: number): Promise<Set<number>> {
  const appts = await store.activeAppointmentsBetween(nowMillis, nowMillis + (daysAhead + 1) * 86_400_000);
  return new Set(appts.map((a) => a.startMillis));
}

export function fmt(millis: number, zone: string): string {
  return DateTime.fromMillis(millis, { zone }).toFormat("ccc d LLL, h:mm a");
}
