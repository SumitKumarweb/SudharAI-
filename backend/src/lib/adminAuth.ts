import { SignJWT, jwtVerify } from "jose";
import type { NextRequest } from "next/server";
import { env, LIMITS } from "./env";
import { Errors } from "./http";

export const ADMIN_COOKIE = "sa_admin";

export async function signAdminToken(adminId: string, email: string) {
  return new SignJWT({ role: "ADMIN", email })
    .setProtectedHeader({ alg: "HS256" })
    .setSubject(adminId)
    .setIssuedAt()
    .setExpirationTime(LIMITS.ADMIN_TOKEN_TTL)
    .setIssuer("sudharai-admin")
    .sign(env.adminJwtSecret);
}

export async function verifyAdminToken(token: string) {
  const { payload } = await jwtVerify(token, env.adminJwtSecret, { issuer: "sudharai-admin" });
  if (payload.role !== "ADMIN" || !payload.sub) throw new Error("not admin");
  return { adminId: payload.sub, email: String(payload.email) };
}

/** verifyJWT + requireAdminRole (admin PRD §4.1). Accepts Bearer header or the httpOnly cookie. */
export async function requireAdmin(req: NextRequest) {
  const h = req.headers.get("authorization");
  const token = h?.startsWith("Bearer ") ? h.slice(7) : req.cookies.get(ADMIN_COOKIE)?.value;
  if (!token) throw Errors.unauthorized("ADMIN_AUTH_REQUIRED", "Admin login required");
  try {
    return await verifyAdminToken(token);
  } catch {
    throw Errors.unauthorized("ADMIN_AUTH_REQUIRED", "Admin session expired");
  }
}
