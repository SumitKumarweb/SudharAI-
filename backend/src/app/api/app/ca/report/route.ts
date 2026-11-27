import { z } from "zod";
import { C } from "@/lib/db";
import { ApiError, body, json, route } from "@/lib/http";
import { rateLimit } from "@/lib/rateLimit";
import { requireUser } from "@/lib/authGuard";
import { sanitizeText } from "@/lib/util";

const Body = z.object({
  dateKey: z.string().regex(/^\d{4}-\d{2}-\d{2}$/),
  itemId: z.string().min(2).max(40),
  mcqId: z.string().min(2).max(60).nullish(),
  reason: z.enum(["WRONG_FACT", "WRONG_ANSWER", "OUTDATED", "TYPO", "BROKEN_LINK", "OTHER"]),
  comment: z.string().max(300).nullish(),
});

/** Any user can report a CA item or one of its quiz questions. One report per user per target. */
export const POST = route(async (req) => {
  const user = await requireUser(req);
  rateLimit(req, "write", user.userId);
  const b = await body(req, Body);
  const ca = await C.ca();
  const doc = await ca.findOne({ dateKey: b.dateKey, "items.id": b.itemId }, { projection: { _id: 1 } });
  if (!doc) throw new ApiError(404, "NOT_FOUND", "Ye current affairs item nahi mila");
  const reports = await C.caReports();
  const res = await reports.updateOne(
    { userId: user.userId, dateKey: b.dateKey, itemId: b.itemId, mcqId: b.mcqId ?? null },
    { $setOnInsert: { userId: user.userId, dateKey: b.dateKey, itemId: b.itemId, mcqId: b.mcqId ?? null, reason: b.reason, comment: b.comment ? sanitizeText(b.comment, 300) : null, status: "OPEN", createdAt: new Date() } },
    { upsert: true },
  );
  if (res.upsertedCount) {
    await Promise.all([
      ca.updateOne({ dateKey: b.dateKey }, { $inc: { "items.$[it].reportCount": 1 } }, { arrayFilters: [{ "it.id": b.itemId }] }),
      C.users().then((u) => u.updateOne({ userId: user.userId }, { $inc: { reportsFiled: 1 } })),
    ]);
  }
  return json({ success: true, message: res.upsertedCount ? "Report mil gaya. Team check karegi, thanks!" : "Aap ye pehle hi report kar chuke ho." });
});
