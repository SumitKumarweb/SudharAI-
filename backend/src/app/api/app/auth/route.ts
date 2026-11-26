import { OAuth2Client } from "google-auth-library";
import { z } from "zod";
import { C } from "@/lib/db";
import { env, LIMITS } from "@/lib/env";
import { ApiError, Errors, body, json, route } from "@/lib/http";
import { rateLimit } from "@/lib/rateLimit";
import { issueTokens } from "@/lib/authGuard";
import { assertAppAvailable, userView } from "@/lib/services";
import { id, istDateKey, sanitizeText } from "@/lib/util";
import type { UserDoc } from "@/lib/types";

const Body = z.object({
  idToken: z.string().min(20).max(4096),
  deviceId: z.string().min(6).max(80),
  deviceName: z.string().max(80).default("Android"),
  fcmToken: z.string().max(4096).nullish(),
});

const google = new OAuth2Client();

/**
 * Google Sign-In → our tokens. Signing in on a new phone moves the single-device lock there
 * (old phone gets 409 SESSION_MOVED_TO_ANOTHER_DEVICE). Max 2 device switches per IST day.
 */
export const POST = route(async (req) => {
  rateLimit(req, "auth");
  const b = await body(req, Body);
  await assertAppAvailable(req);

  let sub: string, email: string, name: string;
  if (!env.isProd && process.env.AI_MOCK === "true" && b.idToken.startsWith("dev:")) {
    // Local testing without Google: idToken "dev:<email>" (never accepted in production)
    email = b.idToken.slice(4).toLowerCase(); sub = "dev_" + email; name = email.split("@")[0];
  } else {
    const ticket = await google.verifyIdToken({ idToken: b.idToken, audience: env.googleClientId }).catch(() => null);
    const p = ticket?.getPayload();
    if (!p?.sub || !p.email || !p.email_verified) throw Errors.unauthorized("GOOGLE_TOKEN_INVALID", "Google sign-in failed");
    sub = p.sub; email = p.email.toLowerCase(); name = sanitizeText(p.name || email.split("@")[0], 80);
  }

  const users = await C.users();
  const now = new Date();
  const today = istDateKey();
  let user = await users.findOne({ googleSub: sub });
  if (!user) {
    const doc: UserDoc = {
      userId: id("usr"), googleSub: sub, name, email, interestedExams: [], onboarded: false,
      planTier: "FREE", proExpiresAt: null, status: "ACTIVE", deviceSwitchCountToday: 0,
      doubtsUsedToday: 0, practiceServedToday: 0, diagnosticCompleted: false, weakTopics: [],
      streakDays: 0, stats: { attempted: 0, correct: 0 }, createdAt: now, updatedAt: now,
    };
    await users.insertOne(doc);
    user = await users.findOne({ googleSub: sub });
  }
  if (!user) throw new ApiError(500, "INTERNAL", "User create failed");
  if (user.status === "BLOCKED") throw Errors.blocked(user.blockReason);

  const switching = !!user.activeDeviceId && user.activeDeviceId !== b.deviceId;
  const switchesToday = user.deviceSwitchDate === today ? user.deviceSwitchCountToday : 0;
  if (switching && switchesToday >= LIMITS.DEVICE_SWITCHES_PER_DAY) {
    throw new ApiError(429, "DEVICE_SWITCH_LIMIT", "Aaj device change limit (2) poori ho gayi. Kal try karo ya support se contact karo.");
  }
  const sessionId = id("sess", 10);
  await users.updateOne({ userId: user.userId }, {
    $set: {
      activeDeviceId: b.deviceId, activeDeviceName: sanitizeText(b.deviceName, 80), activeSessionId: sessionId,
      deviceSwitchCountToday: switching ? switchesToday + 1 : switchesToday, deviceSwitchDate: today,
      ...(b.fcmToken ? { fcmToken: b.fcmToken } : {}), name: user.name || name, updatedAt: now,
    },
  });
  const tokens = await issueTokens(user.userId, sessionId);
  const fresh = (await users.findOne({ userId: user.userId }))!;
  return json({ ...tokens, user: await userView(fresh) });
});
