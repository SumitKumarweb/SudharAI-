import { z } from "zod";
import { C } from "@/lib/db";
import { ALL_EXAMS } from "@/lib/env";
import { body, json, route } from "@/lib/http";
import { rateLimit } from "@/lib/rateLimit";
import { requireUser } from "@/lib/authGuard";

const Body = z.object({ exam: z.enum(ALL_EXAMS.map((e) => e.code) as [string, ...string[]]) });

/** "Notify Me" on a Coming Soon exam — demand signal shown in the admin overview. */
export const POST = route(async (req) => {
  const user = await requireUser(req);
  rateLimit(req, "write", user.userId);
  const b = await body(req, Body);
  await (await C.users()).updateOne({ userId: user.userId }, { $addToSet: { interestedExams: b.exam } });
  return json({ success: true, message: "Launch hote hi batayenge!" });
});
