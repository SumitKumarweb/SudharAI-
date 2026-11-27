import type { NextRequest } from "next/server";
import { C } from "./db";
import { ApiError, Errors, clientIp } from "./http";
import { ALL_EXAMS } from "./env";
import { isPro, doubtLimit } from "./authGuard";
import { currentQuota } from "./quota";
import { id, istDateKey } from "./util";
import type { AppConfigDoc, PaymentOrderDoc, QuestionDoc, UserDoc } from "./types";
import { levelFor } from "./gamification";
import { notify } from "./notify";

// ---------------- App config ----------------

export const DEFAULT_CONFIG: AppConfigDoc = {
  _id: "global_config",
  isMaintenanceMode: false,
  maintenanceMessage: "Server maintenance chal raha hai. Hum 30 mins me wapas aayenge!",
  estimatedEta: null,
  minSupportedVersionCode: 1,
  latestVersionCode: 105,
  updateUrl: "https://play.google.com/store/apps/details?id=com.sudharai.app",
  forceUpdateTitle: "Critical Update Required",
  forceUpdateBody: "SudharAI ka naya version available hai. Continue karne ke liye update karo.",
  diagnostic: { questionCount: 15, durationSec: 600 },
  topicTargetTimes: {},
  examDates: {},
  ca: {
    autoPublish: true,
    sources: [
      { name: "PIB", url: "https://www.pib.gov.in/RssMain.aspx?ModId=6&Lang=1&Regid=3", enabled: true },
      { name: "RBI", url: "https://rbi.org.in/pressreleases_rss.xml", enabled: true },
      // Verify the exact feed URL on newsonair.gov.in/rss-feeds before enabling.
      { name: "AIR News", url: "https://newsonair.gov.in/category/national/feed/", enabled: false },
    ],
  },
  updatedAt: new Date(0),
};

let cfgCache: { at: number; cfg: AppConfigDoc } | null = null;
export async function getConfig(fresh = false): Promise<AppConfigDoc> {
  if (!fresh && cfgCache && Date.now() - cfgCache.at < 15_000) return cfgCache.cfg;
  let doc: AppConfigDoc | null = null;
  try {
    doc = await (await C.config()).findOne({ _id: "global_config" });
  } catch (e) {
    console.error("[config] read failed, using last known config", (e as Error).message);
    if (cfgCache) return cfgCache.cfg;
  }
  const cfg = { ...DEFAULT_CONFIG, ...(doc ?? {}) } as AppConfigDoc;
  cfgCache = { at: Date.now(), cfg };
  return cfg;
}
export function invalidateConfig() { cfgCache = null; }

/** Rejects app traffic during maintenance / for too-old app versions. */
export async function assertAppAvailable(req: NextRequest) {
  const cfg = await getConfig();
  if (cfg.isMaintenanceMode) throw new ApiError(503, "MAINTENANCE", cfg.maintenanceMessage);
  const v = Number(req.headers.get("x-app-version") || 0);
  if (v && v < cfg.minSupportedVersionCode) throw new ApiError(426, "UPGRADE_REQUIRED", cfg.forceUpdateBody);
}

export function publicConfig(cfg: AppConfigDoc) {
  return {
    maintenanceMode: cfg.isMaintenanceMode,
    maintenanceMessage: cfg.maintenanceMessage,
    estimatedEta: cfg.estimatedEta ?? null,
    minSupportedVersionCode: cfg.minSupportedVersionCode,
    latestVersionCode: cfg.latestVersionCode,
    updateUrl: cfg.updateUrl,
    forceUpdateTitle: cfg.forceUpdateTitle,
    forceUpdateBody: cfg.forceUpdateBody,
    exams: ALL_EXAMS,
  };
}

// ---------------- Views ----------------

export async function userView(u: UserDoc) {
  const q = await currentQuota(u);
  const acc = u.stats?.attempted ? Math.round((u.stats.correct * 1000) / u.stats.attempted) / 10 : null;
  return {
    userId: u.userId,
    name: u.name,
    email: u.email,
    targetExam: u.targetExam ?? null,
    examDate: u.examDate ?? null,
    dailyStudyHours: u.dailyStudyHours ?? null,
    onboarded: u.onboarded,
    planTier: isPro(u) ? "PRO" : "FREE",
    proExpiresAt: isPro(u) && u.proExpiresAt ? new Date(u.proExpiresAt).toISOString() : null,
    dailyDoubtLimit: doubtLimit(u),
    doubtsUsedToday: q.used,
    diagnosticCompleted: u.diagnosticCompleted,
    streakDays: u.lastActiveDate && daysSince(u.lastActiveDate) <= 1 ? u.streakDays : 0,
    overallAccuracy: acc,
    xp: u.xp ?? 0,
    level: levelFor(u.xp ?? 0).level,
  };
}

function daysSince(key: string) {
  return Math.round((Date.parse(istDateKey() + "T00:00:00Z") - Date.parse(key + "T00:00:00Z")) / 86_400_000);
}

/** Question as sent to the app. Answers are included only when `reveal` (practice). */
export function questionView(q: QuestionDoc, reveal: boolean, targetOverride?: number) {
  return {
    questionId: q.questionId,
    subject: q.subject,
    topic: q.topic,
    questionText: q.questionText,
    options: q.options,
    targetTimeSec: targetOverride ?? q.targetTimeSeconds,
    difficulty: q.difficulty,
    ...(reveal ? { correctIndex: q.correctIndex, explanationHinglish: q.explanationHinglish, explanationEnglish: q.explanationEnglish ?? null } : {}),
  };
}

// ---------------- Audit ----------------

export async function audit(req: NextRequest | null, adminId: string, action: string, targetId: string | null, details: Record<string, unknown>) {
  await (await C.audit()).insertOne({
    adminId, action, targetId, details, ipAddress: req ? clientIp(req) : null, createdAt: new Date(),
  });
}

// ---------------- Entitlements (shared by Play Billing + admin overrides) ----------------

export const PRODUCTS: Record<string, { days: number; amountInr: number }> = {
  pro_monthly_99: { days: 30, amountInr: 99 },
  pro_quarterly_249: { days: 90, amountInr: 249 },
};

export const entitlementService = {
  /** Grants/extends Pro. Writes the payment_orders ledger entry. Idempotent per transactionId. */
  async grantProPlan(opts: {
    userId: string;
    until: Date;
    source: PaymentOrderDoc["orderSource"];
    productId: string;
    transactionId?: string;
    purchaseToken?: string | null;
    amountInr?: number | null;
    adminId?: string | null;
  }) {
    const users = await C.users();
    const payments = await C.payments();
    const now = new Date();
    const txn = opts.transactionId ?? id("txn");
    await payments.updateOne(
      { transactionId: txn },
      {
        $set: {
          userId: opts.userId, orderSource: opts.source, productId: opts.productId, status: "COMPLETED",
          purchaseToken: opts.purchaseToken ?? null, amountInr: opts.amountInr ?? null,
          grantedByAdminId: opts.adminId ?? null, validFrom: now, validUntil: opts.until, updatedAt: now,
        },
        $setOnInsert: { transactionId: txn, createdAt: now },
      },
      { upsert: true },
    );
    await users.updateOne(
      { userId: opts.userId },
      { $set: { planTier: "PRO", proExpiresAt: opts.until, proGrantedBy: opts.source, updatedAt: now } },
    );
    const till = opts.until.toLocaleDateString("en-IN", { day: "numeric", month: "short", year: "numeric", timeZone: "Asia/Kolkata" });
    void notify(opts.userId, "PRO", "Pro Pass active hai", `30 photo doubts/day, unlimited practice, saare mocks aur full analytics — ${till} tak.`);
    return { transactionId: txn };
  },

  async revokePro(userId: string, adminId?: string) {
    const now = new Date();
    await (await C.users()).updateOne({ userId }, { $set: { planTier: "FREE", proExpiresAt: null, proGrantedBy: null, updatedAt: now } });
    if (adminId) {
      await (await C.payments()).insertOne({
        transactionId: id("txn"), userId, orderSource: "ADMIN_MANUAL", productId: "revoke", status: "REVOKED",
        grantedByAdminId: adminId, createdAt: now, updatedAt: now,
      });
    }
  },
};

// ---------------- Idempotency ----------------

/** Replays the stored response for a repeated Idempotency-Key (scoped per user + route). */
export async function withIdempotency(
  req: NextRequest, scope: string, fn: () => Promise<{ status: number; body: unknown }>,
): Promise<{ status: number; body: unknown }> {
  const key = req.headers.get("idempotency-key");
  if (!key || key.length < 8 || key.length > 128) throw Errors.badRequest("Idempotency-Key header required");
  const col = await C.idempotency();
  const existing = await col.findOne({ key, scope });
  if (existing) return { status: existing.status, body: existing.body };
  const res = await fn();
  if (res.status < 500) {
    await col.updateOne({ key, scope }, { $setOnInsert: { key, scope, status: res.status, body: res.body, createdAt: new Date() } }, { upsert: true });
  }
  return res;
}
