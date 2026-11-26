import { C } from "@/lib/db";
import { json, route } from "@/lib/http";
import { requireUser } from "@/lib/authGuard";

export const POST = route(async (req) => {
  const user = await requireUser(req);
  await (await C.users()).updateOne({ userId: user.userId }, { $set: { activeSessionId: null, refreshTokenHash: null } });
  return json({ success: true });
});
