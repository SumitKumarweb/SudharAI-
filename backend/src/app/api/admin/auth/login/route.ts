import bcrypt from "bcryptjs";
import { z } from "zod";
import { NextResponse } from "next/server";
import { C } from "@/lib/db";
import { env } from "@/lib/env";
import { Errors, body, route } from "@/lib/http";
import { rateLimit } from "@/lib/rateLimit";
import { ADMIN_COOKIE, signAdminToken } from "@/lib/adminAuth";
import { audit } from "@/lib/services";

const Body = z.object({ email: z.string().email().max(120), password: z.string().min(8).max(200), secretPin: z.string().min(4).max(8) });

export const POST = route(async (req) => {
  rateLimit(req, "adminLogin");
  const b = await body(req, Body);
  const admins = await C.admins();
  const admin = await admins.findOne({ email: b.email.toLowerCase() });
  // Always run bcrypt to keep timing similar for unknown emails
  const okPass = await bcrypt.compare(b.password, admin?.passwordHash ?? "$2b$12$invalidinvalidinvalidinvalidinvalidinvalidinvalidinva");
  const okPin = admin ? await bcrypt.compare(b.secretPin, admin.pinHash) : false;
  if (!admin || !okPass || !okPin) throw Errors.unauthorized("ADMIN_LOGIN_FAILED", "Invalid credentials");
  const token = await signAdminToken(admin.adminId, admin.email);
  await admins.updateOne({ adminId: admin.adminId }, { $set: { lastLoginAt: new Date() } });
  await audit(req, admin.adminId, "ADMIN_LOGIN", null, {});
  const res = NextResponse.json({ success: true, token, admin: { id: admin.adminId, name: admin.name, email: admin.email, role: "ADMIN" } });
  res.cookies.set(ADMIN_COOKIE, token, { httpOnly: true, secure: env.isProd, sameSite: "strict", path: "/", maxAge: 8 * 3600 });
  return res;
});
