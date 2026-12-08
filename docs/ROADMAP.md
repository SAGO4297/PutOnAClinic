# Architecture and phased plan

## Target architecture

```
 ┌──────────────── Android app (Kotlin, Compose) ─────────────────┐
 │  UI screens ──► ViewModels ──► Room (on-device SQLite)          │
 │                                   ▲                             │
 │                                   │ Phase 2: sync               │
 └───────────────────────────────────┼─────────────────────────────┘
                                     │ HTTPS + push (FCM)
 ┌───────────────────────────────────┴─────────────────────────────┐
 │  Phase 2 backend (small, serverless)                            │
 │   • Webhook endpoint for WhatsApp Cloud API (bookings)          │
 │   • Database: appointments, patients, available slots           │
 │   • Scheduled job: automatic reminders                          │
 │   • Push notification to the doctor's app on new bookings       │
 └──────────────┬───────────────────────────────┬──────────────────┘
                │                               │
      Meta WhatsApp Cloud API            SMS gateway (optional)
```

The phone stays the doctor's main tool. The backend exists only because WhatsApp delivers messages to a public HTTPS **webhook**, and automatic reminders must be sent even when the phone is off. Neither can run on a phone.

## Phase 1: Offline MVP (this PR)

Patients and contacts import, labs and invoices, income and expenses, chart with 3M/6M/1Y/All, calendar, one-tap SMS/WhatsApp reminders through the phone's own apps. No accounts or keys needed.

## Phase 2: WhatsApp booking and automatic reminders

**Booking flow**
1. A patient messages the clinic's WhatsApp Business number.
2. Meta calls our webhook. The bot replies with available slots (WhatsApp interactive list buttons, or a WhatsApp Flow form).
3. The patient picks a slot. The backend creates the appointment and creates the patient if their number is new (the same "find by phone, else create" logic the app already uses).
4. The backend sends the doctor's registered WhatsApp number a message with the patient's name and number, and pushes the booking to the app, which shows it on the calendar.

**Reminders**
- A scheduled job (for example every 15 minutes) finds appointments starting in about 24h and sends an approved WhatsApp **template** message. SMS through a gateway is optional.

**Suggested backend:** Firebase (Cloud Functions for the webhook and scheduler, Firestore for data, Firebase Auth for the doctor's login, Cloud Messaging for push). It has a free tier, no servers to manage, and good Android SDKs. Supabase (Postgres + Edge Functions) is a good alternative if SQL is preferred.

**App changes:** sign in, sync Room with the backend (backend wins for WhatsApp bookings), a "working hours / slot length" screen so the bot knows what to offer, and a push notification for new bookings.

### What Sahil needs to set up for Phase 2 (accounts and credentials)

| Item | Why | Notes |
|---|---|---|
| **Meta Business account** (business.facebook.com) | Owns the WhatsApp Business number | Business verification is needed for higher message limits. |
| **Meta developer app with the WhatsApp product** (developers.facebook.com) | Gives the Cloud API access | Provides a *test number* for free development right away. |
| **A phone number for the clinic's WhatsApp** | Patients message this number | It must **not** already be on the normal WhatsApp / WhatsApp Business app, or must be migrated off it. |
| **Permanent access token** (System User in Business Settings) | Lets the backend send messages | Keep it in the backend's secret store only, never in the app or this repo. |
| **Webhook verify token + app secret** | Meta checks our endpoint and signs every request | Backend verifies the `X-Hub-Signature-256` header. |
| **Approved message templates** | Required for reminders and doctor notifications sent outside the 24h chat window | E.g. `appointment_reminder`, `new_booking_alert`. Meta reviews them, usually quickly. |
| **Firebase project** (console.firebase.google.com) | Hosts the backend | Cloud Functions needs the pay-as-you-go (Blaze) plan, but small usage stays within free limits. |
| *(Optional)* **SMS gateway** (e.g. MSG91, Twilio) | Automatic SMS reminders | In India, business SMS needs **DLT registration** of the sender ID and templates. |

Meta charges per template message (utility/marketing); replies inside a 24h conversation the patient started are generally free. Check Meta's current WhatsApp pricing page before going live, since it changes.

## Phase 3: Nice to have

Invoices/receipts as PDF for patients, cloud backup and restore, multi-doctor clinics, prescriptions and visit notes, reports export to CSV/Excel, Play Store release (needs a Google Play developer account and an app signing key).
