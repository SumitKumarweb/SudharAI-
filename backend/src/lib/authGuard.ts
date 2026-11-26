import { SignJWT, jwtVerify, errors as joseErrors } from "jose";
import { randomBytes } from "node:crypto";
import type { NextRequest } from "next/server";
import type { WithId } from "mongodb";
import { C } from "./db";
import { env, LIMITS } from "./env";
import { Errors, clientIp } from "./http";
import { checkRate } from "./rateLimit";
import { sha256 } from "./util";
import type { UserDoc } from "./types";

export async function signAccessToken(userId: string, sessionId: string) {
  return new SignJWT({ sid: sessionId, typ: "access" })
    .setProtectedHeader({ alg: "HS256" })
    .setSubject(userId)
    .setIssuedAt()
    .setExpirationTime(`${LIMITS.ACCESS_TOKEN_TTL_SEC}s`)
    .setIssuer("sudharai")
    .sign(env.jwtSecret);
}

/** Opaque refresh token; only its SHA-256 is stored (rotated on every refresh). */
export function newRefreshToken() {
  const token = randomBytes(32).toString("base64url");
  return {
    token,
    hash: sha256(token),
    expiresAt: new Date(Date.now() + LIMITS.REFRESH_TOKEN_TTL_DAYS * 86_400_000),
  };
}

export async function issueTokens(userId: string, sessionId: string) {
  const access = await signAccessToken(userId, sessionId);
  const refresh = newRefreshToken();
  await C.users().then((u) =>
    u.updateOne({ userId }, { $set: { refreshTokenHash: refresh.hash, refreshExpiresAt: refresh.expiresAt } }),
  );
  return { accessToken: access, refreshToken: refresh.token, expiresIn: LIMITS.ACCESS_TOKEN_TTL_SEC };
}

/**
 * Guard for every authenticated app route (PRD §10):
 * 1. verify JWT (401 TOKEN_EXPIRED → app refreshes)  2. BLOCKED → 403  3. single-device lock → 409.
 * The user is ALWAYS taken from the token, never from the request body.
 */
export async function requireUser(req: NextRequest): Promise<WithId<UserDoc>> {
  checkRate(`ip:${clientIp(req)}`, "read");
  const auth = req.headers.get("authorization") || "";
  const token = auth.startsWith("Bearer ") ? auth.slice(7) : "";
  if (!token) throw Errors.unauthorized();
  let sub: string, sid: string;
  try {
    const { payload } = await jwtVerify(token, env.jwtSecret, { issuer: "sudharai" });
    if (payload.typ !== "access" || !payload.sub) throw Errors.unauthorized("TOKEN_INVALID", "Invalid token");
    sub = payload.sub; sid = String(payload.sid);
  } catch (e) {
    if (e instanceof joseErrors.JWTExpired) throw Errors.tokenExpired();
    throw Errors.unauthorized("TOKEN_INVALID", "Invalid token");
  }
  const user = await (await C.users()).findOne({ userId: sub });
  if (!user) throw Errors.unauthorized("TOKEN_INVALID", "User not found");
  if (user.status === "BLOCKED") throw Errors.blocked(user.blockReason);
  if (!user.activeSessionId || user.activeSessionId !== sid) throw Errors.sessionMoved();
  const deviceId = req.headers.get("x-device-id");
  if (deviceId && user.activeDeviceId && deviceId !== user.activeDeviceId) throw Errors.sessionMoved();
  return user;
}

export function isPro(u: Pick<UserDoc, "planTier" | "proExpiresAt">): boolean {
  return u.planTier === "PRO" && (!u.proExpiresAt || new Date(u.proExpiresAt).getTime() > Date.now());
}

export function doubtLimit(u: Pick<UserDoc, "planTier" | "proExpiresAt">) {
  return isPro(u) ? LIMITS.PRO_DOUBTS_PER_DAY : LIMITS.FREE_DOUBTS_PER_DAY;
}
