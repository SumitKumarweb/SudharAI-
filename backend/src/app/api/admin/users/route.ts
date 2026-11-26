import { C } from "@/lib/db";
import { json, route } from "@/lib/http";
import { requireAdmin } from "@/lib/adminAuth";

export const dynamic = "force-dynamic";

/** Universal search by email, phone, or user ID (exact or prefix). */
export const GET = route(async (req) => {
  await requireAdmin(req);
  const q = (req.nextUrl.searchParams.get("q") || "").trim();
  const users = await C.users();
  const esc = q.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
  const filter = q
    ? { $or: [{ email: { $regex: `^${esc}`, $options: "i" } }, { phone: { $regex: `^${esc}` } }, { userId: q }, { name: { $regex: esc, $options: "i" } }] }
    : {};
  const rows = await users.find(filter, {
    projection: { userId: 1, name: 1, email: 1, phone: 1, planTier: 1, proExpiresAt: 1, status: 1, targetExam: 1, createdAt: 1, lastActiveDate: 1 },
  }).sort({ createdAt: -1 }).limit(25).toArray();
  return json({ success: true, users: rows });
});
