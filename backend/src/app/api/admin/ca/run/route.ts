import { z } from "zod";
import { body, json, route } from "@/lib/http";
import { rateLimit } from "@/lib/rateLimit";
import { requireAdmin } from "@/lib/adminAuth";
import { audit } from "@/lib/services";
import { runDailyCa } from "@/lib/caPipeline";
import { AiError } from "@/lib/ai/gemini";
import { ApiError } from "@/lib/http";

export const maxDuration = 120;

const Body = z.object({ dateKey: z.string().regex(/^\d{4}-\d{2}-\d{2}$/).optional(), force: z.boolean().default(false) });

/** "Fetch now" button in CA Studio: runs the same pipeline as the daily cron. */
export const POST = route(async (req) => {
  const admin = await requireAdmin(req);
  rateLimit(req, "ai", admin.adminId);
  const b = await body(req, Body);
  try {
    const result = await runDailyCa({ dateKey: b.dateKey, force: b.force });
    await audit(req, admin.adminId, "CA_AUTO_RUN", result.dateKey, { status: result.status, used: result.used });
    return json({ success: true, result });
  } catch (e) {
    if (e instanceof AiError) throw new ApiError(502, "AI_FAILED", `AI step failed (${e.kind}). Try again.`);
    throw e;
  }
});
