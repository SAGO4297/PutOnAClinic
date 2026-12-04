# PutOnAClinic

An Android app for doctors to run a small clinic from their phone: patients, appointments, lab invoices, expenses, income and reminders.

> Status: **Phase 1 MVP**. Everything works offline and data stays on the phone. WhatsApp booking and automatic reminders arrive in Phase 2 (see [docs/ROADMAP.md](docs/ROADMAP.md)).

## What's in the MVP

| Area | What you can do |
|---|---|
| **Home** | Today's appointments, income / expenses / net totals, and an income-vs-expenses bar chart with **3M · 6M · 1Y · All** toggles. Lab invoices count as expenses. |
| **Calendar** | Month view with dots on busy days, day agenda, book / edit / complete / cancel appointments. Typing a new name + number when booking **creates the patient automatically**. |
| **Reminders** | One tap on an appointment opens **SMS** or **WhatsApp** with a filled-in reminder; you just press Send. The message template is editable in Settings. |
| **Patients** | Add / edit / search, call or WhatsApp in one tap, and **bulk import from the phone's contacts** (pick all or some; numbers already saved are skipped). |
| **Labs** | Lab contacts, per-lab invoices (amount, date, invoice #, patient, paid / due) with totals and outstanding dues. |
| **Finance** | Income and expense entries with quick categories. |
| **Settings** | Doctor & clinic name, doctor's WhatsApp number (used in Phase 2), default country code, currency symbol, reminder template. |

## Tech stack

- **Kotlin + Jetpack Compose (Material 3)**: Google's current, recommended way to build native Android UI.
- **Room (SQLite)** for local storage. Money is stored in paise/cents (whole numbers) so totals never drift.
- **Navigation Compose**, **ViewModel + Kotlin Flow** for screens that update live when data changes.
- No DI framework yet (a small `AppContainer` class) to keep the code easy to follow.
- The chart is drawn directly with Compose `Canvas`, so there is no chart library to keep up to date.

Why native Kotlin rather than Flutter: the app leans on Android-specific features (contacts, SMS / WhatsApp intents, and in Phase 2 push notifications and background reminders), and Android is the only target for now. If an iPhone version becomes important later, the Phase 2 backend is shared, and only the UI would need a second client (or a Kotlin Multiplatform move).

## Getting the app onto a phone (no Android Studio needed)

Every push and pull request is built by GitHub Actions (`.github/workflows/android.yml`).

1. Open the repo on GitHub → **Actions** → the latest **Android build** run.
2. Download the **putonaclinic-debug-apk** artifact (a zip) and unzip it.
3. Copy the `.apk` to an Android phone (8.0 or newer) and open it. Android will ask you to allow installing from that source. This is normal for apps that are not from the Play Store.

## Building locally (optional)

1. Install [Android Studio](https://developer.android.com/studio) (it bundles the JDK and Android SDK).
2. **File → Open** this folder, wait for Gradle sync, then press **Run** with a phone connected (USB debugging on) or an emulator.

Command line, with the Android SDK installed: `./gradlew testDebugUnitTest assembleDebug`

## Project layout

```
app/src/main/java/com/putonaclinic/app/
  data/       Room entities, DAOs, database, settings, contacts reader
  domain/     Pure Kotlin logic: money, phone numbers, monthly chart buckets, reminder text (unit tested)
  ui/         One package per screen: dashboard, calendar, patients, labs, finance, settings
  util/       SMS / WhatsApp / dialer intents, date helpers
docs/ROADMAP.md   Architecture and phased plan, including what accounts Phase 2 needs
```

## Privacy note

Patient data is health data. In Phase 1 it never leaves the phone (Android backup is disabled for the app). Never commit real patient data or API keys to this repository, especially while the repo is public.
