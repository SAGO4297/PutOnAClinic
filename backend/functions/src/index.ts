import { initializeApp } from "firebase-admin/app";
import { getFirestore } from "firebase-admin/firestore";
import { defineSecret, defineString } from "firebase-functions/params";
import { HttpsError, onCall, onRequest } from "firebase-functions/v2/https";
import { onSchedule } from "firebase-functions/v2/scheduler";
import { setGlobalOptions } from "firebase-functions/v2";
import { handleIncoming } from "./booking";
import { extractByNumber } from "./webhookPayload";
import { ClinicDirectory, refreshClinicTokens, Route } from "./clinics";
import { MetaApi } from "./meta";
import { FirestoreStore } from "./firestoreStore";
import { sendDueReminders } from "./reminders";
import { CloudApiMessenger, verifySignature } from "./whatsapp";

initializeApp();
// Mumbai region keeps latency low for Indian clinics; change if the clinic is elsewhere.
setGlobalOptions({ region: "asia-south1", maxInstances: 5 });

// Secrets live in Google Secret Manager (set with `firebase functions:secrets:set NAME`), never in code.
const WHATSAPP_TOKEN = defineSecret("WHATSAPP_TOKEN");
const WHATSAPP_APP_SECRET = defineSecret("WHATSAPP_APP_SECRET");
const WHATSAPP_VERIFY_TOKEN = defineSecret("WHATSAPP_VERIFY_TOKEN");
// Plain config, asked for on first deploy and saved in functions/.env.<project>.
const WHATSAPP_PHONE_NUMBER_ID = defineString("WHATSAPP_PHONE_NUMBER_ID");
const GRAPH_API_VERSION = defineString("GRAPH_API_VERSION", { default: "v23.0" });
// For doctors connecting their own numbers (Embedded Signup). Both are public values, not secrets.
const META_APP_ID = defineString("META_APP_ID", { default: "" });
const META_SIGNUP_CONFIG_ID = defineString("META_SIGNUP_CONFIG_ID", { default: "" });

const directory = () =>
  new ClinicDirectory(getFirestore(), WHATSAPP_PHONE_NUMBER_ID.value().trim(), WHATSAPP_TOKEN.value().trim());
const storeFor = (route: Route) => new FirestoreStore(getFirestore(), route.clinicId);
const messengerFor = (route: Route) => new CloudApiMessenger(route.phoneNumberId, route.token, GRAPH_API_VERSION.value().trim());
const metaApi = () => new MetaApi(META_APP_ID.value().trim(), WHATSAPP_APP_SECRET.value().trim(), GRAPH_API_VERSION.value().trim());

/**
 * WhatsApp webhook. Meta calls GET once to verify the URL, then POSTs every incoming message.
 * Paste this function's URL into the Meta app's WhatsApp > Configuration > Webhook.
 */
export const whatsappWebhook = onRequest(
  { secrets: [WHATSAPP_TOKEN, WHATSAPP_APP_SECRET, WHATSAPP_VERIFY_TOKEN] },
  async (req, res) => {
    if (req.method === "GET") {
      const given = String(req.query["hub.verify_token"] ?? "").trim();
      const ok = req.query["hub.mode"] === "subscribe" && given.length > 0 && given === WHATSAPP_VERIFY_TOKEN.value().trim();
      if (!ok) console.warn("Webhook verification failed: mode or verify token did not match");
      if (ok) res.status(200).send(String(req.query["hub.challenge"] ?? ""));
      else res.sendStatus(403);
      return;
    }
    if (req.method !== "POST") {
      res.sendStatus(405);
      return;
    }
    if (!verifySignature(req.rawBody, req.get("x-hub-signature-256"), WHATSAPP_APP_SECRET.value().trim())) {
      console.warn("Rejected webhook POST: bad or missing X-Hub-Signature-256 (check WHATSAPP_APP_SECRET)");
      res.sendStatus(401);
      return;
    }

    const batches = extractByNumber(req.body);
    console.log(`Webhook POST received: ${batches.reduce((n, b) => n + b.messages.length, 0)} message(s)`);
    const dir = directory();
    for (const batch of batches) {
      const route = await dir.routeFor(batch.phoneNumberId);
      if (!route) {
        console.warn(`No clinic for WhatsApp number id ${batch.phoneNumberId}; ignoring ${batch.messages.length} message(s)`);
        continue;
      }
      const s = storeFor(route);
      const wa = messengerFor(route);
      for (const m of batch.messages) {
        try {
          await handleIncoming(m, s, wa, Date.now());
          console.log(`Replied to ...${m.from.slice(-4)} (clinic ${route.clinicId ?? "original"})`);
        } catch (e) {
          console.error("Failed to handle WhatsApp message", e);
        }
      }
    }
    // Always 200 so Meta doesn't keep retrying a message we've already handled.
    res.sendStatus(200);
  },
);

/** Sends WhatsApp reminders ~24h before each appointment. */
export const sendReminders = onSchedule(
  { schedule: "every 15 minutes", timeZone: "Asia/Kolkata", secrets: [WHATSAPP_TOKEN] },
  async () => {
    let sent = 0;
    for (const route of await directory().allRoutes()) {
      try {
        sent += await sendDueReminders(storeFor(route), messengerFor(route), Date.now());
      } catch (e) {
        console.error(`Reminders failed for clinic ${route.clinicId ?? "original"}`, e);
      }
    }
    console.log(`Sent ${sent} reminder(s)`);
  },
);

/** Renews clinics' 60-day WhatsApp business tokens well before they expire. */
export const refreshWhatsAppTokens = onSchedule(
  { schedule: "every monday 03:00", timeZone: "Asia/Kolkata", secrets: [WHATSAPP_APP_SECRET] },
  async () => {
    const renewed = await refreshClinicTokens(getFirestore(), metaApi());
    console.log(`Renewed ${renewed} WhatsApp token(s)`);
  },
);

/**
 * Called by the app after sign-in: returns this person's clinic, creating one on first use
 * (or moving the original single clinic over if they're listed in it).
 */
export const myClinic = onCall({ secrets: [WHATSAPP_TOKEN] }, async (req) => {
  if (!req.auth) throw new HttpsError("unauthenticated", "Please sign in first");
  const t = req.auth.token;
  const data = (req.data ?? {}) as { clinicName?: string; doctorName?: string };
  const { clinicId, clinic } = await directory().clinicForUser(
    { uid: req.auth.uid, email: t.email, emailVerified: t.email_verified === true, phone: t.phone_number },
    { clinicName: data.clinicName, doctorName: data.doctorName },
  );
  return {
    clinicId,
    clinicName: clinic.clinicName ?? "",
    whatsappNumber: clinic.whatsapp?.displayPhone ?? "",
    whatsappConnected: !!clinic.whatsapp?.phoneNumberId,
  };
});

/** Called by the app's Connect WhatsApp button: returns the signup page link for this doctor's clinic. */
export const startWhatsAppSignup = onCall({ secrets: [WHATSAPP_TOKEN] }, async (req) => {
  if (!req.auth) throw new HttpsError("unauthenticated", "Please sign in first");
  const t = req.auth.token;
  const dir = directory();
  const { clinicId } = await dir.clinicForUser(
    { uid: req.auth.uid, email: t.email, emailVerified: t.email_verified === true, phone: t.phone_number }, {},
  );
  const session = await dir.createSignupSession(clinicId, req.auth.uid);
  const host = `https://${process.env.GCLOUD_PROJECT}.web.app`;
  return { url: `${host}/connect.html?s=${session}` };
});

/** Public settings the signup page needs to open Meta's popup (served via Firebase Hosting at /api/signup-config). */
export const signupConfig = onRequest(async (_req, res) => {
  res.json({ appId: META_APP_ID.value().trim(), configId: META_SIGNUP_CONFIG_ID.value().trim(), graphVersion: GRAPH_API_VERSION.value().trim() });
});

/** Receives the result of Meta's popup from the signup page (served via Firebase Hosting at /api/signup-complete). */
export const completeWhatsAppSignup = onRequest(
  { secrets: [WHATSAPP_TOKEN, WHATSAPP_APP_SECRET] },
  async (req, res) => {
    if (req.method !== "POST") {
      res.sendStatus(405);
      return;
    }
    const body = (req.body ?? {}) as { session?: string; code?: string; wabaId?: string; phoneNumberId?: string };
    if (!body.session || !body.code) {
      res.status(400).json({ error: "Missing session or code" });
      return;
    }
    try {
      const { displayPhone } = await directory().completeSignup(metaApi(), {
        sessionId: body.session,
        code: body.code,
        wabaId: body.wabaId,
        phoneNumberId: body.phoneNumberId,
      });
      res.json({ ok: true, displayPhone });
    } catch (e) {
      console.error("WhatsApp signup failed", e);
      res.status(400).json({ error: e instanceof Error ? e.message : "Signup failed" });
    }
  },
);
