import { z } from "zod";
import { C } from "@/lib/db";
import { body, json, route } from "@/lib/http";
import { requireAdmin } from "@/lib/adminAuth";
import { audit } from "@/lib/services";
import { id } from "@/lib/util";
import { notify } from "@/lib/notify";

const Mcq = z.object({
  questionText: z.string().min(5).max(600),
  options: z.array(z.string().min(1).max(200)).length(4),
  correctIndex: z.number().int().min(0).max(3),
  explanationHinglish: z.string().max(600).default(""),
  explanationEnglish: z.string().max(600).optional(),
  id: z.string().max(40).optional(),
});
const Item = z.object({
  id: z.string().max(40).optional(),
  priority: z.enum(["HIGH", "MEDIUM", "SKIP"]),
  headlineHinglish: z.string().min(5).max(200),
  headlineEnglish: z.string().max(200).optional(),
  summaryHinglish: z.string().max(500).optional(),
  summaryEnglish: z.string().max(500).optional(),
  category: z.enum(["POLITY", "ECONOMY", "SCHEMES", "APPOINTMENTS", "AWARDS", "SPORTS", "DEFENCE", "SCIENCE", "INTERNATIONAL", "STATES", "ENVIRONMENT", "REPORTS", "OTHER"]).optional(),
  sourceName: z.string().max(40).nullish(),
  reportCount: z.number().int().min(0).optional(),
  staticGkNotes: z.array(z.string().max(200)).max(6).default([]),
  sourceText: z.string().max(800).default(""),
  sourceUrl: z.string().max(500).nullish(),
  mcqs: z.array(Mcq).max(3).default([]),
});
const Body = z.object({
  dateKey: z.string().regex(/^\d{4}-\d{2}-\d{2}$/),
  items: z.array(Item).min(1).max(15),
  status: z.enum(["DRAFT", "PUBLISHED"]).default("PUBLISHED"),
  triggerPushNotification: z.boolean().default(false),
});

/** Module A step 4: one-click commit of the reviewed capsule for a dateKey (upsert). */
export const POST = route(async (req) => {
  const admin = await requireAdmin(req);
  const b = await body(req, Body, 128 * 1024);
  const now = new Date();
  const items = b.items.map((i) => ({ ...i, id: i.id || id("ca", 5), sourceUrl: i.sourceUrl ?? null, mcqs: i.mcqs.map((m) => ({ ...m, id: m.id || id("cq", 5) })) }));
  const prev = await (await C.ca()).findOne({ dateKey: b.dateKey }, { projection: { status: 1 } });
  const res = await (await C.ca()).findOneAndUpdate(
    { dateKey: b.dateKey },
    { $set: { dateKey: b.dateKey, examType: "ALL", status: b.status, items, origin: "EDITOR", updatedAt: now, ...(b.status === "PUBLISHED" ? { publishedAt: now, publishedBy: admin.adminId } : {}) } },
    { upsert: true, returnDocument: "after" },
  );
  await audit(req, admin.adminId, b.status === "PUBLISHED" ? "CA_PUBLISH" : "CA_SAVE_DRAFT", b.dateKey, { items: items.length });
  if (b.status === "PUBLISHED" && prev?.status !== "PUBLISHED") {
    const top = items.find((i) => i.priority === "HIGH") ?? items[0];
    await notify(null, "CA", `Aaj ka CA capsule ready (${items.filter((i) => i.priority !== "SKIP").length} high-yield)`, top.headlineHinglish);
  }
  // Push: FCM is not configured yet (needs Firebase project). Kept explicit so the UI can say so.
  const pushed = false;
  return json({
    success: true,
    message: `Daily Current Affairs capsule for ${b.dateKey} ${b.status === "PUBLISHED" ? "published" : "saved as draft"} successfully.`,
    documentId: res?._id?.toString() ?? null,
    pushNotification: b.triggerPushNotification ? (pushed ? "sent" : "skipped: FCM not configured") : "not requested",
  });
});
