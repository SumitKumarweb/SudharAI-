import { z } from "zod";
import { C } from "@/lib/db";
import { ACTIVE_EXAMS, ALL_EXAMS } from "@/lib/env";
import { body, json, route } from "@/lib/http";
import { rateLimit } from "@/lib/rateLimit";
import { requireUser } from "@/lib/authGuard";
import { userView } from "@/lib/services";

const Body = z.object({
  targetExam: z.enum(ACTIVE_EXAMS),
  examDate: z.string().regex(/^\d{4}-\d{2}-\d{2}$/),
  dailyStudyHours: z.number().int().min(1).max(12),
  interestedExams: z.array(z.string()).max(10).default([]),
});

export const POST = route(async (req) => {
  const user = await requireUser(req);
  rateLimit(req, "write", user.userId);
  const b = await body(req, Body);
  const valid = new Set(ALL_EXAMS.map((e) => e.code));
  const users = await C.users();
  await users.updateOne({ userId: user.userId }, {
    $set: { targetExam: b.targetExam, examDate: b.examDate, dailyStudyHours: b.dailyStudyHours, onboarded: true, updatedAt: new Date() },
    $addToSet: { interestedExams: { $each: b.interestedExams.filter((e) => valid.has(e)) } },
  });
  return json({ user: await userView((await users.findOne({ userId: user.userId }))!) });
});
