// Centralised, validated environment config. Read lazily so `next build` works without secrets.
const isProd = process.env.NODE_ENV === "production";

function req(name: string): string {
  const v = process.env[name];
  if (!v) throw new Error(`Missing env var ${name}`);
  return v;
}

export const env = {
  isProd,
  get mongoUri() { return req("MONGODB_URI"); },
  get mongoDb() { return process.env.MONGODB_DB || "sudharai"; },
  get jwtSecret() {
    const s = req("JWT_SECRET");
    if (s.length < 32) throw new Error("JWT_SECRET must be at least 32 chars");
    return new TextEncoder().encode(s);
  },
  get adminJwtSecret() {
    const s = req("ADMIN_JWT_SECRET");
    if (s.length < 32) throw new Error("ADMIN_JWT_SECRET must be at least 32 chars");
    return new TextEncoder().encode(s);
  },
  get googleClientId() { return req("GOOGLE_WEB_CLIENT_ID"); },
  get geminiKey() { return process.env.GEMINI_API_KEY || ""; },
  get primaryModel() { return process.env.PRIMARY_AI_MODEL || "gemini-3.5-flash-lite"; },
  get escalationModel() { return process.env.ESCALATION_AI_MODEL || "gemini-3.8-flash"; },
  /** Fake AI is allowed only outside production, or when no key is configured in dev. */
  get aiMock() {
    if (isProd) return false;
    return process.env.AI_MOCK === "true" || !process.env.GEMINI_API_KEY;
  },
  price(model: "PRIMARY" | "ESCALATION") {
    const n = (k: string, d: number) => Number(process.env[k] ?? d);
    return model === "PRIMARY"
      ? { inPerM: n("PRIMARY_PRICE_IN", 0.3), outPerM: n("PRIMARY_PRICE_OUT", 2.5) }
      : { inPerM: n("ESCALATION_PRICE_IN", 0.3), outPerM: n("ESCALATION_PRICE_OUT", 2.5) };
  },
  /** Shared secret for scheduled jobs (Vercel Cron sends it as "Authorization: Bearer <CRON_SECRET>"). */
  get cronSecret() { return process.env.CRON_SECRET || ""; },
  get playPackage() { return process.env.PLAY_PACKAGE_NAME || "com.sudharai.app"; },
  get playServiceAccount() { return process.env.PLAY_SERVICE_ACCOUNT_JSON || ""; },
  get playVerifyMock() { return !isProd && process.env.PLAY_VERIFY_MOCK === "true"; },
};

export const LIMITS = {
  FREE_DOUBTS_PER_DAY: 3,
  PRO_DOUBTS_PER_DAY: 30,
  FREE_PRACTICE_PER_DAY: 10,
  FREE_CHAT_PER_DAY: 10,
  PRO_CHAT_PER_DAY: 200,
  CHALLENGE_QUESTIONS: 5,
  CHALLENGE_SECONDS: 180,
  FREE_SAMPLE_MOCKS: 2,
  DEVICE_SWITCHES_PER_DAY: 2,
  ACCESS_TOKEN_TTL_SEC: 60 * 60,
  REFRESH_TOKEN_TTL_DAYS: 60,
  ADMIN_TOKEN_TTL: "8h",
  MAX_IMAGE_BYTES: 300 * 1024, // client targets <150KB; allow headroom
  MAX_TEXT_CHARS: 600,
} as const;

export const ACTIVE_EXAMS = ["SSC_CGL", "SSC_CHSL"] as const;
export const ALL_EXAMS = [
  { code: "SSC_CGL", name: "SSC CGL", active: true },
  { code: "SSC_CHSL", name: "SSC CHSL", active: true },
  { code: "BANKING", name: "Banking (IBPS / SBI)", active: false },
  { code: "RAILWAYS", name: "Railways (RRB NTPC)", active: false },
  { code: "UPSC", name: "UPSC", active: false },
  { code: "STATE_PSC", name: "State PSCs", active: false },
];
