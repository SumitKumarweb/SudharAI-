import type { NextRequest } from "next/server";
import { z } from "zod";
import { C } from "@/lib/db";
import { body, json, route } from "@/lib/http";
import { requireAdmin } from "@/lib/adminAuth";
import { audit } from "@/lib/services";
import { notify } from "@/lib/notify";

export const dynamic = "force-dynamic";

/** Open CA reports grouped by item (most-reported first), with the item text for quick review. */
export const GET = route(async (req: NextRequest) => {
  await requireAdmin(req);
  const status = req.nextUrl.searchParams.get("status") === "RESOLVED" ? "RESOLVED" : "OPEN";
  const groups = await (await C.caReports()).aggregate<{ _id: { dateKey: string; itemId: string; mcqId: string | null }; count: number; reasons: string[]; comments: (string | null)[]; last: Date }>([
    { $match: { status } },
    { $group: { _id: { dateKey: "$dateKey", itemId: "$itemId", mcqId: "$mcqId" }, count: { $sum: 1 }, reasons: { $addToSet: "$reason" }, comments: { $push: "$comment" }, last: { $max: "$createdAt" } } },
    { $sort: { count: -1, last: -1 } },
    { $limit: 100 },
  ]).toArray();
  const days = await (await C.ca()).find({ dateKey: { $in: [...new Set(groups.map((g) => g._id.dateKey))] } }, { projection: { dateKey: 1, items: 1 } }).toArray();
  const byDay = new Map(days.map((d) => [d.dateKey, d.items]));
  return json({
    success: true,
    reports: groups.map((g) => {
      const item = byDay.get(g._id.dateKey)?.find((i) => i.id === g._id.itemId);
      const mcq = g._id.mcqId ? item?.mcqs.find((m) => m.id === g._id.mcqId) : null;
      return {
        ...g._id, count: g.count, reasons: g.reasons, comments: g.comments.filter(Boolean).slice(0, 5), last: g.last,
        headline: item?.headlineHinglish ?? "(item deleted)", question: mcq?.questionText ?? null, sourceUrl: item?.sourceUrl ?? null,
      };
    }),
  });
});

const Resolve = z.object({ dateKey: z.string(), itemId: z.string(), mcqId: z.string().nullish(), note: z.string().max(200).nullish() });

/** Mark a reported item/question as fixed and tell every reporter. Edit the capsule in CA Studio first. */
export const POST = route(async (req) => {
  const admin = await requireAdmin(req);
  const b = await body(req, Resolve);
  const reports = await C.caReports();
  const filter = { dateKey: b.dateKey, itemId: b.itemId, mcqId: b.mcqId ?? null, status: "OPEN" as const };
  const userIds = await reports.distinct("userId", filter);
  await reports.updateMany(filter, { $set: { status: "RESOLVED" } });
  await Promise.all(userIds.slice(0, 500).map((u) => notify(u, "REPORT", "Aapki CA report check ho gayi", b.note || `${b.dateKey} ka current affairs item review karke update kar diya gaya hai. Thanks!`)));
  await audit(req, admin.adminId, "CA_REPORT_RESOLVE", b.itemId, { dateKey: b.dateKey, mcqId: b.mcqId ?? null, reporters: userIds.length });
  return json({ success: true, notified: userIds.length });
});
