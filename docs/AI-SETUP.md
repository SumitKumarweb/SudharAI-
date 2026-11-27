# Turning on the real AI (Gemini) in SudharAI

The app never talks to Gemini directly. The phone calls **your backend**, and the backend calls Gemini with a key that stays on the server. To turn AI on you need: a Gemini key → the backend deployed with that key → an app build that points to that backend.

```
Android app  ──HTTPS──▶  Next.js backend (Vercel)  ──▶  Gemini API
 (no key)                 GEMINI_API_KEY lives here       + MongoDB Atlas
```

## 1. Get a Gemini API key
1. Open https://aistudio.google.com → sign in → **Get API key** → **Create API key**.
2. Turn on billing for that Google Cloud project if you expect real traffic (the free tier has low rate limits).
3. Copy the key. Never put it in the Android app or in git.

## 2. Database
1. https://cloud.mongodb.com → free M0 cluster → Database Access: create a user → Network Access: allow `0.0.0.0/0` (Vercel has changing IPs).
2. Copy the connection string (`mongodb+srv://...`).

## 3. Deploy the backend on Vercel
1. https://vercel.com → **Add New → Project** → import `SumitKumarweb/SudharAI-` → **Root Directory: `backend`**.
2. Add these Environment Variables (Production):

| Name | Value |
|---|---|
| `MONGODB_URI` | your Atlas string |
| `MONGODB_DB` | `sudharai` |
| `JWT_SECRET` | 64 random chars (see below) |
| `ADMIN_JWT_SECRET` | another 64 random chars |
| `GOOGLE_WEB_CLIENT_ID` | OAuth **Web** client ID (Google Cloud → Credentials) |
| `GEMINI_API_KEY` | the key from step 1 |
| `PRIMARY_AI_MODEL` | `gemini-3.5-flash-lite` |
| `ESCALATION_AI_MODEL` | `gemini-3.8-flash` |
| `AI_MOCK` | `false` |
| `CRON_SECRET` | 32+ random chars (enables the daily CA job) |
| `PLAY_PACKAGE_NAME` | `com.sudharai.app` |

Random secret: `node -e "console.log(require('crypto').randomBytes(32).toString('hex'))"`

3. Deploy. Then from your PC, inside `backend/`, run once with the same `MONGODB_URI` in `.env.local`:
   ```
   npm install
   npm run db:init     # indexes (run again after every update)
   npm run db:seed     # 50 SSC questions + admin account
   ```
4. Check: open `https://<your-app>.vercel.app/api/health` → should say ok. Admin panel: `/admin/login`.

In production `AI_MOCK` is ignored and the real model is always used. Locally (`npm run dev`) you can keep `AI_MOCK=true` to test for free.

## 4. Point the app at the backend
Release builds always use the real backend. In `android/local.properties` (not committed):
```
RELEASE_BASE_URL=https://<your-app>.vercel.app/
GOOGLE_WEB_CLIENT_ID=<same Web client ID>
# For a debug APK that talks to the real server instead of demo data:
DEMO_MODE=false
DEBUG_BASE_URL=https://<your-app>.vercel.app/
```
For the GitHub Actions APK, add these as repository **Secrets/Variables** and pass them into the build, or build locally with `./gradlew assembleRelease`.

Google login also needs the Android OAuth client (package `com.sudharai.app` + your signing SHA-1) in the same Google Cloud project.

## 5. What uses AI
| Feature | Where | Model |
|---|---|---|
| Photo doubt solve | `/api/app/doubts` | primary, escalates on bad output |
| Doubt chat | `/api/app/doubts/chat` | primary |
| Explain step easier | `/api/app/doubts/explain-easier` | escalation |
| Daily current affairs | `/api/cron/ca-daily` (7:00 IST) | primary |
| Admin: CA draft, PYQ twins | admin panel | primary |

All answers follow the user's language (Hinglish / English) via the `x-app-lang` header.

## 6. Daily current affairs
* `backend/vercel.json` schedules `/api/cron/ca-daily` at 01:30 UTC (7:00 IST). Vercel sends `CRON_SECRET` automatically.
* Sources are set in **Admin → Settings → Current affairs** (PIB and RBI on by default). Only official domains are used, and every item links to its source.
* **Auto-publish** is on by default. Turn it off to review each day's capsule in **CA Studio** first.
* **CA Studio → Fetch now** runs the job immediately, which is useful the first time.
* User reports show up in CA Studio. Fix the item, then click **Resolve** and every reporter gets a notification.

## 7. Cost control
* Free users: 3 photo doubts and 10 chat messages a day. Pro: 30 photos, 200 chats.
* Solved photo questions are cached, so repeats cost nothing.
* Admin → Overview shows AI spend. Set a budget alert in Google Cloud Billing.
* Check model prices on https://ai.google.dev/gemini-api/docs/pricing and update `PRIMARY_PRICE_*` / `ESCALATION_PRICE_*`.
