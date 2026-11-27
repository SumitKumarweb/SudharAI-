import { z } from "zod";
import { C } from "@/lib/db";
import { Errors, body, json, route } from "@/lib/http";
import { rateLimit } from "@/lib/rateLimit";
import { isPro, requireUser } from "@/lib/authGuard";
import { assertAppAvailable, getConfig } from "@/lib/services";
import { createSession, diagnosticQuestions, gradeAndStore, viewsWithTargets } from "@/lib/study";
import { SubmitBody } from "@/lib/schemas";
import { XP } from "@/lib/gamification";

export const dynamic = "force-dynamic";

/** 15-question baseline. Free plan: 1 diagnostic; Pro: unlimited re-diagnostics. Answers withheld. */
export const GET = route(async (req) => {
  const user = await requireUser(req);
  await assertAppAvailable(req);
  rateLimit(req, "read", user.userId);
  if (user.diagnosticCompleted && !isPro(user)) throw Errors.proRequired("Re-diagnostic Pro Pass me milta hai.");
  const qs = await diagnosticQuestions(user);
  if (qs.length < 5) throw Errors.notFound("Diagnostic pool");
  const cfg = await getConfig();
  const sessionId = await createSession(user.userId, "DIAGNOSTIC", qs.map((q) => q.questionId), { durationSec: cfg.diagnostic.durationSec });
  return json({ sessionId, questions: await viewsWithTargets(qs, false), durationSec: cfg.diagnostic.durationSec });
});

export const POST = route(async (req) => {
  const user = await requireUser(req);
  rateLimit(req, "write", user.userId);
  const b = await body(req, SubmitBody);
  if (b.sessionType !== "DIAGNOSTIC") throw Errors.badRequest("sessionType must be DIAGNOSTIC");
  const res = await gradeAndStore(user, b, true, { bonusXp: user.diagnosticCompleted ? 0 : XP.DIAGNOSTIC }); // diagnostic always gets the full breakdown
  await (await C.users()).updateOne({ userId: user.userId }, { $set: { diagnosticCompleted: true, diagnosticScore: res.score } });
  return json(res);
});
