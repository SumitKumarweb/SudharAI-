import { z } from "zod";
import { C } from "@/lib/db";
import { body, json, route } from "@/lib/http";
import { requireAdmin } from "@/lib/adminAuth";
import { audit, getConfig, invalidateConfig } from "@/lib/services";

export const dynamic = "force-dynamic";

export const GET = route(async (req) => {
  await requireAdmin(req);
  return json({ success: true, config: await getConfig(true) });
});

const Body = z.object({
  isMaintenanceMode: z.boolean(),
  maintenanceMessage: z.string().min(5).max(300),
  estimatedEta: z.string().datetime({ offset: true }).nullish(),
  minSupportedVersionCode: z.number().int().min(1),
  latestVersionCode: z.number().int().min(1),
  updateUrl: z.string().url(),
  forceUpdateTitle: z.string().min(3).max(80),
  forceUpdateBody: z.string().min(5).max(300),
  diagnostic: z.object({ questionCount: z.number().int().min(5).max(30), durationSec: z.number().int().min(120).max(3600) }),
  topicTargetTimes: z.record(z.string(), z.number().int().min(10).max(300)),
  examDates: z.record(z.string(), z.string().regex(/^\d{4}-\d{2}-\d{2}$/)),
  ca: z.object({
    autoPublish: z.boolean(),
    sources: z.array(z.object({ name: z.string().min(2).max(30), url: z.string().url().startsWith("https://"), enabled: z.boolean() })).max(10),
  }).optional(),
}).refine((c) => c.latestVersionCode >= c.minSupportedVersionCode, { message: "latestVersionCode must be ≥ minSupportedVersionCode" });

/** Module E: maintenance switch, version policy, diagnostic + time-trap thresholds, exam dates. */
export const PUT = route(async (req) => {
  const admin = await requireAdmin(req);
  const b = await body(req, Body);
  const before = await getConfig(true);
  await (await C.config()).updateOne(
    { _id: "global_config" },
    { $set: { ...b, estimatedEta: b.estimatedEta ?? null, updatedBy: admin.adminId, updatedAt: new Date() } },
    { upsert: true },
  );
  invalidateConfig();
  await audit(req, admin.adminId, "APP_CONFIG_UPDATE", "global_config", {
    maintenance: `${before.isMaintenanceMode} → ${b.isMaintenanceMode}`,
    minVersion: `${before.minSupportedVersionCode} → ${b.minSupportedVersionCode}`,
    latestVersion: `${before.latestVersionCode} → ${b.latestVersionCode}`,
  });
  return json({ success: true, config: await getConfig(true) });
});
