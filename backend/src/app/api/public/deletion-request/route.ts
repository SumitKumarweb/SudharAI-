import { z } from "zod";
import { C } from "@/lib/db";
import { body, json, route } from "@/lib/http";
import { rateLimit } from "@/lib/rateLimit";

const Body = z.object({ email: z.string().email().max(120) });

/** Web deletion request (Play Store requirement for users without the app). Processed by an admin. */
export const POST = route(async (req) => {
  rateLimit(req, "auth");
  const { email } = await body(req, Body);
  await (await C.deletionRequests()).updateOne(
    { email: email.toLowerCase(), status: "OPEN" },
    { $setOnInsert: { email: email.toLowerCase(), createdAt: new Date(), status: "OPEN" } },
    { upsert: true },
  );
  return json({ success: true }); // same response whether or not the email exists
});
