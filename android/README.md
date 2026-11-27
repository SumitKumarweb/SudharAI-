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
| 1 | Open app | Animated splash (S + tick draw in, highlighter sweep), then Login |
| 2 | Tap **Continue (Demo Login)** | 4-step animated onboarding |
| 3 | Pick SSC CGL (try **Notify Me** on a locked exam), pick an exam date and daily hours, finish | Asks for notification permission, then the 10-min diagnostic |
| 4 | Answer a few, press back, **Save & Exit**, reopen from Home | Resumes where you left off |
| 5 | Submit the diagnostic | Result: ring, XP earned (+50 bonus), Concept/Calculation/Time Trap breakdown, confetti if ≥50% |
| 6 | Home | Level + XP bar, streak week dots, study time vs target, **Daily Challenge**, Today's Fix, mistake breakdown, weak topics, CA capsule, bell with unread count |
| 7 | Tap **Daily Challenge** | 5 Qs with a 3:00 countdown (pulses red under 1 min). 3+ correct in time → "+50 XP", card shows done |
| 8 | Do **Today's Fix** (10 Qs) | Overall time shown in the timer chip; free result = basic score + Pro upsell |
| 9 | Start another drill | "Pro Feature" (free = 10 practice Qs/day) |
| 10 | **Practice → Mock** | Phone rotates to landscape: overall countdown, section tabs, question palette, Mark for review, Save & Next. Back to portrait after submit |
| 11 | Bell icon → **Notifications** | Filters, unread dots, Mark all read. Tapping a result opens Practice |
| 12 | **Doubts → Photo** → crop a printed question | 3 Hinglish steps, Explain step easier, short trick, quota chip. **Is question pe chat me poocho** opens Chat |
| 13 | **Doubts → Chat** | Suggestion chips, typing dots, numbered steps; camera button sends a photo into the chat. Free = 10 msgs/day |
| 14 | Photo with no text | "Photo padh nahi paye", quota not deducted |
| 15 | **Profile** | Plan card, level, badges, weekly study chart, subject accuracy |
| 16 | **Settings → Appearance** | System (default, follows phone) / Light / Dark switch instantly |
| 17 | Settings → reminders | Study reminder time picker, streak reminder (21:00 if not studied), CA alerts |
| 18 | Profile → **Pro Pass (Demo)** | "Pro Pass active" + a PRO notification, 30 doubts/day, unlimited chat |
| 19 | Report a question | Reason picker → confirmation; unlocks the "Report hero" badge |
| 20 | Settings → **Reset demo data** | Fresh free user again |
| 21 | Airplane mode during practice (real backend only) | Amber offline banner; graded locally, synced later |

Tip: on the emulator, drag an image with a printed question onto the window to add it to the gallery, then use Gallery in the cropper.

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

## Fonts
Bricolage Grotesque and Plus Jakarta Sans are bundled in `res/font/`. Both are licensed under the SIL Open Font License 1.1, which allows bundling in apps.
