import { Firestore } from "firebase-admin/firestore";
import { ClinicStore } from "./store";
import { Appointment, ClinicSettings, DEFAULT_SETTINGS, Patient } from "./types";
import { phoneToWaId } from "./phone";

/**
 * Firestore layout (single clinic for now):
 *   settings/clinic        ClinicSettings (missing fields fall back to defaults)
 *   patients/{digits}      Patient, id = phone digits so lookups by number are direct
 *   appointments/{slotKey} Appointment, id = "YYYY-MM-DDTHH:mm" so a slot can't be booked twice
 */
export class FirestoreStore implements ClinicStore {
  constructor(private readonly db: Firestore) {}

  async getSettings(): Promise<ClinicSettings> {
    const snap = await this.db.doc("settings/clinic").get();
    return { ...DEFAULT_SETTINGS, ...(snap.data() as Partial<ClinicSettings> | undefined) };
  }

  async activeAppointmentsBetween(fromMillis: number, toMillis: number): Promise<Appointment[]> {
    const snap = await this.db.collection("appointments")
      .where("startMillis", ">=", fromMillis)
      .where("startMillis", "<", toMillis)
      .get();
    return snap.docs.map((d) => d.data() as Appointment).filter((a) => a.status !== "CANCELLED");
  }

  async nextAppointmentFor(phone: string, afterMillis: number): Promise<Appointment | null> {
    const snap = await this.db.collection("appointments").where("patientPhone", "==", phone).get();
    const upcoming = snap.docs
      .map((d) => d.data() as Appointment)
      .filter((a) => a.status === "SCHEDULED" && a.startMillis > afterMillis)
      .sort((a, b) => a.startMillis - b.startMillis);
    return upcoming[0] ?? null;
  }

  async tryCreateAppointment(appt: Appointment): Promise<boolean> {
    const ref = this.db.collection("appointments").doc(appt.id);
    return this.db.runTransaction(async (tx) => {
      const existing = await tx.get(ref);
      if (existing.exists && (existing.data() as Appointment).status !== "CANCELLED") return false;
      tx.set(ref, appt);
      return true;
    });
  }

  async upsertPatient(phone: string, name: string, nowMillis: number): Promise<{ patient: Patient; created: boolean }> {
    const ref = this.db.collection("patients").doc(phoneToWaId(phone));
    return this.db.runTransaction(async (tx) => {
      const snap = await tx.get(ref);
      if (snap.exists) return { patient: snap.data() as Patient, created: false };
      const patient: Patient = { phone, name, source: "WHATSAPP", createdAt: nowMillis };
      tx.set(ref, patient);
      return { patient, created: true };
    });
  }

  async dueForReminder(fromMillis: number, toMillis: number): Promise<Appointment[]> {
    const snap = await this.db.collection("appointments")
      .where("status", "==", "SCHEDULED")
      .where("startMillis", ">=", fromMillis)
      .where("startMillis", "<", toMillis)
      .get();
    return snap.docs.map((d) => d.data() as Appointment).filter((a) => a.reminderSentAt == null);
  }

  async markReminderSent(appointmentId: string, atMillis: number): Promise<void> {
    await this.db.collection("appointments").doc(appointmentId).update({ reminderSentAt: atMillis });
  }
}
