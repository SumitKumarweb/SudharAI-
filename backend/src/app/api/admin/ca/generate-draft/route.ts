import { z } from "zod";
import { ApiError, body, json, route } from "@/lib/http";
import { rateLimit } from "@/lib/rateLimit";
import { requireAdmin } from "@/lib/adminAuth";
import { AiError, callWithEscalation } from "@/lib/ai/gemini";
import { CaDraftOut, mocks, prompts } from "@/lib/ai/prompts";
import { id, istDateKey, sanitizeText } from "@/lib/util";

const Body = z.object({
  rawNewsText: z.string().min(20).max(8000),
  sourceUrl: z.string().url().max(500).nullish(),
});

/**
 * Module A step 2: AI structures the editor's VERIFIED bullets (PIB/official) into
 * headline + priority + static GK + MCQ. Facts come only from the bullets (grounding rule);
 * nothing is published until the editor reviews and clicks Publish.
 */
export const POST = route(async (req) => {
  const admin = await requireAdmin(req);
  rateLimit(req, "ai", admin.adminId);
  const b = await body(req, Body, 32 * 1024);
  const bullets = b.rawNewsText.split(/\n+/).map((l) => sanitizeText(l.replace(/^\s*(\d+[.)]|[-•*])\s*/, ""), 600)).filter((l) => l.length > 10).slice(0, 12);
  if (!bullets.length) throw new ApiError(400, "NO_BULLETS", "Paste 1–12 news bullets, one per line");
  try {
    const { data, escalated } = await callWithEscalation({
      feature: "CA_GEN", userId: null, system: prompts.caSystem, prompt: prompts.caUser(bullets),
      schema: CaDraftOut, maxOutputTokens: 2500, timeoutMs: 30_000, mock: () => mocks.ca(bullets),
    }, 3000);
    const items = data.items.map((it) => ({
      id: id("ca", 5),
      priority: it.priority,
      category: it.category,
      headlineHinglish: it.headlineHinglish,
      headlineEnglish: it.headlineEnglish,
      summaryHinglish: it.summaryHinglish,
      summaryEnglish: it.summaryEnglish,
      staticGkNotes: it.staticGkNotes,
      sourceText: bullets[it.sourceIndex - 1] ?? "",
      sourceUrl: b.sourceUrl ?? null,
      mcqs: it.mcqs.map((m) => ({ ...m, id: id("cq", 5) })),
    }));
    return json({ success: true, draft: { dateKey: istDateKey(), items }, escalated });
  } catch (e) {
    if (e instanceof AiError) throw new ApiError(502, "AI_FAILED", `Draft generation failed (${e.kind}). Try again.`);
    throw e;
  }
});
