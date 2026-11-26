import { json, route } from "@/lib/http";
import { rateLimit } from "@/lib/rateLimit";
import { getConfig, publicConfig } from "@/lib/services";

export const dynamic = "force-dynamic";

/** Launch check order on the client: maintenance → force update → soft update. */
export const GET = route(async (req) => {
  rateLimit(req, "read");
  return json(publicConfig(await getConfig()));
});
