import { Appointment, ClinicSettings, Patient } from "./types";

/** Storage the booking logic needs. Firestore in production, in-memory in tests. */
export interface ClinicStore {
  getSettings(): Promise<ClinicSettings>;
  /** Non-cancelled appointments starting in [fromMillis, toMillis). */
  activeAppointmentsBetween(fromMillis: number, toMillis: number): Promise<Appointment[]>;
  /** Next non-cancelled appointment for this patient starting after [afterMillis], if any. */
  nextAppointmentFor(phone: string, afterMillis: number): Promise<Appointment | null>;
  /** Atomically books the slot. Returns false if someone else already holds it. */
  tryCreateAppointment(appt: Appointment): Promise<boolean>;
  /** Finds the patient by phone, or creates them. */
  upsertPatient(phone: string, name: string, nowMillis: number): Promise<{ patient: Patient; created: boolean }>;
  /** Scheduled, not yet reminded appointments starting in [fromMillis, toMillis). */
  dueForReminder(fromMillis: number, toMillis: number): Promise<Appointment[]>;
  markReminderSent(appointmentId: string, atMillis: number): Promise<void>;
}
