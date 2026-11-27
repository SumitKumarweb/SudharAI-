import type { NextRequest } from "next/server";
import { C } from "@/lib/db";
import { json, route } from "@/lib/http";
import { rateLimit } from "@/lib/rateLimit";
import { requireUser } from "@/lib/authGuard";
import { assertAppAvailable, getConfig } from "@/lib/services";
import { istDateKey } from "@/lib/util";
import { langOf } from "@/lib/lang";
import { caItemView } from "@/lib/caView";
import type { DailyCaDoc } from "@/lib/types";

export const dynamic = "force-dynamic";

/**
 * Current affairs — FREE for every user (no quota, no Pro check).
 * ?date=YYYY-MM-DD returns that day's published capsule; default = latest published.
 */
export const GET = route(async (req: NextRequest) => {
  const user = await requireUser(req);
  await assertAppAvailable(req);
  rateLimit(req, "read", user.userId);
  const lang = langOf(req);
  const date = req.nextUrl.searchParams.get("date");
  const col = await C.ca();
  const today = istDateKey();
  const filter = date && /^\d{4}-\d{2}-\d{2}$/.test(date) ? { status: "PUBLISHED" as const, dateKey: date } : { status: "PUBLISHED" as const, dateKey: { $lte: today } };
  const [doc, dates, cfg] = await Promise.all([
    col.findOne(filter, { sort: { dateKey: -1 } }) as Promise<DailyCaDoc | null>,
    col.find({ status: "PUBLISHED", dateKey: { $lte: today } }, { projection: { dateKey: 1 }, sort: { dateKey: -1 }, limit: 30 }).toArray(),
    getConfig(),
  ]);
  return json({
    dateKey: doc?.dateKey ?? null,
    publishedAt: doc?.publishedAt?.toISOString?.() ?? null,
    items: (doc?.items ?? []).filter((i) => i.priority !== "SKIP").map((i) => caItemView(i, lang)),
    dates: dates.map((d) => d.dateKey),
    sources: (cfg.ca?.sources ?? []).filter((s) => s.enabled).map((s) => s.name),
  });
});
