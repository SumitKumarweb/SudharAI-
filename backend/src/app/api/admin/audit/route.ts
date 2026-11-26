import { C } from "@/lib/db";
import { json, route } from "@/lib/http";
import { requireAdmin } from "@/lib/adminAuth";

export const dynamic = "force-dynamic";

export const GET = route(async (req) => {
  await requireAdmin(req);
  const rows = await (await C.audit()).find({}).sort({ createdAt: -1 }).limit(100).toArray();
  return json({ success: true, logs: rows });
});
