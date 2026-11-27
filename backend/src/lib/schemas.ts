import { z } from "zod";

export const SubmitBody = z.object({
  sessionId: z.string().min(4).max(80),
  sessionType: z.enum(["DIAGNOSTIC", "DAILY_FIX", "WEAK_DRILL", "MOCK", "CHALLENGE"]),
  clientSubmissionId: z.string().min(8).max(80),
  responses: z.array(z.object({
    questionId: z.string().min(1).max(40),
    selectedIndex: z.number().int().min(0).max(3).nullish().transform((v) => v ?? null), // app omits nulls
    timeTakenSec: z.number().min(0).max(36000),
  })).min(1).max(150),
});
