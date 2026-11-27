import type { ObjectId } from "mongodb";

export type ExamCode = "SSC_CGL" | "SSC_CHSL";
export type PlanTier = "FREE" | "PRO";
export type ErrorTag = "NONE" | "CONCEPT_GAP" | "CALCULATION_TRAP" | "TIME_TRAP" | "SKIPPED";
export type SessionType = "DIAGNOSTIC" | "DAILY_FIX" | "WEAK_DRILL" | "MOCK" | "CHALLENGE";

export interface WeakTopic {
  subject?: string;
  topic: string;
  errorRate: number;
  primaryErrorTag?: ErrorTag | null;
}

export interface UserDoc {
  _id?: ObjectId;
  userId: string;
  googleSub: string;
  name: string;
  email: string;
  phone?: string;
  targetExam?: ExamCode;
  examDate?: string; // YYYY-MM-DD
  dailyStudyHours?: number;
  interestedExams: string[];
  onboarded: boolean;
  planTier: PlanTier;
  proExpiresAt?: Date | null;
  proGrantedBy?: "GOOGLE_PLAY" | "ADMIN_MANUAL" | "PROMO_GRANT" | null;
  status: "ACTIVE" | "BLOCKED";
  blockReason?: string | null;
  blockedAt?: Date | null;
  activeDeviceId?: string | null;
  activeDeviceName?: string | null;
  activeSessionId?: string | null;
  refreshTokenHash?: string | null;
  refreshExpiresAt?: Date | null;
  deviceSwitchCountToday: number;
  deviceSwitchDate?: string;
  doubtsUsedToday: number;
  lastDoubtResetDate?: string; // IST YYYY-MM-DD
  practiceServedToday: number;
  lastPracticeDate?: string;
  diagnosticCompleted: boolean;
  diagnosticScore?: number | null;
  weakTopics: WeakTopic[];
  streakDays: number;
  lastActiveDate?: string;
  stats: { attempted: number; correct: number };
  /** Gamification (see lib/gamification.ts). Optional so older user docs keep working. */
  xp?: number;
  bestStreak?: number;
  challengeDoneDate?: string | null; // IST date the daily challenge was cleared
  reportsFiled?: number;
  chatUsedToday?: number;
  lastChatResetDate?: string;
  notifsReadAllAt?: Date | null; // "mark all read" watermark
  fcmToken?: string | null;
  adminNotes?: string | null;
  createdAt: Date;
  updatedAt: Date;
}

export interface QuestionDoc {
  _id?: ObjectId;
  questionId: string;
  examType: ExamCode | "ALL";
  subject: string;
  topic: string;
  subTopic?: string;
  sourceType: "PYQ_ORIGINAL" | "PYQ_TWIN";
  parentPyqId?: string | null;
  pyqRef?: string | null;
  difficulty: "EASY" | "MEDIUM" | "HARD";
  questionText: string;
  options: string[];
  correctIndex: number;
  explanationHinglish: string;
  targetTimeSeconds: number;
  isVerified: boolean;
  inDiagnosticPool: boolean;
  reportedCount: number;
  reportReasons: string[];
  normHash: string;
  createdBy: string; // "AI" | adminId | "SEED"
  updatedBy?: string;
  createdAt: Date;
  updatedAt: Date;
}

export interface AttemptDoc {
  attemptId: string;
  userId: string;
  sessionId: string;
  sessionType: SessionType;
  clientSubmissionId: string;
  questionId: string;
  subject: string;
  topic: string;
  selectedIndex: number | null;
  isCorrect: boolean;
  timeTakenSec: number;
  targetTimeSec: number;
  errorTag: ErrorTag;
  dateKey: string;
  createdAt: Date;
}

export interface TestSessionDoc {
  sessionId: string;
  userId: string;
  kind: SessionType;
  questionIds: string[];
  mockId?: string | null;
  durationSec?: number | null;
  createdAt: Date;
  submittedAt?: Date | null;
}

export interface MockDoc {
  mockId: string;
  examType: ExamCode | "ALL";
  title: string;
  questionIds: string[];
  durationMin: number;
  isSample: boolean; // free users can take sample mocks
  createdAt: Date;
}

export interface CaMcq {
  questionText: string;
  options: string[];
  correctIndex: number;
  explanationHinglish: string;
}

export interface CaItem {
  id: string;
  priority: "HIGH" | "MEDIUM" | "SKIP";
  headlineHinglish: string;
  staticGkNotes: string[];
  sourceText: string;
  sourceUrl?: string | null;
  mcqs: CaMcq[];
}

export interface DailyCaDoc {
  dateKey: string;
  examType: "ALL";
  status: "DRAFT" | "PUBLISHED";
  items: CaItem[];
  publishedAt?: Date | null;
  publishedBy?: string | null;
  updatedAt: Date;
}

export interface DoubtCacheDoc {
  hashes: string[]; // ML Kit OCR hash + Gemini-extracted-text hash
  subject: string;
  extractedText: string;
  steps: string[];
  shortTrick?: string | null;
  easier: Record<string, string>;
  hits: number;
  createdAt: Date;
  lastHitAt: Date;
}

export interface DoubtDoc {
  doubtId: string;
  userId: string;
  cacheHash: string;
  steps: string[];
  createdAt: Date;
}

export interface AiUsageLog {
  dateKey: string;
  userId?: string | null;
  feature: "PHOTO_DOUBT" | "DOUBT_CHAT" | "STEP_EASIER" | "PYQ_TWIN" | "CA_GEN" | "MOCK_GEN";
  modelUsed: "PRIMARY_AI_MODEL" | "ESCALATION_AI_MODEL" | "CACHE";
  modelName?: string;
  cacheHit: boolean;
  success: boolean;
  inputTokens: number;
  outputTokens: number;
  estimatedCostUsd: number;
  latencyMs: number;
  createdAt: Date;
}

export interface AppConfigDoc {
  _id: "global_config";
  isMaintenanceMode: boolean;
  maintenanceMessage: string;
  estimatedEta?: string | null;
  minSupportedVersionCode: number;
  latestVersionCode: number;
  updateUrl: string;
  forceUpdateTitle: string;
  forceUpdateBody: string;
  diagnostic: { questionCount: number; durationSec: number };
  topicTargetTimes: Record<string, number>; // topic -> seconds override
  examDates: Record<string, string>; // exam code -> YYYY-MM-DD
  updatedBy?: string;
  updatedAt: Date;
}

export interface PaymentOrderDoc {
  transactionId: string;
  userId: string;
  orderSource: "GOOGLE_PLAY" | "ADMIN_MANUAL" | "PROMO_GRANT";
  productId: string;
  amountInr?: number | null;
  status: "PENDING" | "COMPLETED" | "FAILED" | "REVOKED";
  idempotencyKey?: string | null;
  purchaseToken?: string | null;
  grantedByAdminId?: string | null;
  validFrom?: Date | null;
  validUntil?: Date | null;
  createdAt: Date;
  updatedAt: Date;
}

export interface AdminDoc {
  adminId: string;
  email: string;
  name: string;
  passwordHash: string;
  pinHash: string;
  role: "ADMIN";
  createdAt: Date;
  lastLoginAt?: Date | null;
}

export interface AuditLogDoc {
  adminId: string;
  action: string;
  targetId?: string | null;
  details: Record<string, unknown>;
  ipAddress?: string | null;
  createdAt: Date;
}

export interface ReportDoc {
  userId: string;
  questionId: string;
  reason: "INCORRECT_ANSWER" | "TYPO_FORMATTING" | "OUT_OF_SYLLABUS";
  comment?: string | null;
  createdAt: Date;
}

export type NotificationType = "CA" | "STREAK" | "RESULT" | "EXAM" | "REPORT" | "PRO" | "SYSTEM";

/** In-app inbox. userId null = broadcast to everyone (e.g. CA capsule published). */
export interface NotificationDoc {
  notifId: string;
  userId: string | null;
  type: NotificationType;
  title: string;
  body: string;
  createdAt: Date;
}

export interface NotificationReadDoc {
  userId: string;
  notifId: string;
  readAt: Date;
}
