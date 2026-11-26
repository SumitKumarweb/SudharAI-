import { z } from "zod";
import { C } from "@/lib/db";
import { Errors, body, json, route } from "@/lib/http";
import { rateLimit } from "@/lib/rateLimit";
import { issueTokens } from "@/lib/authGuard";
import { sha256 } from "@/lib/util";
import { userView } from "@/lib/services";

const Body = z.object({ refreshToken: z.string().min(20).max(200), deviceId: z.string().min(6).max(80) });

/** Rotating refresh: old refresh token stops working as soon as a new pair is issued. */
export const POST = route(async (req) => {
  rateLimit(req, "auth");
  const b = await body(req, Body);
  const users = await C.users();
  const user = await users.findOne({ refreshTokenHash: sha256(b.refreshToken) });
  if (!user || !user.refreshExpiresAt || user.refreshExpiresAt < new Date()) throw Errors.unauthorized("REFRESH_INVALID", "Login again");
  if (user.status === "BLOCKED") throw Errors.blocked(user.blockReason);
  if (user.activeDeviceId !== b.deviceId || !user.activeSessionId) throw Errors.sessionMoved();
  const tokens = await issueTokens(user.userId, user.activeSessionId);
  return json({ ...tokens, user: await userView(user) });
});
