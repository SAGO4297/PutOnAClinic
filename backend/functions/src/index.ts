import { initializeApp } from "firebase-admin/app";
import { getFirestore } from "firebase-admin/firestore";
import { defineSecret, defineString } from "firebase-functions/params";
import { onRequest } from "firebase-functions/v2/https";
import { onSchedule } from "firebase-functions/v2/scheduler";
import { setGlobalOptions } from "firebase-functions/v2";
import { handleIncoming } from "./booking";
import { extractMessages } from "./webhookPayload";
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

const store = () => new FirestoreStore(getFirestore());
const messenger = () =>
  new CloudApiMessenger(WHATSAPP_PHONE_NUMBER_ID.value().trim(), WHATSAPP_TOKEN.value().trim(), GRAPH_API_VERSION.value().trim());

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

    const messages = extractMessages(req.body);
    console.log(`Webhook POST received: ${messages.length} message(s)`);
    const s = store();
    const wa = messenger();
    for (const m of messages) {
      try {
        await handleIncoming(m, s, wa, Date.now());
        console.log(`Replied to ...${m.from.slice(-4)}`);
      } catch (e) {
        console.error("Failed to handle WhatsApp message", e);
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
    const sent = await sendDueReminders(store(), messenger(), Date.now());
    console.log(`Sent ${sent} reminder(s)`);
  },
);
