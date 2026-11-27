import { C } from "./db";
import { Errors } from "./http";
import { errorTag, summarize } from "./grading";
import { callJson } from "./ai/gemini";
import { TwinsOut, mocks as aiMocks, prompts } from "./ai/prompts";
import { getConfig, questionView } from "./services";
import { XP, challengeCleared, levelFor, levelTitle, xpFor } from "./gamification";
import { notify } from "./notify";
import { LIMITS } from "./env";
import { id, istDateKey, questionHash, shuffle } from "./util";
import type { AttemptDoc, ErrorTag, ExamCode, QuestionDoc, SessionType, UserDoc, WeakTopic } from "./types";

/** Questions visible to an exam: exam-specific + shared ("ALL"). */
const examFilter = (exam?: string) => ({ examType: { $in: [(exam ?? "SSC_CGL") as ExamCode, "ALL" as const] } });

export async function attemptedIds(userId: string): Promise<string[]> {
  return (await C.attempts()).distinct("questionId", { userId });
}

/**
 * Cache-first practice (PRD §7): serve unattempted DB questions for the weak topics; only when
 * fewer than 3 unattempted remain for the topic, generate PYQ twins with the primary model,
 * store them (unverified, shown in the admin moderation queue) and serve.
 */
export async function pickPractice(user: UserDoc, topic: string | null, count: number): Promise<QuestionDoc[]> {
  const qs = await C.questions();
  const seen = await attemptedIds(user.userId);
  const topics = topic ? [topic] : user.weakTopics.map((w) => w.topic).slice(0, 4);
  const base = { ...examFilter(user.targetExam), questionId: { $nin: seen } };

  let picked: QuestionDoc[] = [];
  if (topics.length) {
    picked = await qs.aggregate<QuestionDoc>([
      { $match: { ...base, topic: { $in: topics } } },
      { $sample: { size: count } },
    ]).toArray();
  }
  // Top up from AI twins when the topic's unattempted pool is running dry
  if (topic && picked.length < Math.max(3, count)) {
    const made = await generateTwinsForTopic(user, topic, Math.min(5, count - picked.length + 2));
    picked = [...picked, ...made].slice(0, count);
  }
  if (picked.length < count) {
    const more = await qs.aggregate<QuestionDoc>([
      { $match: { ...base, questionId: { $nin: [...seen, ...picked.map((p) => p.questionId)] } } },
      { $sample: { size: count - picked.length } },
    ]).toArray();
    picked = [...picked, ...more];
  }
  if (picked.length < count) {
    // Everything attempted: recycle (revision) rather than show nothing
    const recycle = await qs.aggregate<QuestionDoc>([
      { $match: { ...examFilter(user.targetExam), ...(topic ? { topic } : {}), questionId: { $nin: picked.map((p) => p.questionId) } } },
      { $sample: { size: count - picked.length } },
    ]).toArray();
    picked = [...picked, ...recycle];
  }
  return picked;
}

export async function generateTwinsForTopic(user: Pick<UserDoc, "userId" | "targetExam">, topic: string, n: number): Promise<QuestionDoc[]> {
  const qs = await C.questions();
  const [src] = await qs.aggregate<QuestionDoc>([
    { $match: { topic, sourceType: "PYQ_ORIGINAL", ...examFilter(user.targetExam) } },
    { $sample: { size: 1 } },
  ]).toArray();
  if (!src) return [];
  return generateTwins(src, n, user.userId, "AI");
}

export async function generateTwins(src: QuestionDoc, n: number, userId: string | null, createdBy: string): Promise<QuestionDoc[]> {
  let out: TwinsOut;
  try {
    out = await callJson({
      tier: "PRIMARY", feature: "PYQ_TWIN", userId,
      system: prompts.twinsSystem, prompt: prompts.twinsUser(src, n),
      schema: TwinsOut, maxOutputTokens: 900, timeoutMs: 15_000,
      mock: () => aiMocks.twins(src, n),
    });
  } catch (e) {
    console.warn("[twins] generation failed", (e as Error).message);
    return [];
  }
  const now = new Date();
  const docs: QuestionDoc[] = out.questions
    .filter((q) => new Set(q.options).size === 4)
    .map((q) => ({
      questionId: id("q", 6),
      examType: src.examType, subject: src.subject, topic: src.topic, subTopic: src.subTopic,
      sourceType: "PYQ_TWIN", parentPyqId: src.questionId, pyqRef: src.pyqRef ?? null,
      difficulty: src.difficulty, questionText: q.questionText, options: q.options, correctIndex: q.correctIndex,
      explanationHinglish: q.explanationHinglish, targetTimeSeconds: src.targetTimeSeconds,
      isVerified: false, inDiagnosticPool: false, reportedCount: 0, reportReasons: [],
      normHash: questionHash(q.questionText), createdBy, createdAt: now, updatedAt: now,
    }));
  if (!docs.length) return [];
  const qs = await C.questions();
  // dedupe against existing questions
  const existing = new Set((await qs.find({ normHash: { $in: docs.map((d) => d.normHash) } }, { projection: { normHash: 1 } }).toArray()).map((d) => d.normHash));
  const fresh = docs.filter((d) => !existing.has(d.normHash));
  if (fresh.length) await qs.insertMany(fresh);
  return fresh;
}

export async function createSession(userId: string, kind: SessionType, questionIds: string[], extra: { mockId?: string; durationSec?: number } = {}) {
  const sessionId = id("sess");
  await (await C.sessions()).insertOne({
    sessionId, userId, kind, questionIds, mockId: extra.mockId ?? null, durationSec: extra.durationSec ?? null, createdAt: new Date(),
  });
  return sessionId;
}

export async function viewsWithTargets(questions: QuestionDoc[], reveal: boolean) {
  const cfg = await getConfig();
  return questions.map((q) => questionView(q, reveal, cfg.topicTargetTimes[q.topic]));
}

export interface SubmitInput {
  sessionId: string;
  sessionType: SessionType;
  clientSubmissionId: string;
  responses: { questionId: string; selectedIndex: number | null; timeTakenSec: number }[];
}

/**
 * Grades on the server (answers come from the DB, never the client), stores attempts,
 * updates weak topics / streak / accuracy. Idempotent on clientSubmissionId so the
 * app's offline re-sync can safely retry.
 */
export async function gradeAndStore(user: UserDoc, input: SubmitInput, detailed: boolean, extra: { bonusXp?: number; mockTitle?: string } = {}) {
  const sessions = await C.sessions();
  const attempts = await C.attempts();
  const questions = await C.questions();

  const offline = input.sessionId.startsWith("offline_");
  let limitSec: number = LIMITS.CHALLENGE_SECONDS;
  if (!offline) {
    const sess = await sessions.findOne({ sessionId: input.sessionId, userId: user.userId });
    if (sess?.durationSec) limitSec = sess.durationSec;
    if (!sess) throw Errors.badRequest("Unknown test session");
    if (sess.kind !== input.sessionType) throw Errors.badRequest("Session type mismatch");
    const allowed = new Set(sess.questionIds);
    if (input.responses.some((r) => !allowed.has(r.questionId))) throw Errors.badRequest("Question not in this session");
  }

  const ids = [...new Set(input.responses.map((r) => r.questionId))];
  const qMap = new Map((await questions.find({ questionId: { $in: ids } }).toArray()).map((q) => [q.questionId, q]));
  const cfg = await getConfig();

  const results = input.responses.flatMap((r) => {
    const q = qMap.get(r.questionId);
    if (!q) return [];
    const target = cfg.topicTargetTimes[q.topic] ?? q.targetTimeSeconds;
    const time = Math.max(0, Math.min(3600, Math.round(r.timeTakenSec)));
    const sel = r.selectedIndex === null || r.selectedIndex === undefined ? null : r.selectedIndex;
    return [{
      q, questionId: q.questionId, correctIndex: q.correctIndex, selectedIndex: sel,
      isCorrect: sel === q.correctIndex, errorTag: errorTag(sel, q.correctIndex, time, target) as ErrorTag,
      timeTakenSec: time, targetTimeSec: target, explanationHinglish: q.explanationHinglish, explanationEnglish: q.explanationEnglish ?? null,
    }];
  });

  const already = await attempts.countDocuments({ userId: user.userId, clientSubmissionId: input.clientSubmissionId });
  const totalTimeSec = results.reduce((a, r) => a + r.timeTakenSec, 0);
  const correctN = results.filter((r) => r.isCorrect).length;
  const attemptedN = results.filter((r) => r.selectedIndex !== null).length;
  const todayKey = istDateKey();
  const cleared = input.sessionType === "CHALLENGE" && !offline &&
    challengeCleared(correctN, totalTimeSec, limitSec + 5 /* network slack */, user.challengeDoneDate === todayKey);
  let xpEarned = 0;
  if (!already && results.length) {
    const now = new Date();
    const dateKey = istDateKey(now);
    xpEarned = xpFor(attemptedN, correctN) + (extra.bonusXp ?? 0) + (cleared ? XP.CHALLENGE : 0);
    const docs: AttemptDoc[] = results.map((r) => ({
      attemptId: id("att"), userId: user.userId, sessionId: input.sessionId, sessionType: input.sessionType,
      clientSubmissionId: input.clientSubmissionId, questionId: r.questionId, subject: r.q.subject, topic: r.q.topic,
      selectedIndex: r.selectedIndex, isCorrect: r.isCorrect, timeTakenSec: r.timeTakenSec,
      targetTimeSec: r.targetTimeSec, errorTag: r.errorTag, dateKey, createdAt: now,
    }));
    try {
      await attempts.insertMany(docs, { ordered: false });
    } catch (e) {
      // duplicate key from a concurrent retry of the same submission is fine
      if ((e as { code?: number }).code !== 11000) throw e;
    }
    if (!offline) await sessions.updateOne({ sessionId: input.sessionId }, { $set: { submittedAt: now } });
    await refreshUserStats(user, dateKey, attemptedN, correctN, xpEarned, cleared);
    const before = levelFor(user.xp ?? 0).level, after = levelFor((user.xp ?? 0) + xpEarned).level;
    if (after > before) void notify(user.userId, "SYSTEM", `Level up! Ab aap Level ${after} par ho`, `Keep going — ${levelTitle(after)} ban gaye.`);
    if (input.sessionType === "MOCK") {
      const sc = summarize(results.map((r) => ({ selected: r.selectedIndex, correct: r.correctIndex })));
      void notify(user.userId, "RESULT", `${extra.mockTitle ?? "Mock test"} result ready`, `Score ${sc.score}/${sc.maxScore} · accuracy ${sc.accuracy}%. Mistakes dekh ke weak topics fix karo.`);
    }
  }

  const s = summarize(results.map((r) => ({ selected: r.selectedIndex, correct: r.correctIndex })));
  const count = (t: ErrorTag) => results.filter((r) => r.errorTag === t).length;
  const weakCounts = new Map<string, number>();
  results.filter((r) => !r.isCorrect && r.selectedIndex !== null).forEach((r) => weakCounts.set(r.q.topic, (weakCounts.get(r.q.topic) ?? 0) + 1));

  return {
    ...s,
    totalQuestions: results.length,
    topWeakTopics: [...weakCounts.entries()].sort((a, b) => b[1] - a[1]).slice(0, 3).map(([t]) => t),
    errorBreakdown: detailed
      ? { conceptGap: count("CONCEPT_GAP"), calculationTrap: count("CALCULATION_TRAP"), timeTrap: count("TIME_TRAP"), skipped: count("SKIPPED") }
      : { conceptGap: 0, calculationTrap: 0, timeTrap: 0, skipped: count("SKIPPED") },
    results: results.map(({ q: _q, ...r }) => (detailed ? r : { ...r, errorTag: r.isCorrect ? "NONE" : r.selectedIndex === null ? "SKIPPED" : "CONCEPT_GAP" })),
    detailedAnalytics: detailed,
    xpEarned,
    totalTimeSec,
    challengeCompleted: cleared && !already,
  };
}

/** Recomputes weak topics from the last 300 attempts, plus streak and lifetime accuracy. */
async function refreshUserStats(user: UserDoc, today: string, attemptedDelta: number, correctDelta: number, xpDelta: number, challengeDone: boolean) {
  const attempts = await C.attempts();
  const recent = await attempts.find({ userId: user.userId, errorTag: { $ne: "SKIPPED" } }, {
    projection: { topic: 1, subject: 1, errorTag: 1 }, sort: { createdAt: -1 }, limit: 300,
  }).toArray();
  const byTopic = new Map<string, { subject: string; total: number; wrong: number; tags: Record<string, number> }>();
  for (const a of recent) {
    const t = byTopic.get(a.topic) ?? { subject: a.subject, total: 0, wrong: 0, tags: {} };
    t.total++;
    if (a.errorTag !== "NONE") { t.wrong++; t.tags[a.errorTag] = (t.tags[a.errorTag] ?? 0) + 1; }
    byTopic.set(a.topic, t);
  }
  const weakTopics: WeakTopic[] = [...byTopic.entries()]
    .map(([topic, t]) => ({
      topic, subject: t.subject,
      errorRate: Math.round((t.wrong / t.total) * 100) / 100,
      primaryErrorTag: (Object.entries(t.tags).sort((a, b) => b[1] - a[1])[0]?.[0] as ErrorTag | undefined) ?? null,
    }))
    .filter((w) => w.errorRate > 0)
    .sort((a, b) => b.errorRate - a.errorRate)
    .slice(0, 8);

  let streak = user.streakDays || 0;
  if (user.lastActiveDate !== today) {
    const yesterday = istDateKey(new Date(Date.now() - 86_400_000));
    streak = user.lastActiveDate === yesterday ? streak + 1 : 1;
  }
  await (await C.users()).updateOne({ userId: user.userId }, {
    $set: { weakTopics, streakDays: streak, lastActiveDate: today, updatedAt: new Date(), ...(challengeDone ? { challengeDoneDate: today } : {}) },
    $max: { bestStreak: streak },
    $inc: { "stats.attempted": attemptedDelta, "stats.correct": correctDelta, xp: xpDelta },
  });
}

/** Daily challenge: 5 questions from the top weak topic (or a default), fixed per IST day. */
export function challengeTopic(user: Pick<UserDoc, "weakTopics">) {
  return user.weakTopics?.[0]?.topic ?? "Percentage";
}

export async function diagnosticQuestions(user: UserDoc): Promise<QuestionDoc[]> {
  const cfg = await getConfig();
  const qs = await C.questions();
  const pool = await qs.find({ inDiagnosticPool: true, ...examFilter(user.targetExam) }).toArray();
  const n = cfg.diagnostic.questionCount;
  // Balance across subjects: round-robin over shuffled per-subject lists
  const bySubject = new Map<string, QuestionDoc[]>();
  shuffle(pool).forEach((q) => bySubject.set(q.subject, [...(bySubject.get(q.subject) ?? []), q]));
  const out: QuestionDoc[] = [];
  while (out.length < n && [...bySubject.values()].some((l) => l.length)) {
    for (const list of bySubject.values()) { const q = list.shift(); if (q && out.length < n) out.push(q); }
  }
  return out;
}
