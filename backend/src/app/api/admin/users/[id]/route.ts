import { C } from "@/lib/db";
import { Errors, json, route } from "@/lib/http";
import { requireAdmin } from "@/lib/adminAuth";
import { currentQuota } from "@/lib/quota";
import { isPro } from "@/lib/authGuard";
import { istDateKey } from "@/lib/util";

export const dynamic = "force-dynamic";

export const GET = route<{ id: string }>(async (req, ctx) => {
  await requireAdmin(req);
  const { id } = await ctx.params;
  const u = await (await C.users()).findOne({ userId: id }, { projection: { refreshTokenHash: 0, googleSub: 0 } });
  if (!u) throw Errors.notFound("User");
  const quota = await currentQuota(u);
  const [orders, recentAttempts] = await Promise.all([
    C.payments().then((c) => c.find({ userId: id }).sort({ createdAt: -1 }).limit(10).toArray()),
    C.attempts().then((c) => c.countDocuments({ userId: id, dateKey: istDateKey() })),
  ]);
  return json({
    success: true,
    user: {
      ...u, isPro: isPro(u), doubtsUsedToday: quota.used, dailyDoubtLimit: quota.limit,
      deviceSwitchesToday: u.deviceSwitchDate === istDateKey() ? u.deviceSwitchCountToday : 0,
      attemptsToday: recentAttempts,
    },
    orders,
  });
});
