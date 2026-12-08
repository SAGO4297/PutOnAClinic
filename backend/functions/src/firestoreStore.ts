import { Firestore } from "firebase-admin/firestore";
import { ClinicStore } from "./store";
import { Appointment, ClinicSettings, DEFAULT_SETTINGS, Patient } from "./types";
import { phoneToWaId } from "./phone";

/**
 * Firestore layout for one clinic:
 *   clinics/{clinicId}                       ClinicDoc (settings; missing fields fall back to defaults)
 *   clinics/{clinicId}/patients/{digits}     Patient, id = phone digits so lookups by number are direct
 *   clinics/{clinicId}/appointments/{slotKey} Appointment, id = "YYYY-MM-DDTHH:mm" so a slot can't be booked twice
 * Before multi-clinic, the single clinic lived at the root (settings/clinic, patients, appointments);
 * pass no clinicId to use that legacy layout.
 */
export class FirestoreStore implements ClinicStore {
  private readonly base: string;
  private readonly settingsPath: string;

  constructor(private readonly db: Firestore, clinicId?: string) {
    this.base = clinicId ? `clinics/${clinicId}/` : "";
    this.settingsPath = clinicId ? `clinics/${clinicId}` : "settings/clinic";
  }

  private col(name: "appointments" | "patients") {
    return this.db.collection(this.base + name);
  }

  async getSettings(): Promise<ClinicSettings> {
    const snap = await this.db.doc(this.settingsPath).get();
    return { ...DEFAULT_SETTINGS, ...(snap.data() as Partial<ClinicSettings> | undefined) };
  }

  async activeAppointmentsBetween(fromMillis: number, toMillis: number): Promise<Appointment[]> {
    const snap = await this.col("appointments")
      .where("startMillis", ">=", fromMillis)
      .where("startMillis", "<", toMillis)
      .get();
    return snap.docs.map((d) => d.data() as Appointment).filter((a) => a.status !== "CANCELLED");
  }

  async nextAppointmentFor(phone: string, afterMillis: number): Promise<Appointment | null> {
    const snap = await this.col("appointments").where("patientPhone", "==", phone).get();
    const upcoming = snap.docs
      .map((d) => d.data() as Appointment)
      .filter((a) => a.status === "SCHEDULED" && a.startMillis > afterMillis)
      .sort((a, b) => a.startMillis - b.startMillis);
    return upcoming[0] ?? null;
  }

  async tryCreateAppointment(appt: Appointment): Promise<boolean> {
    const ref = this.col("appointments").doc(appt.id);
    return this.db.runTransaction(async (tx) => {
      const existing = await tx.get(ref);
      if (existing.exists && (existing.data() as Appointment).status !== "CANCELLED") return false;
      tx.set(ref, appt);
      return true;
    });
  }

  async upsertPatient(phone: string, name: string, nowMillis: number): Promise<{ patient: Patient; created: boolean }> {
    const ref = this.col("patients").doc(phoneToWaId(phone));
    return this.db.runTransaction(async (tx) => {
      const snap = await tx.get(ref);
      if (snap.exists) return { patient: snap.data() as Patient, created: false };
      const patient: Patient = { phone, name, source: "WHATSAPP", createdAt: nowMillis };
      tx.set(ref, patient);
      return { patient, created: true };
    });
  }

  async dueForReminder(fromMillis: number, toMillis: number): Promise<Appointment[]> {
    const snap = await this.col("appointments")
      .where("status", "==", "SCHEDULED")
      .where("startMillis", ">=", fromMillis)
      .where("startMillis", "<", toMillis)
      .get();
    return snap.docs.map((d) => d.data() as Appointment).filter((a) => a.reminderSentAt == null);
  }

  async markReminderSent(appointmentId: string, atMillis: number): Promise<void> {
    await this.col("appointments").doc(appointmentId).update({ reminderSentAt: atMillis });
  }
}
