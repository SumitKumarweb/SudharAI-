import { z } from "zod";
import { C } from "@/lib/db";
import { Errors, body, json, route } from "@/lib/http";
import { rateLimit } from "@/lib/rateLimit";
import { requireUser } from "@/lib/authGuard";
import { PRODUCTS, withIdempotency } from "@/lib/services";
import { id, sha256 } from "@/lib/util";

const Body = z.object({ productId: z.string() });

/** Creates a PENDING order before the Play purchase sheet opens (Idempotency-Key required). */
export const POST = route(async (req) => {
  const user = await requireUser(req);
  rateLimit(req, "payment", user.userId);
  const b = await body(req, Body);
  const product = PRODUCTS[b.productId];
  if (!product) throw Errors.badRequest("Unknown product");
  const res = await withIdempotency(req, `prepare:${user.userId}`, async () => {
    const transactionId = id("txn", 10);
    const now = new Date();
    await (await C.payments()).insertOne({
      transactionId, userId: user.userId, orderSource: "GOOGLE_PLAY", productId: b.productId, amountInr: product.amountInr,
      status: "PENDING", idempotencyKey: req.headers.get("idempotency-key"), createdAt: now, updatedAt: now,
    });
    // Play's obfuscatedAccountId must not contain PII → hash of our userId
    return { status: 200, body: { transactionId, obfuscatedAccountId: sha256(user.userId).slice(0, 64) } };
  });
  return json(res.body, res.status);
});
