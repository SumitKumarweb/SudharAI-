import { z } from "zod";
import { C } from "@/lib/db";
import { Errors, body, json, route } from "@/lib/http";
import { requireAdmin } from "@/lib/adminAuth";
import { isPro } from "@/lib/authGuard";
import { audit, entitlementService } from "@/lib/services";
import { sanitizeText } from "@/lib/util";

const Body = z.object({
  isPro: z.boolean(),
  proExpiresAt: z.string().datetime({ offset: true }).optional(),
  proGrantedBy: z.enum(["ADMIN_MANUAL", "PROMO_GRANT"]).default("ADMIN_MANUAL"),
  resetPhotoDoubtsToday: z.boolean().default(false),
  adminNotes: z.string().min(3).max(500), // mandatory reason for manual intervention
});

/** Module C manual override — goes through the same entitlementService as Play Billing. */
export const PATCH = route<{ id: string }>(async (req, ctx) => {
  const admin = await requireAdmin(req);
  const { id } = await ctx.params;
  const b = await body(req, Body);
  const users = await C.users();
  const u = await users.findOne({ userId: id });
  if (!u) throw Errors.notFound("User");
  const previousPlan = isPro(u) ? "PRO" : "FREE";

  if (b.isPro) {
    const until = b.proExpiresAt ? new Date(b.proExpiresAt) : new Date(Date.now() + 30 * 86_400_000);
    if (until.getTime() <= Date.now()) throw Errors.badRequest("Expiry must be in the future");
    await entitlementService.grantProPlan({ userId: id, until, source: b.proGrantedBy, productId: "admin_grant", adminId: admin.adminId });
  } else {
    await entitlementService.revokePro(id, admin.adminId);
  }
  await users.updateOne({ userId: id }, {
    $set: { adminNotes: sanitizeText(b.adminNotes, 500), ...(b.resetPhotoDoubtsToday ? { doubtsUsedToday: 0 } : {}) },
  });
  await audit(req, admin.adminId, b.isPro ? "USER_PRO_UPGRADE" : "USER_PRO_REVOKE", id, {
    previousPlan, newPlan: b.isPro ? "PRO" : "FREE", grantedBy: b.proGrantedBy, expiresAt: b.proExpiresAt ?? null,
    reason: b.adminNotes, resetPhotoDoubtsToday: b.resetPhotoDoubtsToday,
  });
  const fresh = (await users.findOne({ userId: id }))!;
  return json({
    success: true, message: "User subscription access updated.",
    user: { id, isPro: isPro(fresh), proExpiresAt: fresh.proExpiresAt, photoDoubtsUsedToday: fresh.doubtsUsedToday },
  });
});
