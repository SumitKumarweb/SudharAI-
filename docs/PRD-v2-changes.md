# SudharAI — PRD v2: what changed and why

This file lists every fix made to the two original PRDs (App PRD and Admin Panel PRD), as built in this repo. Where v1 and this file disagree, this file and the code are the source of truth.

## 1. Naming and scope
| Item | v1 | v2 |
|---|---|---|
| Product name | "SudharAI" in the text, "SarkariEdge AI" / "PakkaRank / TayyariFix" in file names | **SudharAI** everywhere |
| Exam codes | `"SSC CGL"` (app PRD) vs `"SSC_CGL"` (admin PRD) | **`SSC_CGL`, `SSC_CHSL`**; locked: `BANKING`, `RAILWAYS`, `UPSC`, `STATE_PSC` |
| Payments | Phase 3 said "Razorpay/UPI"; §9 said Play Billing | **Google Play Billing only** for in-app Pro. Manual UPI is recorded by an admin through the same `entitlementService`. |
| Models | `gemini-2.0-flash-lite` / `2.0-flash` (admin PRD) | `PRIMARY_AI_MODEL=gemini-3.5-flash-lite`, `ESCALATION_AI_MODEL=gemini-3.8-flash` (env-configurable; both are listed on Google's model page) |

## 2. Security fixes
1. **No `userId` in any request body or URL.** The user always comes from the Bearer token (`requireUser`). v1's `/api/dashboard/[userId]` and body `userId` let anyone read or spend another user's data.
2. **Atomic doubt quota.** A single `findOneAndUpdate({doubtsUsedToday: {$lt: limit}}, {$inc: 1})` with a lazy IST reset. The quota is refunded on an unreadable photo, an AI timeout, or a cache hit.
3. **Explain-easier looks up the step on the server** from `doubtId` + `stepNumber`. The client can't send arbitrary text to the more expensive model.
4. **Tokens:** a 1-hour access JWT (`sid` claim) plus a rotating refresh token stored only as SHA-256. `401 TOKEN_EXPIRED` → the app refreshes automatically.
5. **Single-device lock:** `409 SESSION_MOVED_TO_ANOTHER_DEVICE` (v1 said "401/409"). Max 2 device switches per IST day; an admin can reset this.
6. **Blocked:** `403 ACCOUNT_BLOCKED` on the very next request; the refresh token is wiped.
7. **Play Billing:** the purchase token is verified with the Android Publisher API, must not belong to another user, and must match `obfuscatedAccountId = sha256(userId)`. It is acknowledged on the server. Unique index on `purchaseToken`. Uses an `Idempotency-Key` (v1 indexed `playPurchaseToken` while the schema said `purchaseToken`).
8. **Admins** are a separate `admins` collection (bcrypt factor 12 for password and PIN), with an 8-hour JWT in an httpOnly SameSite=strict cookie. Every write goes to `admin_audit_logs` with the IP.
9. Rate limits per IP and per user: auth 15/min, AI 8/min, read 60/min, payment 3/min. Responses are `429` with `Retry-After`.

## 3. Architecture fixes
1. **Photo cache could never hit in v1.** v1 hashed the question text before calling Gemini, but for photos the text only exists after Gemini. Fix: the app runs free on-device **ML Kit OCR** and sends `ocrText`. The server hashes it and checks `doubt_cache` before any AI call. On a miss, Gemini reads the image and the solution is stored under both hashes (the OCR text hash and the Gemini-extracted text hash). Normalisation strips spacing, numbering and unicode-operator differences.
2. **Missing collections defined:** `doubt_cache` (`hashes[]` unique), `doubts` (90-day TTL), `ai_usage_logs` (90-day TTL), `test_sessions` (30-day TTL), `mocks`, `admins`, `admin_audit_logs`, `question_reports`, `idempotency_keys` (24h TTL), `deletion_requests`.
3. **One API.** v1 had two conflicting endpoint lists. v2 uses `/api/app/*` for the app and `/api/admin/*` for admin only.
4. **Diagnostic and mocks withhold answers** until they are submitted. Grading always uses the answers stored in the database, never the client's. Practice items include answers so the app can grade offline. Offline submissions are idempotent via `clientSubmissionId`.
5. **Startup order:** `/api/health` (no DB, for Render cold start) → `/api/app/config` → Maintenance (503) → Force update (`426 UPGRADE_REQUIRED` when the `x-app-version` header is below the minimum) → soft update banner.
6. **Config read failure** falls back to the last known config instead of failing every request.

## 4. Logic fixes
| Item | v1 | v2 |
|---|---|---|
| Diagnostic example | `score: 18` with 15 Qs and 60% accuracy | **SSC marking +2 / −0.5**: `score` in marks, `maxScore` 30, `accuracy` = correct ÷ attempted |
| Error tags overlapped | Time Trap and Concept Gap both matched "wrong + slow" | Precedence: **SKIPPED → TIME_TRAP (>1.4× target) → NONE (correct) → CALCULATION_TRAP (wrong, <0.5× target) → CONCEPT_GAP**. Same code on app and server, with tests. |
| Study hours | slider 1–12, schema 1–16 | **1–12** in both |
| `attempts.sessionType` | no MOCK value | `DIAGNOSTIC`, `DAILY_FIX`, `WEAK_DRILL`, `MOCK` (+ `SKIPPED` tag) |
| Free plan limits | stated in the matrix only | Enforced on the server: 3 doubts/day, 10 practice Qs/day, 1 diagnostic, sample mocks only, basic score (no error classification) |
| Steps format | `step1/step2/step3` keys | `steps: string[]` (exactly 3) |
| Time-trap tuning | not wired | Admin Settings → per-topic target times, applied when serving and grading |

## 5. Content and compliance
- **Current affairs grounding:** the CA prompt may only restate facts from the editor's bullets. The editor reviews every item before publishing. v1 described The Hindu as an "official government portal"; v2 uses PIB and other official sources, and editors paste summaries in their own words (copyright).
- **Static GK notes** come from the model's general knowledge, so the CA Studio UI flags them for verification.
- Legal pages: `/privacy`, `/terms`, `/delete-account` (web deletion request form plus in-app `DELETE /api/app/account`). They are templates and need a lawyer's review.

## 6. Not built yet (explicit)
- FCM push notifications ("Publish" returns `pushNotification: "skipped: FCM not configured"`). Needs a Firebase project and `google-services.json`.
- Play Integrity API and SSL pin values (placeholders in `network_security_config.xml`).
- Play Real-Time Developer Notifications (renewals, cancellations). Expiry currently comes from verify time; add an RTDN webhook before launch.
- Backlog Recovery Planner (Phase 2), monthly CA PDFs.
- The rate limiter is in-memory (fine for one Render instance; use Redis if you scale out).

## v2.1 — UI redesign + engagement (Nov 2026)
- New look: notebook-paper theme, ink buttons, marigold highlighter accent; System/Light/Dark theme in Settings (default follows the phone).
- Animated splash and 4-step onboarding.
- Dashboard: level/XP, streak week, study time vs target, daily challenge, mistake breakdown.
- Gamification: +2 XP per attempt, +10 per correct, +50 for the daily challenge (3/5 correct in 3 min), +50 for the first diagnostic. Level L starts at 50·L·(L−1) XP.
- Notifications inbox with server-generated items, plus local daily reminders (study time, streak at 21:00, morning inbox check).
- Mock tests run in landscape with an overall countdown, section tabs, palette, and mark-for-review.
- Doubts: Photo + Chat. Chat has its own quota (free 10/day, Pro 200/day), replays only the last 6 turns, and is refunded on AI failure.
- Profile: badges, weekly study chart, subject accuracy.
