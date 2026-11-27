import { z } from "zod";
import { C } from "@/lib/db";
import { ApiError, Errors, body, json, route } from "@/lib/http";
import { rateLimit } from "@/lib/rateLimit";
import { requireUser } from "@/lib/authGuard";
import { AiError, callJson, logCacheHit } from "@/lib/ai/gemini";
import { langOf, langRule } from "@/lib/lang";
import { EasierOut, mocks, prompts } from "@/lib/ai/prompts";

const Body = z.object({ doubtId: z.string().min(4).max(40), stepNumber: z.number().int().min(1).max(3) });

/**
 * Escalation model, given ONLY the selected step (looked up server-side — the client cannot
 * inject arbitrary text). Answers are cached per step, so the 2nd student pays nothing.
 */
export const POST = route(async (req) => {
  const user = await requireUser(req);
  rateLimit(req, "ai", user.userId);
  const b = await body(req, Body);
  const doubt = await (await C.doubts()).findOne({ doubtId: b.doubtId, userId: user.userId });
  if (!doubt) throw Errors.notFound("Doubt");
  const step = doubt.steps[b.stepNumber - 1];
  if (!step) throw Errors.badRequest("Invalid step");

  const cache = await C.doubtCache();
  const entry = await cache.findOne({ hashes: doubt.cacheHash });
  const lang = langOf(req);
  const key = lang === "en" ? `en_${b.stepNumber}` : String(b.stepNumber);
  const cached = entry?.easier?.[key];
  if (cached) {
    logCacheHit("STEP_EASIER", user.userId);
    return json({ doubtId: b.doubtId, stepNumber: b.stepNumber, simplifiedExplanation: cached });
  }
  try {
    const out = await callJson({
      tier: "ESCALATION", feature: "STEP_EASIER", userId: user.userId,
      system: prompts.easierSystem + langRule(lang), prompt: prompts.easierUser(step, entry?.extractedText ?? ""),
      schema: EasierOut, maxOutputTokens: 350, timeoutMs: 14_000,
      mock: () => mocks.easier(step),
    });
    if (entry) await cache.updateOne({ _id: entry._id }, { $set: { [`easier.${key}`]: out.simplifiedExplanation } });
    return json({ doubtId: b.doubtId, stepNumber: b.stepNumber, simplifiedExplanation: out.simplifiedExplanation });
  } catch (e) {
    if (e instanceof AiError) throw new ApiError(e.kind === "TIMEOUT" ? 504 : 502, e.kind === "TIMEOUT" ? "AI_TIMEOUT" : "AI_FAILED", "Abhi explain nahi ho paya, dobara try karo.");
    throw e;
  }
});
