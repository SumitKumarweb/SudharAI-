import { C } from "@/lib/db";
import { json, route } from "@/lib/http";
import { requireUser } from "@/lib/authGuard";
import { rateLimit } from "@/lib/rateLimit";

/**
 * In-app account deletion (Play policy). Deletes profile + learning data.
 * payment_orders are kept (tax/refund records) but detached from the email.
 * Active Play subscriptions must be cancelled in the Play Store — the app tells the user.
 */
export const DELETE = route(async (req) => {
  const user = await requireUser(req);
  rateLimit(req, "write", user.userId);
  const uid = user.userId;
  await Promise.all([
    C.attempts().then((c) => c.deleteMany({ userId: uid })),
    C.doubts().then((c) => c.deleteMany({ userId: uid })),
    C.sessions().then((c) => c.deleteMany({ userId: uid })),
    C.reports().then((c) => c.deleteMany({ userId: uid })),
    C.notifications().then((c) => c.deleteMany({ userId: uid })),
    C.notifReads().then((c) => c.deleteMany({ userId: uid })),
  ]);
  await (await C.users()).deleteOne({ userId: uid });
  return json({ success: true, message: "Account deleted" });
});
