import { z } from "zod";
import { body, json, route } from "@/lib/http";
import { rateLimit } from "@/lib/rateLimit";
import { requireUser } from "@/lib/authGuard";
import { markRead } from "@/lib/notify";

const Body = z.object({
  ids: z.array(z.string().min(1).max(40)).max(100).default([]),
  all: z.boolean().default(false),
});

export const POST = route(async (req) => {
  const user = await requireUser(req);
  rateLimit(req, "write", user.userId);
  const b = await body(req, Body);
  await markRead(user.userId, b.ids, b.all);
  return json({ success: true, message: b.all ? "All read" : "Marked read" });
});
