/**
 * Creates all indexes (incl. unique + TTL). Safe to re-run.  Usage: npm run db:init
 */
import "./load-env";
import { db, getClient } from "../src/lib/db";

async function main() {
  const d = await db();
  const ix = async (col: string, spec: Record<string, 1 | -1>, opts: Record<string, unknown> = {}) => {
    await d.collection(col).createIndex(spec, opts);
    console.log(`  ${col} ${JSON.stringify(spec)} ${Object.keys(opts).length ? JSON.stringify(opts) : ""}`);
  };
  console.log("Creating indexes…");
  await ix("users", { userId: 1 }, { unique: true });
  await ix("users", { googleSub: 1 }, { unique: true });
  await ix("users", { email: 1 }, { unique: true, sparse: true });
  await ix("users", { phone: 1 }, { unique: true, sparse: true });
  await ix("users", { refreshTokenHash: 1 }, { sparse: true });
  await ix("users", { status: 1, planTier: 1 });
  await ix("users", { lastActiveDate: 1 });

  await ix("questions", { questionId: 1 }, { unique: true });
  await ix("questions", { normHash: 1 });
  await ix("questions", { examType: 1, subject: 1, topic: 1 });
  await ix("questions", { sourceType: 1, topic: 1 });
  await ix("questions", { isVerified: 1, reportedCount: -1 });
  await ix("questions", { inDiagnosticPool: 1, examType: 1 });

  await ix("attempts", { userId: 1, createdAt: -1 });
  await ix("attempts", { userId: 1, topic: 1 });
  await ix("attempts", { userId: 1, dateKey: 1 });
  await ix("attempts", { userId: 1, clientSubmissionId: 1, questionId: 1 }, { unique: true });

  await ix("test_sessions", { sessionId: 1 }, { unique: true });
  await ix("test_sessions", { createdAt: 1 }, { expireAfterSeconds: 30 * 86400 });
  await ix("mocks", { mockId: 1 }, { unique: true });
  await ix("daily_current_affairs", { dateKey: 1 }, { unique: true });
  await ix("daily_current_affairs", { status: 1, dateKey: -1 });

  await ix("doubt_cache", { hashes: 1 }, { unique: true });
  await ix("doubts", { doubtId: 1 }, { unique: true });
  await ix("doubts", { createdAt: 1 }, { expireAfterSeconds: 90 * 86400 });

  await ix("ai_usage_logs", { createdAt: 1 }, { expireAfterSeconds: 7776000 }); // 90 days (M0 512MB)
  await ix("ai_usage_logs", { dateKey: 1, feature: 1 });
  await ix("ai_usage_logs", { cacheHit: 1 });

  await ix("payment_orders", { transactionId: 1 }, { unique: true });
  await ix("payment_orders", { idempotencyKey: 1 }, { unique: true, sparse: true });
  await ix("payment_orders", { purchaseToken: 1 }, { unique: true, partialFilterExpression: { purchaseToken: { $type: "string" }, status: "COMPLETED" } });
  await ix("payment_orders", { userId: 1, createdAt: -1 });
  await ix("idempotency_keys", { key: 1, scope: 1 }, { unique: true });
  await ix("idempotency_keys", { createdAt: 1 }, { expireAfterSeconds: 86400 });

  await ix("admins", { email: 1 }, { unique: true });
  await ix("admins", { adminId: 1 }, { unique: true });
  await ix("admin_audit_logs", { createdAt: -1 });
  await ix("admin_audit_logs", { adminId: 1 });
  await ix("admin_audit_logs", { action: 1 });
  await ix("question_reports", { userId: 1, questionId: 1 }, { unique: true });
  await ix("deletion_requests", { email: 1, status: 1 });
  await ix("notifications", { notifId: 1 }, { unique: true });
  await ix("notifications", { userId: 1, createdAt: -1 });
  await ix("notifications", { createdAt: 1 }, { expireAfterSeconds: 45 * 86400 });
  await ix("notification_reads", { userId: 1, notifId: 1 }, { unique: true });
  await ix("notification_reads", { readAt: 1 }, { expireAfterSeconds: 45 * 86400 });
  await ix("attempts", { userId: 1, sessionType: 1 });
  await ix("ca_reports", { userId: 1, dateKey: 1, itemId: 1, mcqId: 1 }, { unique: true });
  await ix("ca_reports", { status: 1, createdAt: -1 });
  await ix("daily_current_affairs", { status: 1, dateKey: -1 });
  console.log("Done.");
}

main().then(async () => (await getClient()).close()).catch((e) => { console.error(e); process.exit(1); });
