import { ClinicStore } from "../src/store";
import { Appointment, ClinicSettings, DEFAULT_SETTINGS, Patient } from "../src/types";
import { ListMessage, Messenger } from "../src/whatsapp";

export class MemoryStore implements ClinicStore {
  appointments = new Map<string, Appointment>();
  patients = new Map<string, Patient>();
  constructor(public settings: ClinicSettings = { ...DEFAULT_SETTINGS }) {}

  async getSettings() { return this.settings; }
  async activeAppointmentsBetween(from: number, to: number) {
    return [...this.appointments.values()].filter((a) => a.status !== "CANCELLED" && a.startMillis >= from && a.startMillis < to);
  }
  async nextAppointmentFor(phone: string, after: number) {
    return [...this.appointments.values()]
      .filter((a) => a.patientPhone === phone && a.status === "SCHEDULED" && a.startMillis > after)
      .sort((a, b) => a.startMillis - b.startMillis)[0] ?? null;
  }
  async tryCreateAppointment(appt: Appointment) {
    const existing = this.appointments.get(appt.id);
    if (existing && existing.status !== "CANCELLED") return false;
    this.appointments.set(appt.id, appt);
    return true;
  }
  async upsertPatient(phone: string, name: string, now: number) {
    const existing = this.patients.get(phone);
    if (existing) return { patient: existing, created: false };
    const patient: Patient = { phone, name, source: "WHATSAPP", createdAt: now };
    this.patients.set(phone, patient);
    return { patient, created: true };
  }
  async dueForReminder(from: number, to: number) {
    return [...this.appointments.values()].filter(
      (a) => a.status === "SCHEDULED" && a.reminderSentAt == null && a.startMillis >= from && a.startMillis < to,
    );
  }
  async markReminderSent(id: string, at: number) {
    const a = this.appointments.get(id);
    if (a) this.appointments.set(id, { ...a, reminderSentAt: at });
  }
}

export type Sent =
  | { kind: "text"; to: string; body: string }
  | { kind: "list"; to: string; list: ListMessage }
  | { kind: "template"; to: string; name: string; params: string[] };

export class FakeMessenger implements Messenger {
  sent: Sent[] = [];
  async sendText(to: string, body: string) { this.sent.push({ kind: "text", to, body }); }
  async sendList(to: string, list: ListMessage) { this.sent.push({ kind: "list", to, list }); }
  async sendTemplate(to: string, name: string, _lang: string, params: string[]) { this.sent.push({ kind: "template", to, name, params }); }
  last() { return this.sent[this.sent.length - 1]; }
}
