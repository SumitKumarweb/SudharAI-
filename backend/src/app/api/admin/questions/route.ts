import { z } from "zod";
import type { Filter } from "mongodb";
import { C } from "@/lib/db";
import { ApiError, body, json, route } from "@/lib/http";
import { requireAdmin } from "@/lib/adminAuth";
import { audit } from "@/lib/services";
import { id, questionHash } from "@/lib/util";
import type { QuestionDoc } from "@/lib/types";

export const dynamic = "force-dynamic";

/** Module B list: filters for flagged / unverified / base PYQs, exam, subject, topic, source, text search. */
export const GET = route(async (req) => {
  await requireAdmin(req);
  const p = req.nextUrl.searchParams;
  const page = Math.max(1, Number(p.get("page") || 1));
  const limit = Math.min(50, Math.max(1, Number(p.get("limit") || 20)));
  const f: Filter<QuestionDoc> = {};
  if (p.get("reportedOnly") === "true") f.reportedCount = { $gt: 0 };
  if (p.get("isVerified") === "true") f.isVerified = true;
  if (p.get("isVerified") === "false") f.isVerified = false;
  if (p.get("examType")) f.examType = { $in: [p.get("examType") as QuestionDoc["examType"], "ALL"] };
  if (p.get("subject")) f.subject = p.get("subject")!;
  if (p.get("topic")) f.topic = p.get("topic")!;
  if (p.get("sourceType")) f.sourceType = p.get("sourceType") as QuestionDoc["sourceType"];
  if (p.get("diagnosticPool") === "true") f.inDiagnosticPool = true;
  const q = p.get("q")?.trim();
  if (q) f.$or = [{ questionText: { $regex: q.replace(/[.*+?^${}()|[\]\\]/g, "\\$&"), $options: "i" } }, { questionId: q }];

  const col = await C.questions();
  const [rows, totalRecords, topics] = await Promise.all([
    col.find(f).sort({ reportedCount: -1, isVerified: 1, updatedAt: -1 }).skip((page - 1) * limit).limit(limit).toArray(),
    col.countDocuments(f),
    col.distinct("topic"),
  ]);
  return json({ success: true, pagination: { page, limit, totalRecords, totalPages: Math.ceil(totalRecords / limit) }, questions: rows, topics });
});

const QIn = z.object({
  examType: z.enum(["SSC_CGL", "SSC_CHSL", "ALL"]).default("ALL"),
  subject: z.enum(["Quantitative Aptitude", "Reasoning", "English", "General Awareness"]),
  topic: z.string().min(2).max(80),
  subTopic: z.string().max(80).optional(),
  sourceType: z.enum(["PYQ_ORIGINAL", "PYQ_TWIN"]).default("PYQ_ORIGINAL"),
  pyqRef: z.string().max(120).nullish(),
  difficulty: z.enum(["EASY", "MEDIUM", "HARD"]).default("MEDIUM"),
  questionText: z.string().min(5).max(1500),
  options: z.array(z.string().min(1).max(300)).length(4),
  correctIndex: z.number().int().min(0).max(3),
  explanationHinglish: z.string().max(1500).default(""),
  targetTimeSeconds: z.number().int().min(10).max(300).default(45),
  inDiagnosticPool: z.boolean().default(false),
});
const Body = z.object({ questions: z.array(QIn).min(1).max(500) });

/** Bulk import (JSON array; the admin UI converts CSV to this). Admin-entered items are verified. */
export const POST = route(async (req) => {
  const admin = await requireAdmin(req);
  const b = await body(req, Body, 2 * 1024 * 1024);
  const col = await C.questions();
  const now = new Date();
  const docs: QuestionDoc[] = b.questions.map((q) => ({
    ...q, subTopic: q.subTopic, pyqRef: q.pyqRef ?? null, parentPyqId: null, questionId: id("q", 6),
    isVerified: true, reportedCount: 0, reportReasons: [], normHash: questionHash(q.questionText),
    createdBy: admin.adminId, updatedBy: admin.adminId, createdAt: now, updatedAt: now,
  }));
  if (docs.some((d) => new Set(d.options).size !== 4)) throw new ApiError(400, "DUPLICATE_OPTIONS", "Each question needs 4 distinct options");
  const existing = new Set((await col.find({ normHash: { $in: docs.map((d) => d.normHash) } }, { projection: { normHash: 1 } }).toArray()).map((d) => d.normHash));
  const fresh = docs.filter((d, i, arr) => !existing.has(d.normHash) && arr.findIndex((x) => x.normHash === d.normHash) === i);
  if (fresh.length) await col.insertMany(fresh);
  await audit(req, admin.adminId, "QUESTIONS_IMPORT", null, { received: docs.length, inserted: fresh.length });
  return json({ success: true, inserted: fresh.length, skippedDuplicates: docs.length - fresh.length });
});
