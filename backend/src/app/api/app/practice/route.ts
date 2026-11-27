import { z } from "zod";
import { body, json, route } from "@/lib/http";
import { rateLimit } from "@/lib/rateLimit";
import { requireUser } from "@/lib/authGuard";
import { reservePractice } from "@/lib/quota";
import { assertAppAvailable } from "@/lib/services";
import { challengeTopic, createSession, pickPractice, viewsWithTargets } from "@/lib/study";
import { LIMITS } from "@/lib/env";

const Body = z.object({
  mode: z.enum(["DAILY_FIX", "WEAK_DRILL", "CHALLENGE"]),
  topic: z.string().max(80).nullish(),
  count: z.number().int().min(1).max(20).default(10),
});

/** Cache-first PYQ-Twin practice. Practice items include answers so the app can grade offline. */
export const POST = route(async (req) => {
  const user = await requireUser(req);
  await assertAppAvailable(req);
  rateLimit(req, "ai", user.userId); // may trigger AI twin generation
  const b = await body(req, Body);
  if (b.mode === "CHALLENGE") {
    // Daily challenge does not count against the free practice quota (it is 5 Qs once a day).
    const topic = b.topic ?? challengeTopic(user);
    const qs = await pickPractice(user, topic, LIMITS.CHALLENGE_QUESTIONS);
    const sessionId = await createSession(user.userId, "CHALLENGE", qs.map((q) => q.questionId), { durationSec: LIMITS.CHALLENGE_SECONDS });
    return json({ sessionId, questions: await viewsWithTargets(qs, true), durationSec: LIMITS.CHALLENGE_SECONDS });
  }
  const n = await reservePractice(user, b.count);
  const qs = await pickPractice(user, b.mode === "WEAK_DRILL" ? b.topic ?? null : b.topic ?? null, n);
  const sessionId = await createSession(user.userId, b.mode, qs.map((q) => q.questionId));
  return json({ sessionId, questions: await viewsWithTargets(qs, true) });
});
