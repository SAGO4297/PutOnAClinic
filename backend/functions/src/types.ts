/** Shapes stored in Firestore. Field names match the Android app's Room entities to make syncing simple. */

export interface WorkingPeriod {
  /** "HH:mm" in the clinic's time zone. */
  start: string;
  end: string;
}

export interface ClinicSettings {
  clinicName: string;
  doctorName: string;
  /** Doctor's own WhatsApp number in international digits, e.g. "919876543210". Receives booking alerts. */
  doctorWhatsApp: string;
  timeZone: string;
  slotMinutes: number;
  /** How many days ahead patients can book. */
  bookingDaysAhead: number;
  /** Minimum notice in minutes before a slot can be booked. */
  minNoticeMinutes: number;
  /** Keys are ISO weekday numbers 1 (Mon) .. 7 (Sun). Missing day = closed. */
  workingHours: Record<string, WorkingPeriod[]>;
  /** Dates ("YYYY-MM-DD") the clinic is closed, e.g. holidays. */
  closedDates: string[];
  /** Language code of the approved WhatsApp templates, e.g. "en" or "en_US". */
  templateLanguage: string;
}

export const DEFAULT_SETTINGS: ClinicSettings = {
  clinicName: "our clinic",
  doctorName: "",
  doctorWhatsApp: "",
  timeZone: "Asia/Kolkata",
  slotMinutes: 15,
  bookingDaysAhead: 7,
  minNoticeMinutes: 60,
  workingHours: {
    "1": [{ start: "10:00", end: "13:00" }, { start: "17:00", end: "20:00" }],
    "2": [{ start: "10:00", end: "13:00" }, { start: "17:00", end: "20:00" }],
    "3": [{ start: "10:00", end: "13:00" }, { start: "17:00", end: "20:00" }],
    "4": [{ start: "10:00", end: "13:00" }, { start: "17:00", end: "20:00" }],
    "5": [{ start: "10:00", end: "13:00" }, { start: "17:00", end: "20:00" }],
    "6": [{ start: "10:00", end: "13:00" }],
  },
  closedDates: [],
  templateLanguage: "en",
};

export type AppointmentStatus = "SCHEDULED" | "COMPLETED" | "CANCELLED";

export interface Appointment {
  /** Document id. For WhatsApp bookings this is the slot key, which prevents double booking. */
  id: string;
  patientPhone: string; // "+919876543210"
  patientName: string;
  startMillis: number;
  durationMinutes: number;
  status: AppointmentStatus;
  source: "WHATSAPP" | "MANUAL";
  notes: string;
  reminderSentAt: number | null;
  createdAt: number;
}

export interface Patient {
  /** Document id = phone digits without "+". */
  phone: string; // "+919876543210"
  name: string;
  source: "WHATSAPP" | "MANUAL" | "CONTACTS";
  createdAt: number;
}

/** WhatsApp number connected by the doctor through Meta's Embedded Signup. */
export interface ClinicWhatsApp {
  wabaId: string;
  phoneNumberId: string;
  displayPhone: string;
  connectedAt: number;
  /** True for the original clinic, which uses the server's own token (WHATSAPP_TOKEN). */
  legacy?: boolean;
}

/** clinics/{clinicId}: settings plus who may use the clinic. Appointments and patients are subcollections. */
export interface ClinicDoc extends Partial<ClinicSettings> {
  ownerUid: string;
  staffUids: string[];
  staffEmails: string[];
  staffPhones: string[];
  createdAt: number;
  whatsapp?: ClinicWhatsApp;
}
