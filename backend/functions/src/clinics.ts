import { randomBytes, randomInt } from "crypto";
import { FieldValue, Firestore } from "firebase-admin/firestore";
import { DOCTOR_ALERT_TEMPLATE } from "./booking";
import { MetaApi } from "./meta";
import { REMINDER_TEMPLATE } from "./reminders";
import { ClinicDoc, DEFAULT_SETTINGS } from "./types";

/**
 * Server-only collections (Firestore rules deny all app access):
 *   phoneNumbers/{phoneNumberId}  { clinicId }        routes incoming WhatsApp messages to a clinic
 *   clinicSecrets/{clinicId}      { accessToken, pin, wabaId }  the clinic's Meta business token
 *   signupSessions/{id}           links Meta's signup popup back to the doctor who opened it
 */

/** Where a WhatsApp number's messages belong. clinicId undefined = the original single-clinic layout at the root. */
export interface Route {
  clinicId?: string;
  token: string;
  phoneNumberId: string;
}

export interface SignedInUser {
  uid: string;
  email?: string;
  emailVerified?: boolean;
  phone?: string;
}

export const ALERT_TEMPLATE_BODY =
  "Hello Doctor, a new appointment has been booked through WhatsApp. Patient name: {{1}}. Phone number: {{2}}. " +
  "Appointment time: {{3}}. The patient has been added to your contacts in the app.";
export const REMINDER_TEMPLATE_BODY =
  "Hello {{1}}, this is a friendly reminder of your appointment at {{2}} on {{3}} at {{4}}. Please arrive 10 minutes early. " +
  "If you need to reschedule, simply reply to this message and we will help you.";

const SESSION_TTL_MILLIS = 30 * 60_000;
const DAY_MILLIS = 24 * 60 * 60_000;
/** Business tokens from Embedded Signup last 60 days; renew once fewer than this many days remain. */
const REFRESH_WHEN_DAYS_LEFT = 30;

export class ClinicDirectory {
  /**
   * @param legacyPhoneNumberId the server's own number (WHATSAPP_PHONE_NUMBER_ID), used by the original clinic
   * @param legacyToken the server's own token (WHATSAPP_TOKEN)
   */
  constructor(
    private readonly db: Firestore,
    private readonly legacyPhoneNumberId: string,
    private readonly legacyToken: string,
  ) {}

  async routeFor(phoneNumberId: string): Promise<Route | null> {
    const mapping = await this.db.doc(`phoneNumbers/${phoneNumberId}`).get();
    const clinicId = mapping.get("clinicId") as string | undefined;
    if (clinicId) {
      const token = await this.tokenFor(clinicId);
      return token ? { clinicId, token, phoneNumberId } : null;
    }
    if (phoneNumberId === this.legacyPhoneNumberId) return { token: this.legacyToken, phoneNumberId };
    return null;
  }

  private async tokenFor(clinicId: string): Promise<string | null> {
    const clinic = (await this.db.doc(`clinics/${clinicId}`).get()).data() as ClinicDoc | undefined;
    if (clinic?.whatsapp?.legacy) return this.legacyToken;
    const secret = await this.db.doc(`clinicSecrets/${clinicId}`).get();
    return (secret.get("accessToken") as string | undefined) ?? null;
  }

  /** Every clinic with a connected number, for the reminder job. */
  async allRoutes(): Promise<Route[]> {
    const routes: Route[] = [];
    const legacy = await this.db.doc("settings/clinic").get();
    if (legacy.exists && !legacy.get("migratedTo") && this.legacyPhoneNumberId) {
      routes.push({ token: this.legacyToken, phoneNumberId: this.legacyPhoneNumberId });
    }
    const clinics = await this.db.collection("clinics").where("whatsapp.connectedAt", ">", 0).get();
    for (const d of clinics.docs) {
      const token = await this.tokenFor(d.id);
      const pnid = (d.data() as ClinicDoc).whatsapp?.phoneNumberId;
      if (token && pnid) routes.push({ clinicId: d.id, token, phoneNumberId: pnid });
    }
    return routes;
  }

  /**
   * The clinic this person works at. Looks them up by UID, Google email or phone number; moves the
   * original single clinic over if they're listed there; otherwise creates a new clinic they own.
   */
  async clinicForUser(user: SignedInUser, defaults: { clinicName?: string; doctorName?: string }): Promise<{ clinicId: string; clinic: ClinicDoc }> {
    const clinics = this.db.collection("clinics");
    const lookups: [string, string | undefined][] = [
      ["staffUids", user.uid],
      ["staffEmails", user.emailVerified ? user.email?.toLowerCase() : undefined],
      ["staffPhones", user.phone],
    ];
    for (const [field, value] of lookups) {
      if (!value) continue;
      const hit = await clinics.where(field, "array-contains", value).limit(1).get();
      if (!hit.empty) {
        const doc = hit.docs[0];
        if (field !== "staffUids") await doc.ref.update({ staffUids: FieldValue.arrayUnion(user.uid) });
        return { clinicId: doc.id, clinic: doc.data() as ClinicDoc };
      }
    }

    const legacy = await this.db.doc("settings/clinic").get();
    if (legacy.exists && !legacy.get("migratedTo") && isListed(legacy.data() ?? {}, user)) {
      return this.migrateLegacy(user.uid);
    }

    const ref = clinics.doc();
    const clinic: ClinicDoc = {
      clinicName: defaults.clinicName?.trim() || DEFAULT_SETTINGS.clinicName,
      doctorName: defaults.doctorName?.trim() || "",
      ownerUid: user.uid,
      staffUids: [user.uid],
      staffEmails: user.emailVerified && user.email ? [user.email.toLowerCase()] : [],
      staffPhones: user.phone ? [user.phone] : [],
      createdAt: Date.now(),
    };
    await ref.set(clinic);
    return { clinicId: ref.id, clinic };
  }

  /** Copies the original root-level clinic into clinics/{id}, keeping document ids so the app's links survive. */
  private async migrateLegacy(ownerUid: string): Promise<{ clinicId: string; clinic: ClinicDoc }> {
    const legacy = (await this.db.doc("settings/clinic").get()).data() ?? {};
    const ref = this.db.collection("clinics").doc();
    const now = Date.now();
    const clinic: ClinicDoc = {
      ...legacy,
      ownerUid,
      staffUids: [...new Set([...(legacy.staffUids ?? []), ownerUid])],
      staffEmails: legacy.staffEmails ?? [],
      staffPhones: legacy.staffPhones ?? [],
      createdAt: now,
      ...(this.legacyPhoneNumberId
        ? { whatsapp: { wabaId: "", phoneNumberId: this.legacyPhoneNumberId, displayPhone: "", connectedAt: now, legacy: true } }
        : {}),
    };
    await ref.set(clinic);
    for (const name of ["appointments", "patients"]) {
      const docs = (await this.db.collection(name).get()).docs;
      for (let i = 0; i < docs.length; i += 400) {
        const batch = this.db.batch();
        for (const d of docs.slice(i, i + 400)) batch.set(ref.collection(name).doc(d.id), d.data());
        await batch.commit();
      }
    }
    if (this.legacyPhoneNumberId) await this.db.doc(`phoneNumbers/${this.legacyPhoneNumberId}`).set({ clinicId: ref.id });
    await this.db.doc("settings/clinic").update({ migratedTo: ref.id });
    return { clinicId: ref.id, clinic };
  }

  async createSignupSession(clinicId: string, uid: string): Promise<string> {
    const id = randomBytes(24).toString("hex");
    const now = Date.now();
    await this.db.doc(`signupSessions/${id}`).set({ clinicId, uid, createdAt: now, expiresAt: now + SESSION_TTL_MILLIS, used: false });
    return id;
  }

  /**
   * Finishes Meta's Embedded Signup for the doctor who opened [sessionId]: gets the clinic's business
   * token, subscribes our app to its WhatsApp account, registers the number, submits the two templates
   * and links the number to the clinic. Returns the connected number for display.
   */
  async completeSignup(
    meta: MetaApi,
    input: { sessionId: string; code: string; wabaId?: string; phoneNumberId?: string },
  ): Promise<{ displayPhone: string }> {
    const sessionRef = this.db.doc(`signupSessions/${input.sessionId}`);
    const clinicId = await this.db.runTransaction(async (tx) => {
      const s = await tx.get(sessionRef);
      if (!s.exists || s.get("used") || (s.get("expiresAt") as number) < Date.now()) {
        throw new Error("This connect link has expired. Tap Connect WhatsApp in the app again.");
      }
      tx.update(sessionRef, { used: true });
      return s.get("clinicId") as string;
    });

    const token = await meta.exchangeCode(input.code);
    const wabaId = input.wabaId || (await meta.grantedWabaIds(token))[0];
    if (!wabaId) throw new Error("No WhatsApp Business account was shared during signup.");
    const numbers = await meta.phoneNumbers(wabaId, token);
    const number = numbers.find((n) => n.id === input.phoneNumberId) ?? numbers[0];
    if (!number) throw new Error("No phone number was added during signup.");

    await meta.subscribeApp(wabaId, token);
    const pin = String(randomInt(0, 1_000_000)).padStart(6, "0");
    try {
      await meta.registerNumber(number.id, pin, token);
    } catch (e) {
      // Already registered numbers (e.g. reconnecting) can fail here but still work.
      console.warn("Register number failed; continuing", e);
    }
    for (const [name, body, example] of [
      [DOCTOR_ALERT_TEMPLATE, ALERT_TEMPLATE_BODY, ["Ravi Kumar", "+919800000000", "Tue 8 Dec, 10:30 AM"]],
      [REMINDER_TEMPLATE, REMINDER_TEMPLATE_BODY, ["Ravi", "City Clinic", "Tue 8 Dec", "10:30 AM"]],
    ] as const) {
      try {
        await meta.createTemplate(wabaId, token, name, DEFAULT_SETTINGS.templateLanguage, body, [...example]);
      } catch (e) {
        console.warn(`Template ${name} not created`, e);
      }
    }

    const clinicRef = this.db.doc(`clinics/${clinicId}`);
    const previous = ((await clinicRef.get()).data() as ClinicDoc | undefined)?.whatsapp?.phoneNumberId;
    const batch = this.db.batch();
    if (previous && previous !== number.id) batch.delete(this.db.doc(`phoneNumbers/${previous}`));
    const now = Date.now();
    batch.set(this.db.doc(`clinicSecrets/${clinicId}`), { accessToken: token, pin, wabaId, refreshedAt: now, expiresAt: now + 60 * DAY_MILLIS });
    batch.set(this.db.doc(`phoneNumbers/${number.id}`), { clinicId });
    batch.update(clinicRef, {
      whatsapp: { wabaId, phoneNumberId: number.id, displayPhone: number.display_phone_number, connectedAt: Date.now() },
    });
    await batch.commit();
    return { displayPhone: number.display_phone_number };
  }
}

/**
 * Renews every clinic's business token that has fewer than 30 days left, so connected numbers
 * keep working without the doctor reconnecting. Returns how many were renewed.
 */
export async function refreshClinicTokens(db: Firestore, meta: MetaApi, now = Date.now()): Promise<number> {
  const due = await db.collection("clinicSecrets").where("expiresAt", "<", now + REFRESH_WHEN_DAYS_LEFT * DAY_MILLIS).get();
  let renewed = 0;
  for (const doc of due.docs) {
    const old = doc.get("accessToken") as string | undefined;
    if (!old) continue;
    try {
      const { token, expiresIn } = await meta.refreshToken(old);
      await doc.ref.update({
        accessToken: token,
        refreshedAt: now,
        expiresAt: now + (expiresIn ? expiresIn * 1000 : 60 * DAY_MILLIS),
      });
      renewed++;
    } catch (e) {
      console.error(`Token refresh failed for clinic ${doc.id}; the doctor may need to reconnect WhatsApp`, e);
    }
  }
  return renewed;
}

// eslint-disable-next-line @typescript-eslint/no-explicit-any
function isListed(doc: Record<string, any>, user: SignedInUser): boolean {
  const has = (field: string, v?: string) => !!v && Array.isArray(doc[field]) && doc[field].includes(v);
  return has("staffUids", user.uid) || (!!user.emailVerified && has("staffEmails", user.email?.toLowerCase())) || has("staffPhones", user.phone);
}
