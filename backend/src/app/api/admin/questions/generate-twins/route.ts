import { z } from "zod";
import { C } from "@/lib/db";
import { Errors, body, json, route } from "@/lib/http";
import { rateLimit } from "@/lib/rateLimit";
import { requireAdmin } from "@/lib/adminAuth";
import { audit } from "@/lib/services";
import { generateTwins } from "@/lib/study";

const Body = z.object({ questionId: z.string().min(1).max(40), count: z.number().int().min(1).max(8).default(4) });

/** Generates PYQ twins from a base question; they land unverified in the moderation queue. */
export const POST = route(async (req) => {
  const admin = await requireAdmin(req);
  rateLimit(req, "ai", admin.adminId);
  const b = await body(req, Body);
  const src = await (await C.questions()).findOne({ questionId: b.questionId });
  if (!src) throw Errors.notFound("Question");
  const made = await generateTwins(src, b.count, null, admin.adminId);
  await audit(req, admin.adminId, "TWINS_GENERATE", b.questionId, { created: made.length });
  return json({ success: true, created: made.length, questions: made });
});
