import { z } from "zod";
import { C } from "@/lib/db";
import { ApiError, Errors, body, json, route } from "@/lib/http";
import { requireAdmin } from "@/lib/adminAuth";
import { audit } from "@/lib/services";
import { questionHash } from "@/lib/util";
import { notify } from "@/lib/notify";

const Patch = z.object({
  questionText: z.string().min(5).max(1500).optional(),
  options: z.array(z.string().min(1).max(300)).length(4).optional(),
  correctIndex: z.number().int().min(0).max(3).optional(),
  explanationHinglish: z.string().max(1500).optional(),
  topic: z.string().min(2).max(80).optional(),
  difficulty: z.enum(["EASY", "MEDIUM", "HARD"]).optional(),
  targetTimeSeconds: z.number().int().min(10).max(300).optional(),
  isVerified: z.boolean().optional(),
  inDiagnosticPool: z.boolean().optional(),
  resetReports: z.boolean().optional(),
});

export const PATCH = route<{ id: string }>(async (req, ctx) => {
  const admin = await requireAdmin(req);
  const { id } = await ctx.params;
  const b = await body(req, Patch);
  if (b.options && new Set(b.options).size !== 4) throw new ApiError(400, "DUPLICATE_OPTIONS", "Options must be distinct");
  const { resetReports, ...fields } = b;
  const set: Record<string, unknown> = { ...fields, updatedBy: admin.adminId, updatedAt: new Date() };
  if (fields.questionText) set.normHash = questionHash(fields.questionText);
  if (resetReports) { set.reportedCount = 0; set.reportReasons = []; }
  const col = await C.questions();
  const before = await col.findOne({ questionId: id });
  if (!before) throw Errors.notFound("Question");
  const updated = await col.findOneAndUpdate({ questionId: id }, { $set: set }, { returnDocument: "after" });
  const changed = Object.keys(fields).filter((k) => JSON.stringify((before as Record<string, unknown>)[k]) !== JSON.stringify((fields as Record<string, unknown>)[k]));
  await audit(req, admin.adminId, "QUESTION_EDIT", id, { changed, resetReports: !!resetReports });
  // Close the loop with everyone who reported this question (only when the reports are resolved).
  if (resetReports && before.reportedCount > 0) {
    const reporters = await (await C.reports()).distinct("userId", { questionId: id });
    await Promise.all(reporters.slice(0, 500).map((u) => notify(u, "REPORT", "Aapki report fix ho gayi", `"${before.questionText.slice(0, 70)}…" — ${changed.length ? "question update kar diya gaya hai" : "check karke sahi paaya gaya"}. Thanks!`)));
  }
  return json({
    success: true,
    message: b.isVerified ? "Question updated and verified successfully." : "Question updated.",
    updatedQuestion: updated,
  });
});

export const DELETE = route<{ id: string }>(async (req, ctx) => {
  const admin = await requireAdmin(req);
  const { id } = await ctx.params;
  const col = await C.questions();
  const q = await col.findOne({ questionId: id });
  if (!q) throw Errors.notFound("Question");
  await col.deleteOne({ questionId: id });
  // Remove it from any mock that referenced it
  await (await C.mocks()).updateMany({ questionIds: id }, { $pull: { questionIds: id } });
  await audit(req, admin.adminId, "QUESTION_DELETE", id, { questionText: q.questionText.slice(0, 200), sourceType: q.sourceType });
  return json({ success: true, message: "Question permanently purged from bank." });
});
