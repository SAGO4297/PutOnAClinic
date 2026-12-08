import { DateTime } from "luxon";
import { phoneToWaId } from "./phone";
import { ClinicStore } from "./store";
import { Messenger } from "./whatsapp";

/** Approved template for reminders. Body: {{1}} patient name, {{2}} clinic, {{3}} date, {{4}} time. */
export const REMINDER_TEMPLATE = "appointment_reminder";

/**
 * Sends a reminder for every scheduled appointment starting 23–24 hours from now that hasn't
 * had one yet. Runs every 15 minutes, so each appointment is caught once.
 * Returns how many reminders were sent.
 */
export async function sendDueReminders(store: ClinicStore, wa: Messenger, nowMillis: number): Promise<number> {
  const settings = await store.getSettings();
  const due = await store.dueForReminder(nowMillis + 23 * 3_600_000, nowMillis + 24 * 3_600_000);
  let sent = 0;
  for (const a of due) {
    const t = DateTime.fromMillis(a.startMillis, { zone: settings.timeZone });
    try {
      await wa.sendTemplate(phoneToWaId(a.patientPhone), REMINDER_TEMPLATE, settings.templateLanguage, [
        a.patientName,
        settings.clinicName,
        t.toFormat("ccc d LLL"),
        t.toFormat("h:mm a"),
      ]);
      await store.markReminderSent(a.id, nowMillis);
      sent++;
    } catch (e) {
      console.error(`Reminder failed for appointment ${a.id}`, e);
    }
  }
  return sent;
}
