import { json } from "@/lib/http";

export const dynamic = "force-dynamic";

// Cheap warm-up ping for Render cold starts. Deliberately does not touch MongoDB.
export async function GET() {
  return json({ status: "ok", timestamp: new Date().toISOString(), version: process.env.npm_package_version ?? "1.0.0" });
}
