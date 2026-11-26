import { GoogleAuth } from "google-auth-library";
import { env } from "./env";
import { ApiError } from "./http";

/**
 * Server-side Google Play subscription verification (Android Publisher API v3, subscriptionsv2).
 * The client is never trusted to grant Pro.
 */
export interface VerifiedSub {
  productId: string;
  expiry: Date;
  obfuscatedAccountId?: string | null;
  acknowledged: boolean;
  state: string;
}

let auth: GoogleAuth | null = null;
function client() {
  if (!env.playServiceAccount) throw new ApiError(500, "BILLING_NOT_CONFIGURED", "PLAY_SERVICE_ACCOUNT_JSON missing");
  auth ??= new GoogleAuth({
    credentials: JSON.parse(env.playServiceAccount),
    scopes: ["https://www.googleapis.com/auth/androidpublisher"],
  });
  return auth.getClient();
}

const BASE = "https://androidpublisher.googleapis.com/androidpublisher/v3/applications";

export async function verifySubscription(purchaseToken: string, expectedProductId: string): Promise<VerifiedSub> {
  if (env.playVerifyMock) {
    const days = expectedProductId.includes("quarterly") ? 90 : 30;
    return { productId: expectedProductId, expiry: new Date(Date.now() + days * 86_400_000), acknowledged: true, state: "SUBSCRIPTION_STATE_ACTIVE" };
  }
  const c = await client();
  const url = `${BASE}/${env.playPackage}/purchases/subscriptionsv2/tokens/${encodeURIComponent(purchaseToken)}`;
  const res = await c.request<{
    subscriptionState: string;
    acknowledgementState: string;
    lineItems?: { productId: string; expiryTime: string }[];
    externalAccountIdentifiers?: { obfuscatedExternalAccountId?: string };
  }>({ url });
  const d = res.data;
  const item = d.lineItems?.find((l) => l.productId === expectedProductId);
  if (!item) throw new ApiError(400, "PURCHASE_PRODUCT_MISMATCH", "Purchase is for a different product");
  if (!["SUBSCRIPTION_STATE_ACTIVE", "SUBSCRIPTION_STATE_IN_GRACE_PERIOD"].includes(d.subscriptionState)) {
    throw new ApiError(402, "PURCHASE_NOT_ACTIVE", `Subscription state: ${d.subscriptionState}`);
  }
  return {
    productId: item.productId,
    expiry: new Date(item.expiryTime),
    obfuscatedAccountId: d.externalAccountIdentifiers?.obfuscatedExternalAccountId ?? null,
    acknowledged: d.acknowledgementState === "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED",
    state: d.subscriptionState,
  };
}

/** Unacknowledged purchases are auto-refunded by Google after 3 days, so acknowledge server-side. */
export async function acknowledge(purchaseToken: string, productId: string) {
  if (env.playVerifyMock) return;
  const c = await client();
  await c.request({
    url: `${BASE}/${env.playPackage}/purchases/subscriptions/${productId}/tokens/${encodeURIComponent(purchaseToken)}:acknowledge`,
    method: "POST",
    data: {},
  });
}
