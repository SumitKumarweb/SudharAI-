import type { NextRequest } from "next/server";
import { ApiError, json, route } from "@/lib/http";
import { env } from "@/lib/env";
import { runDailyCa } from "@/lib/caPipeline";

export const dynamic = "force-dynamic";
export const maxDuration = 120;

/**
 * Daily CA job. Vercel Cron calls it (see vercel.json) with "Authorization: Bearer $CRON_SECRET".
 * Any other scheduler (cron-job.org, GitHub Actions, crontab + curl) can call it the same way.
 */
export const GET = route(async (req: NextRequest) => {
  const secret = env.cronSecret;
  if (!secret || req.headers.get("authorization") !== `Bearer ${secret}`) throw new ApiError(401, "UNAUTHORIZED", "Bad cron secret");
  return json({ success: true, result: await runDailyCa() });
});
