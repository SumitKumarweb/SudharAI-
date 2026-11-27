import { MongoClient, type Db, type Document } from "mongodb";
import { env } from "./env";
import type {
  AdminDoc, AiUsageLog, AppConfigDoc, AttemptDoc, AuditLogDoc, DailyCaDoc, DoubtCacheDoc, DoubtDoc,
  MockDoc, CaReportDoc, NotificationDoc, NotificationReadDoc, PaymentOrderDoc, QuestionDoc, ReportDoc, TestSessionDoc, UserDoc,
} from "./types";

// One pooled client per server process (survives Next.js dev hot reloads).
const g = globalThis as unknown as { _mongo?: Promise<MongoClient> };

export function getClient(): Promise<MongoClient> {
  if (!g._mongo) {
    g._mongo = new MongoClient(env.mongoUri, { maxPoolSize: 10, serverSelectionTimeoutMS: 5000 }).connect();
    g._mongo.catch(() => { g._mongo = undefined; });
  }
  return g._mongo;
}

export async function db(): Promise<Db> {
  return (await getClient()).db(env.mongoDb);
}

async function col<T extends Document>(name: string) {
  return (await db()).collection<T>(name);
}

export const C = {
  users: () => col<UserDoc>("users"),
  questions: () => col<QuestionDoc>("questions"),
  attempts: () => col<AttemptDoc>("attempts"),
  sessions: () => col<TestSessionDoc>("test_sessions"),
  mocks: () => col<MockDoc>("mocks"),
  ca: () => col<DailyCaDoc>("daily_current_affairs"),
  doubtCache: () => col<DoubtCacheDoc>("doubt_cache"),
  doubts: () => col<DoubtDoc>("doubts"),
  aiUsage: () => col<AiUsageLog>("ai_usage_logs"),
  config: () => col<AppConfigDoc>("app_config"),
  payments: () => col<PaymentOrderDoc>("payment_orders"),
  admins: () => col<AdminDoc>("admins"),
  audit: () => col<AuditLogDoc>("admin_audit_logs"),
  reports: () => col<ReportDoc>("question_reports"),
  notifications: () => col<NotificationDoc>("notifications"),
  caReports: () => col<CaReportDoc>("ca_reports"),
  notifReads: () => col<NotificationReadDoc>("notification_reads"),
  idempotency: () => col<{ key: string; scope: string; status: number; body: unknown; createdAt: Date }>("idempotency_keys"),
  deletionRequests: () => col<{ email: string; reason?: string; createdAt: Date; status: "OPEN" | "DONE" }>("deletion_requests"),
};
