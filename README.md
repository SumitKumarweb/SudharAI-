# SudharAI — AI Govt Exam Mentor (SSC CGL / CHSL)

| Folder | What | Start here |
|---|---|---|
| `android/` | Kotlin + Jetpack Compose app. Debug builds run in **demo mode** (built-in fake backend, 50 SSC questions), so no server is needed. | `android/README.md` |
| `backend/` | Next.js 15: Android API + admin panel + legal pages, MongoDB, Gemini | `backend/README.md` |
| `docs/PRD-v2-changes.md` | Every fix made to the original App PRD + Admin PRD | — |

Suggested order: run the app in demo mode → set up MongoDB Atlas and run the backend with `AI_MOCK=true` → set `DEMO_MODE=false` in the app → add a Gemini key → set up Play Billing.

**Turn on the real AI:** see [`docs/AI-SETUP.md`](docs/AI-SETUP.md).
