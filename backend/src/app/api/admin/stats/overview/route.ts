import { C } from "@/lib/db";
import { json, route } from "@/lib/http";
import { rateLimit } from "@/lib/rateLimit";
import { requireAdmin } from "@/lib/adminAuth";
import { istDateKey } from "@/lib/util";

export const dynamic = "force-dynamic";

/** Module D: users, AI calls by feature, cache hit-rate, USD spend, latency p50/p95, moderation queue. */
export const GET = route(async (req) => {
  await requireAdmin(req);
  rateLimit(req, "read");
  const today = istDateKey();
  const [users, ai, qs] = await Promise.all([C.users(), C.aiUsage(), C.questions()]);
  const startOfIstDay = new Date(Date.parse(today + "T00:00:00+05:30"));

  const [totalUsers, newToday, dauToday, proUsersActive, interest] = await Promise.all([
    users.countDocuments({}),
    users.countDocuments({ createdAt: { $gte: startOfIstDay } }),
    users.countDocuments({ lastActiveDate: today }),
    users.countDocuments({ planTier: "PRO", proExpiresAt: { $gt: new Date() } }),
    users.aggregate<{ _id: string; n: number }>([{ $unwind: "$interestedExams" }, { $group: { _id: "$interestedExams", n: { $sum: 1 } } }]).toArray(),
  ]);

  const byFeature = await ai.aggregate<{ _id: string; calls: number; cacheHits: number; cost: number }>([
    { $match: { dateKey: today } },
    { $group: { _id: "$feature", calls: { $sum: 1 }, cacheHits: { $sum: { $cond: ["$cacheHit", 1, 0] } }, cost: { $sum: "$estimatedCostUsd" } } },
  ]).toArray();
  const latencies = (await ai.find({ dateKey: today, cacheHit: false, success: true }, { projection: { latencyMs: 1 } }).limit(5000).toArray())
    .map((d) => d.latencyMs).sort((a, b) => a - b);
  const pct = (p: number) => (latencies.length ? latencies[Math.min(latencies.length - 1, Math.floor((p / 100) * latencies.length))] : 0);

  const total = byFeature.reduce((s, f) => s + f.calls, 0);
  const hits = byFeature.reduce((s, f) => s + f.cacheHits, 0);
  const f = (k: string) => byFeature.find((x) => x._id === k)?.calls ?? 0;
  const [unverifiedQuestions, reportedQuestionsCount] = await Promise.all([
    qs.countDocuments({ isVerified: false }),
    qs.countDocuments({ reportedCount: { $gt: 0 } }),
  ]);

  return json({
    success: true,
    data: {
      users: { totalUsers, newToday, dauToday, proUsersActive, comingSoonInterest: Object.fromEntries(interest.map((i) => [i._id, i.n])) },
      aiMetricsToday: {
        totalCalls: total,
        photoDoubtsCount: f("PHOTO_DOUBT"), pyqTwinCount: f("PYQ_TWIN"), caGenCount: f("CA_GEN"), stepEasierCount: f("STEP_EASIER"),
        cacheHitRatePercent: total ? Math.round((hits / total) * 1000) / 10 : 0,
        estimatedCostUsdToday: Number(byFeature.reduce((s, x) => s + x.cost, 0).toFixed(4)),
        latencyP50Ms: pct(50), latencyP95Ms: pct(95),
      },
      moderation: { unverifiedQuestions, reportedQuestionsCount },
    },
  });
});
