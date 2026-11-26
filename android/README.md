# SudharAI — Android App (Kotlin + Jetpack Compose)

## Run it in demo mode (no backend needed)

Debug builds start in **demo mode**. A fake backend runs inside the app with dummy SSC content. It follows the same rules as the real server: SSC marking (+2 / −0.5), the mistake classifier, daily quotas that reset at IST midnight, Free vs Pro gating, and a simulated purchase.

1. Install **Android Studio** (Ladybug or newer).
2. **File → Open →** this `android/` folder. Let Gradle sync; it downloads the Android SDK pieces it needs.
3. Start an emulator (Pixel, API 30+), or plug in a phone with USB debugging on.
4. Press **Run ▶**.

No `local.properties` setup is needed for demo mode.

### Dummy content included
- **50 SSC-style questions** (original, not copied PYQs): Quant 16, Reasoning 12, English 10, GA 12, each with a Hinglish explanation and a target time.
- A **15-question diagnostic** (5 Quant, 4 Reasoning, 3 English, 3 GA), 10 minutes.
- **3 mocks:** two free sample mini-mocks (20 Qs, 15 min) and one Pro-only full mock (50 Qs).
- A **current affairs capsule:** sample headlines marked `[Sample]` with real Static GK notes.
- **Snap Doubt:** canned 3-step Hinglish solutions picked using on-device OCR text.

## Test checklist (full flow)

| # | Do this | Expect |
|---|---|---|
| 1 | Open app | "Preparing your study sheet..." then Login |
| 2 | Tap **Continue (Demo Login)** | Onboarding |
| 3 | Pick SSC CGL. Try **Notify Me** on Banking | Locked exams show a "Coming Soon" badge |
| 4 | Pick a date and hours, then **Start 10-Min Diagnostic** | 15 questions, 10:00 countdown, per-question timer |
| 5 | Answer a few, press back, choose **Save & Exit**, reopen the diagnostic from Home | Resumes where you left off (auto-save) |
| 6 | Submit | Diagnosis Card: marks /30, accuracy, Concept/Calculation/Time Trap bars, weak topics, solutions |
| 7 | Home | Days-to-exam, streak, Today's 10-Min Fix for your weakest topic, weakness strip, CA capsule (tap to expand Static GK) |
| 8 | Do **Today's Fix** (10 Qs) | Free result shows a basic score plus a "Full error classification Pro me" upsell |
| 9 | Start another drill | Blocked: "Pro Feature" (free = 10 practice Qs/day) → Upgrade goes to Profile |
| 10 | **Practice → Mock Lab** | 2 free mocks, Full mock shows a PRO lock |
| 11 | **Snap Doubt** → photo of a printed maths question (e.g. a train or % question) → crop | 3 Hinglish steps, **Explain Step Easier**, short trick, quota chip 1/3 |
| 12 | Snap 3 more | 4th attempt: "Aaj ka limit khatam" + Upgrade |
| 13 | Snap a photo with no text | "Photo padh nahi paye", quota **not** deducted |
| 14 | **Profile → Pro Pass Monthly (Demo)** | Simulated purchase → "Pro Pass active!", 30 doubts/day, full analytics, Pro mock unlocked |
| 15 | Any question → **Report Question** | Reason picker (Incorrect / Typo / Out of syllabus) → confirmation |
| 16 | Profile → **Reset demo data** | Back to a fresh Free user, so you can test again |
| 17 | Airplane mode during a practice test, then submit | Amber offline banner. Answers are graded locally and synced later. (Real-backend mode only; the demo backend never goes offline.) |

Tip: on the emulator, drag an image with a printed question onto the emulator window to add it to the gallery, then use the Gallery option in the cropper.

## Switch to the real backend later

Copy `local.properties.example` to `local.properties` and set:
```
DEMO_MODE=false
GOOGLE_WEB_CLIENT_ID=<OAuth *Web* client ID from Google Cloud>
DEBUG_BASE_URL=http://10.0.2.2:3000/    # Next.js running on your PC
```
Release builds always use the real backend (`DEMO_MODE` is forced off).

## Structure
```
app/src/main/java/com/sudharai/app/
  SudharApp.kt            AppContainer (manual DI): demo or real API
  core/                   Grading (classifier + SSC marking), image compression + ML Kit OCR, connectivity
  data/remote/            Retrofit API, DTOs (contract v2), token refresh, error mapping
  data/local/             DataStore session, Room (offline cache, pending sync, test auto-save)
  data/demo/              FakeApiService + DemoContent (50 Qs) + canned doubt solutions
  data/repo/              Auth / Study / Doubt repositories
  billing/                Google Play Billing (server-verified) + demo purchase
  sync/                   WorkManager job for answers submitted offline
  ui/                     launch, auth+onboarding, test runner + diagnosis card, home, practice, doubt, profile
```

## Notes
- **minSdk 26** (Android 8+), target 35. The release build uses R8 shrinking.
- Not wired yet: FCM push notifications (needs `google-services.json`), Play Integrity, and SSL pin values (placeholders in `res/xml/network_security_config.xml`). These are for the production phase.
