# SudharAI — Backend + Admin Panel (Next.js 15, MongoDB, Gemini)

One Next.js app serves:
- **Android API** at `/api/app/*` (+ `/api/health`)
- **Admin panel** at `/admin`: Overview, CA Studio, Question Bank, Users & Pro, Settings, and its API at `/api/admin/*`
- **Legal pages:** `/privacy`, `/terms`, `/delete-account`

## Run locally (about 10 minutes)

1. **MongoDB Atlas:** create a free M0 cluster, add a DB user, allow your IP, and copy the connection string.
2. Set up the project:
   ```bash
   npm install
   cp .env.example .env.local      # fill MONGODB_URI, JWT_SECRET, ADMIN_JWT_SECRET, ADMIN_* values
   npm run db:init                 # indexes (unique + TTL)
   npm run db:seed                 # 50 SSC questions, diagnostic pool, 3 mocks, sample CA, first admin
   npm run dev                     # http://localhost:3000
   ```
3. Open **http://localhost:3000/admin** and log in with `ADMIN_EMAIL` / `ADMIN_PASSWORD` / `ADMIN_PIN`.

With `AI_MOCK=true` (the default when `GEMINI_API_KEY` is empty) every AI feature returns fake `[Mock AI]` output, so you can click through everything at no cost. Add a Gemini key and set `AI_MOCK=false` for real solutions.

### Connect the Android app
In `android/local.properties`:
```
DEMO_MODE=false
DEBUG_BASE_URL=http://10.0.2.2:3000/
GOOGLE_WEB_CLIENT_ID=<same value as backend GOOGLE_WEB_CLIENT_ID>
```
Google Sign-In needs an OAuth **Web** client plus an **Android** client (with your debug SHA-1) in Google Cloud Console.

## Commands
| | |
|---|---|
| `npm run dev` | dev server |
| `npm run build && npm start` | production |
| `npm test` | unit tests: classifier, SSC marking, cache-key normalisation, IST rollover, rate limiter |
| `npm run typecheck` | TypeScript |
| `npm run db:init` / `db:seed` | indexes / seed data (both safe to re-run) |

## Deploy on Render
Create a Web Service from this folder with build command `npm ci && npm run build` and start command `npm start`. Add the same env vars, with `NODE_ENV=production`, `AI_MOCK=false` and `PLAY_VERIFY_MOCK=false`; the mock flags are ignored in production anyway. The app pings `/api/health` on launch to wake a sleeping free instance. The free tier can take 30–50 seconds to wake; the app shows a "Preparing your study sheet…" screen and retries during that time.

## Play Billing setup (before charging real money)
1. In Play Console, create subscriptions `pro_monthly_99` and `pro_quarterly_249`.
2. Create a Google Cloud service account, then in Play Console → Users & permissions, grant it "View financial data" and "Manage orders and subscriptions".
3. Put its JSON key (one line) in `PLAY_SERVICE_ACCOUNT_JSON`.

## Where things are
```
src/lib/
  authGuard.ts        JWT + refresh rotation, BLOCKED (403), single-device lock (409)
  quota.ts            atomic doubt + chat quotas, free practice limit, lazy IST reset
  gamification.ts     XP, levels, badges, daily challenge rule (same as the app)
  notify.ts           in-app inbox (personal + broadcast), read state
  progress.ts         7-day study time / mistake share aggregations
  study.ts            cache-first practice + AI twins, server grading, weak topics, streak
  grading.ts          mistake classifier (same as the app's Grading.kt)
  ai/gemini.ts        JSON-mode calls, timeout, Zod validation, escalation, cost logging
  ai/prompts.ts       doubt / chat / explain-easier / PYQ twins / CA draft prompts and schemas
  services.ts         app_config, entitlementService (Play + admin), idempotency, audit
  playBilling.ts      Android Publisher verification and acknowledgement
  rateLimit.ts        tiered limits, 429 + Retry-After
src/app/api/app/*     Android endpoints
src/app/api/admin/*   admin endpoints
src/app/admin/*       admin UI
scripts/              init-db, seed (+ seed-data.json)
```
New app endpoints: `GET /api/app/notifications`, `POST /api/app/notifications/read`, `GET /api/app/profile/stats`, `POST /api/app/doubts/chat`, and `mode: "CHALLENGE"` on `/api/app/practice`. Run `npm run db:init` again after updating to create the notification indexes.

Notifications are created automatically: CA capsule published (broadcast), mock result, level up, Pro granted, and reported question fixed (admin saves with "reset reports").

See `../docs/PRD-v2-changes.md` for every change made to the original PRDs.
