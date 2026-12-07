# Phase 2 setup: WhatsApp booking and automatic reminders

The backend in `backend/` is a small set of Firebase Cloud Functions:

| Function | What it does |
|---|---|
| `whatsappWebhook` | Meta sends every WhatsApp message here. The bot offers free days, then times, books the slot, saves the patient (created if new), confirms to the patient and alerts the doctor's WhatsApp with name and number. |
| `sendReminders` | Runs every 15 minutes and sends a WhatsApp reminder about 24 hours before each appointment. |

Data lives in Firestore: `settings/clinic`, `patients/{number}`, `appointments/{slot}`.
The Android app does not read it yet. That's the next step (it needs the Firebase project below).

Everything below needs **your** accounts, so I can't do it for you. Rough time: 1 to 2 hours, plus waiting for Meta's template approval.

## 1. Firebase project (the server)

1. Go to <https://console.firebase.google.com> → **Add project** (e.g. `putonaclinic`). Google Analytics is optional.
2. **Build → Firestore Database → Create database**, production mode, location **asia-south1 (Mumbai)**.
3. Upgrade to the **Blaze (pay as you go)** plan. Cloud Functions require it, but a single clinic stays well within the free monthly allowance. Set a **budget alert** (e.g. ₹500) under Google Cloud Billing so you're never surprised.
4. On your computer install Node.js 22 (<https://nodejs.org>) and then the Firebase CLI: `npm install -g firebase-tools`, then `firebase login`.

## 2. Meta / WhatsApp (the messaging)

1. Create a **Meta Business portfolio** at <https://business.facebook.com> if you don't have one.
2. At <https://developers.facebook.com> → **My Apps → Create app** → type **Business** → add the **WhatsApp** product.
3. In **WhatsApp → API Setup** you get a free **test number** and can add up to 5 recipient numbers (add your own phone). Note the **Phone number ID**.
4. **Permanent token**: Business Settings → Users → **System users** → add one (Admin) → **Generate token** for your app with permissions `whatsapp_business_messaging` and `whatsapp_business_management`. Copy it once; treat it like a password.
5. **App secret**: App settings → Basic → App secret.
6. **Verify token**: make up any long random string (e.g. from a password manager). You'll type it in two places.
7. **Message templates** (WhatsApp Manager → Message templates → Create, category **Utility**, language English):
   - Name `appointment_reminder`, body:
     `Hello {{1}}, this is a friendly reminder of your appointment at {{2}} on {{3}} at {{4}}. Please arrive 10 minutes early. If you need to reschedule, simply reply to this message and we will help you.`
   - Name `new_booking_alert`, body:
     `Hello Doctor, a new appointment has been booked through WhatsApp. Patient name: {{1}}. Phone number: {{2}}. Appointment time: {{3}}. The patient has been added to your contacts in the app.`
     (Meta rejects templates that are short for their number of variables, so keep the extra words.)
   Approval is usually quick. Until approved, bookings still work; only the doctor alert and reminders fail (and are logged).
8. Later, for real patients: add the clinic's own number (it must not be active on the normal WhatsApp app), and complete business verification to lift messaging limits.

Meta charges per template message (reminders and doctor alerts). Replies inside a chat the patient started are free. Check Meta's current pricing page for India before going live.

## 3. Deploy

```bash
cd backend
cp .firebaserc.example .firebaserc        # put your Firebase project id in it
cd functions && npm install && npm test && cd ..
firebase functions:secrets:set WHATSAPP_TOKEN         # paste the permanent token
firebase functions:secrets:set WHATSAPP_APP_SECRET    # paste the app secret
firebase functions:secrets:set WHATSAPP_VERIFY_TOKEN  # paste your verify token
firebase deploy --only functions,firestore            # asks for WHATSAPP_PHONE_NUMBER_ID on first run
```

The deploy prints the `whatsappWebhook` URL.

## 4. Connect the webhook

Meta app → **WhatsApp → Configuration → Webhook → Edit**: paste the URL and your verify token → **Verify and save** → under webhook fields, subscribe to **messages**.

## 5. Clinic settings

In the Firebase console → Firestore, create document `settings/clinic` (all fields optional; defaults shown):

| Field | Example | Meaning |
|---|---|---|
| `clinicName` | `Sunrise Clinic` | Shown to patients |
| `doctorName` | `Dr. Godse` | Shown in confirmations |
| `doctorWhatsApp` | `+919876543210` | Receives new-booking alerts |
| `timeZone` | `Asia/Kolkata` | |
| `slotMinutes` | `15` | Appointment length |
| `bookingDaysAhead` | `7` | |
| `minNoticeMinutes` | `60` | |
| `workingHours` | map `"1"` (Mon) … `"7"` (Sun) → array of `{start: "10:00", end: "13:00"}` | Missing day = closed. Default: Mon–Fri 10–1 & 5–8, Sat 10–1 |
| `closedDates` | `["2026-12-25"]` | Holidays |
| `templateLanguage` | `en` | Must match the templates' language |

## 6. Try it

From a phone you added as a test recipient, message the test number "Hi". You should get a list of days, then times; pick one and you get a confirmation, and `doctorWhatsApp` gets the alert. Logs: Firebase console → Functions → Logs.

## 7. Show WhatsApp bookings in the app's calendar

The app signs in to Firebase and syncs the `appointments` collection both ways. WhatsApp bookings appear in the calendar, and appointments added in the app block those slots for WhatsApp.

1. **Firebase config for the APK.** `google-services.json` is not committed because this repo is public. Add it as a GitHub secret instead: repo **Settings → Secrets and variables → Actions → New repository secret**, name `GOOGLE_SERVICES_JSON`, value = the whole contents of the file. The next CI build makes an APK with sync switched on. Builds without the secret still work, offline only.
2. **Doctor's sign-in.** Firebase console → **Build → Authentication → Get started → Email/Password → Enable** (leave "Email link" off). Then **Users → Add user** with the doctor's email and a password. Copy the new user's **User UID**.
3. **Allow that account.** In Firestore, open `settings/clinic` and add a field `staffUids` of type **array**, with the UID as a string item. Only listed accounts can read or write clinic data.
4. **Deploy the rules:** from `backend/`, run `firebase deploy --only firestore:rules`.
5. **In the app:** Settings → WhatsApp bookings sync → sign in. Bookings from the last 30 days onward appear in the calendar. If it says the account isn't allowed, check step 3 and tap **Try again**.

Note: appointments added in the app also get the automatic WhatsApp reminder the day before (a template message, which Meta charges for).

## Security notes

- Tokens live only in Google Secret Manager. Never put them in the app or in this repo (it's public).
- The webhook rejects any request without a valid Meta signature.
- Firestore rules currently deny all client access; only the backend can read/write. The app-sync step will open read/write to the signed-in doctor only.
