import { z } from "zod";
import { C } from "@/lib/db";
import { Errors, body, json, route } from "@/lib/http";
import { requireAdmin } from "@/lib/adminAuth";
import { audit } from "@/lib/services";
import { sanitizeText } from "@/lib/util";

const Body = z.object({
  status: z.enum(["ACTIVE", "BLOCKED"]).optional(),
  blockReason: z.string().max(300).optional(),
  resetDeviceLock: z.boolean().default(false),
  forceLogout: z.boolean().default(false),
}).refine((b) => b.status !== "BLOCKED" || (b.blockReason && b.blockReason.trim().length >= 5), {
  message: "blockReason (min 5 chars) is mandatory when blocking", path: ["blockReason"],
});

/** Block/unblock (instant 403 on next request), force logout, reset device lock + daily switches. */
export const PATCH = route<{ id: string }>(async (req, ctx) => {
  const admin = await requireAdmin(req);
  const { id } = await ctx.params;
  const b = await body(req, Body);
  const users = await C.users();
  if (!(await users.findOne({ userId: id }))) throw Errors.notFound("User");
  const set: Record<string, unknown> = { updatedAt: new Date() };
  if (b.status === "BLOCKED") Object.assign(set, { status: "BLOCKED", blockReason: sanitizeText(b.blockReason!, 300), blockedAt: new Date() });
  if (b.status === "ACTIVE") Object.assign(set, { status: "ACTIVE", blockReason: null, blockedAt: null });
  if (b.forceLogout || b.status === "BLOCKED") Object.assign(set, { activeSessionId: null, refreshTokenHash: null });
  if (b.resetDeviceLock) Object.assign(set, { activeDeviceId: null, activeDeviceName: null, activeSessionId: null, refreshTokenHash: null, deviceSwitchCountToday: 0 });
  await users.updateOne({ userId: id }, { $set: set });
  await audit(req, admin.adminId, "USER_STATUS_UPDATE", id, { ...b });
  const u = (await users.findOne({ userId: id }))!;
  return json({
    success: true, message: "User status and session lock state updated successfully.",
    user: { id, status: u.status, blockReason: u.blockReason ?? null, blockedAt: u.blockedAt ?? null, activeSessionId: u.activeSessionId ?? null, deviceSwitchCountToday: u.deviceSwitchCountToday },
  });
});
