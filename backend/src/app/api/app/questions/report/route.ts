import { z } from "zod";
import { C } from "@/lib/db";
import { Errors, body, json, route } from "@/lib/http";
import { rateLimit } from "@/lib/rateLimit";
import { requireUser } from "@/lib/authGuard";
import { sanitizeText } from "@/lib/util";

const Body = z.object({
  questionId: z.string().min(1).max(40),
  reason: z.enum(["INCORRECT_ANSWER", "TYPO_FORMATTING", "OUT_OF_SYLLABUS"]),
  comment: z.string().max(300).nullish(),
});

const LABEL = { INCORRECT_ANSWER: "Incorrect answer", TYPO_FORMATTING: "Typo / formatting", OUT_OF_SYLLABUS: "Out of syllabus" };

export const POST = route(async (req) => {
  const user = await requireUser(req);
  rateLimit(req, "write", user.userId);
  const b = await body(req, Body);
  const reports = await C.reports();
  // One report per user per question
  const dup = await reports.findOne({ userId: user.userId, questionId: b.questionId });
  if (dup) return json({ success: true, message: "Already reported" });
  const comment = b.comment ? sanitizeText(b.comment, 300) : null;
  const res = await (await C.questions()).updateOne({ questionId: b.questionId }, {
    $inc: { reportedCount: 1 },
    $push: { reportReasons: { $each: [comment ? `${LABEL[b.reason]}: ${comment}` : LABEL[b.reason]], $slice: -20 } },
  });
  if (!res.matchedCount) throw Errors.notFound("Question");
  await reports.insertOne({ userId: user.userId, questionId: b.questionId, reason: b.reason, comment, createdAt: new Date() });
  await (await C.users()).updateOne({ userId: user.userId }, { $inc: { reportsFiled: 1 } });
  return json({ success: true, message: "Reported" });
});
