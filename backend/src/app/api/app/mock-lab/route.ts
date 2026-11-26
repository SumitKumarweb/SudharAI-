import { z } from "zod";
import { C } from "@/lib/db";
import { Errors, body, json, route } from "@/lib/http";
import { rateLimit } from "@/lib/rateLimit";
import { isPro, requireUser } from "@/lib/authGuard";
import { assertAppAvailable } from "@/lib/services";
import { attemptedIds, createSession, viewsWithTargets } from "@/lib/study";
import type { QuestionDoc } from "@/lib/types";

export const dynamic = "force-dynamic";

const FRESH_ID = "fresh_ai_mock";

/** Free: cached sample mocks only. Pro: every mock + a freshly assembled mock each time. */
export const GET = route(async (req) => {
  const user = await requireUser(req);
  await assertAppAvailable(req);
  rateLimit(req, "read", user.userId);
  const pro = isPro(user);
  const mocks = await (await C.mocks()).find({ examType: { $in: [user.targetExam ?? "SSC_CGL", "ALL" as const] } }).sort({ isSample: -1, createdAt: 1 }).toArray();
  const done = new Set(await attemptedIds(user.userId));
  const list = mocks.map((m) => ({
    mockId: m.mockId, title: m.title, questionCount: m.questionIds.length, durationMin: m.durationMin,
    locked: !pro && !m.isSample, attempted: m.questionIds.every((q) => done.has(q)),
  }));
  list.push({ mockId: FRESH_ID, title: "Fresh AI Mock (unattempted questions)", questionCount: 25, durationMin: 20, locked: !pro, attempted: false });
  return json({ mocks: list });
});

const Body = z.object({ mockId: z.string().min(1).max(60) });

export const POST = route(async (req) => {
  const user = await requireUser(req);
  await assertAppAvailable(req);
  rateLimit(req, "ai", user.userId);
  const { mockId } = await body(req, Body);
  const pro = isPro(user);
  let questions: QuestionDoc[];
  let durationMin: number;

  if (mockId === FRESH_ID) {
    if (!pro) throw Errors.proRequired();
    const seen = await attemptedIds(user.userId);
    questions = await (await C.questions()).aggregate<QuestionDoc>([
      { $match: { examType: { $in: [user.targetExam ?? "SSC_CGL", "ALL" as const] }, questionId: { $nin: seen }, isVerified: true } },
      { $sample: { size: 25 } },
    ]).toArray();
    durationMin = 20;
  } else {
    const m = await (await C.mocks()).findOne({ mockId });
    if (!m) throw Errors.notFound("Mock");
    if (!m.isSample && !pro) throw Errors.proRequired();
    const byId = new Map((await (await C.questions()).find({ questionId: { $in: m.questionIds } }).toArray()).map((q) => [q.questionId, q]));
    questions = m.questionIds.flatMap((id) => { const q = byId.get(id); return q ? [q as QuestionDoc] : []; });
    durationMin = m.durationMin;
  }
  if (!questions.length) throw Errors.notFound("Mock questions");
  const durationSec = durationMin * 60;
  const sessionId = await createSession(user.userId, "MOCK", questions.map((q) => q.questionId), { mockId, durationSec });
  return json({ sessionId, questions: await viewsWithTargets(questions, false), durationSec });
});
