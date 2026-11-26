import { NextResponse, type NextRequest } from "next/server";
import { ZodError, type ZodType } from "zod";

/** Error with a stable machine code the Android app maps to UI (see ApiErrors.kt). */
export class ApiError extends Error {
  constructor(
    public status: number,
    public code: string,
    message = "",
    public extra: Record<string, unknown> = {},
  ) {
    super(message || code);
  }
}

export const Errors = {
  badRequest: (msg = "Invalid request") => new ApiError(400, "BAD_REQUEST", msg),
  unauthorized: (code = "UNAUTHORIZED", msg = "Login required") => new ApiError(401, code, msg),
  tokenExpired: () => new ApiError(401, "TOKEN_EXPIRED", "Access token expired"),
  forbidden: (msg = "Not allowed") => new ApiError(403, "FORBIDDEN", msg),
  blocked: (reason?: string | null) => new ApiError(403, "ACCOUNT_BLOCKED", reason || "Account blocked"),
  sessionMoved: () => new ApiError(409, "SESSION_MOVED_TO_ANOTHER_DEVICE", "Logged in on another device"),
  proRequired: (msg = "Pro Pass required") => new ApiError(403, "PRO_REQUIRED", msg),
  notFound: (what = "Resource") => new ApiError(404, "NOT_FOUND", `${what} not found`),
  quota: (limit: number) => new ApiError(429, "QUOTA_EXCEEDED", `Daily limit of ${limit} reached`),
  rateLimited: (retryAfterSec: number) => new ApiError(429, "RATE_LIMITED", "Too many requests", { retryAfterSec }),
  conflict: (code: string, msg: string) => new ApiError(409, code, msg),
};

export function json(body: unknown, status = 200, headers?: Record<string, string>) {
  return NextResponse.json(body, { status, headers });
}

export function errorResponse(e: unknown) {
  if (e instanceof ApiError) {
    const headers: Record<string, string> = {};
    if (typeof e.extra.retryAfterSec === "number") headers["Retry-After"] = String(e.extra.retryAfterSec);
    return json({ error: { code: e.code, message: e.message, ...e.extra } }, e.status, headers);
  }
  if (e instanceof ZodError) {
    return json({ error: { code: "VALIDATION_ERROR", message: e.issues.map((i) => `${i.path.join(".")}: ${i.message}`).join("; ") } }, 400);
  }
  console.error("[api] unhandled", e);
  return json({ error: { code: "INTERNAL", message: "Server error" } }, 500);
}

type Ctx<P> = { params: Promise<P> };

/** Wraps a route handler with uniform error handling. */
export function route<P = Record<string, string>>(fn: (req: NextRequest, ctx: Ctx<P>) => Promise<Response>) {
  return async (req: NextRequest, ctx: Ctx<P>) => {
    try {
      return await fn(req, ctx);
    } catch (e) {
      return errorResponse(e);
    }
  };
}

export async function body<T>(req: NextRequest, schema: ZodType<T>, maxBytes = 64 * 1024): Promise<T> {
  const len = Number(req.headers.get("content-length") || 0);
  if (len > maxBytes) throw new ApiError(413, "PAYLOAD_TOO_LARGE", "Request too large");
  const text = await req.text();
  if (text.length > maxBytes) throw new ApiError(413, "PAYLOAD_TOO_LARGE", "Request too large");
  let data: unknown;
  try { data = text ? JSON.parse(text) : {}; } catch { throw Errors.badRequest("Invalid JSON"); }
  return schema.parse(data);
}

export function clientIp(req: NextRequest): string {
  return req.headers.get("x-forwarded-for")?.split(",")[0].trim() || req.headers.get("x-real-ip") || "unknown";
}
