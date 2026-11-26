import { z } from "zod";
import { C } from "@/lib/db";
import { ApiError, Errors, body, json, route } from "@/lib/http";
import { rateLimit } from "@/lib/rateLimit";
import { requireUser } from "@/lib/authGuard";
import { LIMITS } from "@/lib/env";
import { PRODUCTS, entitlementService, withIdempotency } from "@/lib/services";
import { acknowledge, verifySubscription } from "@/lib/playBilling";
import { sha256 } from "@/lib/util";

const Body = z.object({
  transactionId: z.string().max(60).default(""),
  productId: z.string(),
  purchaseToken: z.string().min(5).max(4096),
});

/**
 * Validates the purchase token with Google, checks it belongs to this user and was never
 * used by anyone else, acknowledges it, then grants Pro via the shared entitlementService.
 */
export const POST = route(async (req) => {
  const user = await requireUser(req);
  rateLimit(req, "payment", user.userId);
  const b = await body(req, Body);
  const product = PRODUCTS[b.productId];
  if (!product) throw Errors.badRequest("Unknown product");

  const res = await withIdempotency(req, `verify:${user.userId}`, async () => {
    const payments = await C.payments();
    const tokenOwner = await payments.findOne({ purchaseToken: b.purchaseToken, status: "COMPLETED" });
    if (tokenOwner && tokenOwner.userId !== user.userId) throw new ApiError(409, "PURCHASE_TOKEN_USED", "This purchase belongs to another account");

    const sub = await verifySubscription(b.purchaseToken, b.productId);
    if (sub.obfuscatedAccountId && sub.obfuscatedAccountId !== sha256(user.userId).slice(0, 64)) {
      throw new ApiError(403, "PURCHASE_ACCOUNT_MISMATCH", "Purchase was made for a different account");
    }
    if (!sub.acknowledged) await acknowledge(b.purchaseToken, b.productId);

    const order = b.transactionId ? await payments.findOne({ transactionId: b.transactionId, userId: user.userId }) : null;
    await entitlementService.grantProPlan({
      userId: user.userId, until: sub.expiry, source: "GOOGLE_PLAY", productId: b.productId,
      transactionId: order?.transactionId ?? tokenOwner?.transactionId, purchaseToken: b.purchaseToken, amountInr: product.amountInr,
    });
    return {
      status: 200,
      body: { success: true, planTier: "PRO", proExpiresAt: sub.expiry.toISOString(), entitlements: { dailyDoubtLimit: LIMITS.PRO_DOUBTS_PER_DAY, unlimitedMocks: true } },
    };
  });
  return json(res.body, res.status);
});
