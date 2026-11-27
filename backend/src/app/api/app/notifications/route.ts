import { json, route } from "@/lib/http";
import { rateLimit } from "@/lib/rateLimit";
import { requireUser } from "@/lib/authGuard";
import { listNotifications } from "@/lib/notify";

export const dynamic = "force-dynamic";

/** In-app inbox: personal items + broadcasts (CA capsule), last 30 days, newest first. */
export const GET = route(async (req) => {
  const user = await requireUser(req);
  rateLimit(req, "read", user.userId);
  return json(await listNotifications(user));
});
