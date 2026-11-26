import { NextResponse, type NextRequest } from "next/server";
import { jwtVerify } from "jose";

/** Protects admin UI pages (route group). Admin APIs verify the token themselves too. */
export async function middleware(req: NextRequest) {
  const { pathname } = req.nextUrl;
  if (pathname.startsWith("/admin/login")) return NextResponse.next();
  const token = req.cookies.get("sa_admin")?.value;
  const secret = process.env.ADMIN_JWT_SECRET;
  if (token && secret) {
    try {
      const { payload } = await jwtVerify(token, new TextEncoder().encode(secret), { issuer: "sudharai-admin" });
      if (payload.role === "ADMIN") return NextResponse.next();
    } catch { /* fall through */ }
  }
  const url = req.nextUrl.clone();
  url.pathname = "/admin/login";
  url.searchParams.set("next", pathname);
  return NextResponse.redirect(url);
}

export const config = { matcher: ["/admin/:path*"] };
