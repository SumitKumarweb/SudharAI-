import { C } from "@/lib/db";
import { json, route } from "@/lib/http";
import { requireAdmin } from "@/lib/adminAuth";
import { istDateKey } from "@/lib/util";

export const dynamic = "force-dynamic";

export const GET = route(async (req) => {
  await requireAdmin(req);
  const dateKey = req.nextUrl.searchParams.get("dateKey") || istDateKey();
  const doc = await (await C.ca()).findOne({ dateKey });
  const recent = await (await C.ca()).find({}, { projection: { dateKey: 1, status: 1, items: { $size: "$items" } } }).sort({ dateKey: -1 }).limit(14).toArray();
  return json({ success: true, capsule: doc, recent });
});
