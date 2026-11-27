import { C } from "@/lib/db";
import { json, route } from "@/lib/http";
import { rateLimit } from "@/lib/rateLimit";
import { requireUser } from "@/lib/authGuard";
import { badges, levelFor } from "@/lib/gamification";
import { accuracyOf, dayLetter, weekSummary } from "@/lib/progress";

export const dynamic = "force-dynamic";

const SUBJECTS = ["Quantitative Aptitude", "Reasoning", "English", "General Awareness"];

/** Profile: level, lifetime numbers, 7-day study chart, subject accuracy and badges. */
export const GET = route(async (req) => {
  const user = await requireUser(req);
  rateLimit(req, "read", user.userId);
  const attempts = await C.attempts();
  const [week, totals, bySubject, maxDay, tookMock] = await Promise.all([
    weekSummary(user.userId),
    attempts.aggregate<{ sec: number }>([{ $match: { userId: user.userId } }, { $group: { _id: null, sec: { $sum: "$timeTakenSec" } } }]).toArray(),
    attempts.aggregate<{ _id: string; n: number; ok: number }>([
      { $match: { userId: user.userId, errorTag: { $ne: "SKIPPED" } } },
      { $group: { _id: "$subject", n: { $sum: 1 }, ok: { $sum: { $cond: ["$isCorrect", 1, 0] } } } },
    ]).toArray(),
    attempts.aggregate<{ n: number }>([
      { $match: { userId: user.userId } }, { $group: { _id: "$dateKey", n: { $sum: 1 } } }, { $sort: { n: -1 } }, { $limit: 1 },
    ]).toArray(),
    attempts.countDocuments({ userId: user.userId, sessionType: "MOCK" }, { limit: 1 }),
  ]);
  const subj = new Map(bySubject.map((s) => [s._id, s]));
  const accuracy = accuracyOf(user);
  const bestStreak = Math.max(user.bestStreak ?? 0, user.streakDays ?? 0);
  return json({
    level: levelFor(user.xp ?? 0),
    accuracy,
    solved: user.stats?.attempted ?? 0,
    totalStudySec: totals[0]?.sec ?? 0,
    bestStreak,
    weekStudy: week.perDay.map((d) => ({ label: dayLetter(d.dateKey), seconds: d.seconds })),
    subjectAccuracy: SUBJECTS.map((s) => {
      const r = subj.get(s);
      return { subject: s, accuracy: r?.n ? Math.round((r.ok * 1000) / r.n) / 10 : 0, attempted: r?.n ?? 0 };
    }),
    badges: badges({
      bestStreak, tookMock: tookMock > 0, clearedChallenge: !!user.challengeDoneDate, reportsFiled: user.reportsFiled ?? 0,
      diagnosticCompleted: user.diagnosticCompleted, maxQuestionsInADay: maxDay[0]?.n ?? 0,
      attempted: user.stats?.attempted ?? 0, accuracy,
    }),
  });
});
