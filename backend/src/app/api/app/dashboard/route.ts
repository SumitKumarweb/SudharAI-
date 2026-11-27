import { C } from "@/lib/db";
import { json, route } from "@/lib/http";
import { rateLimit } from "@/lib/rateLimit";
import { requireUser } from "@/lib/authGuard";
import { assertAppAvailable, userView } from "@/lib/services";
import { daysBetweenIst, istDateKey } from "@/lib/util";
import { levelFor, XP } from "@/lib/gamification";
import { unreadCount } from "@/lib/notify";
import { accuracyOf, weekSummary } from "@/lib/progress";
import { challengeTopic } from "@/lib/study";
import { currentQuota } from "@/lib/quota";
import { LIMITS } from "@/lib/env";

export const dynamic = "force-dynamic";

export const GET = route(async (req) => {
  const user = await requireUser(req);
  await assertAppAvailable(req);
  rateLimit(req, "read", user.userId);
  const today = istDateKey();
  const [doneToday, capsule, week, unread, quota, view] = await Promise.all([
    C.attempts().then((c) => c.countDocuments({ userId: user.userId, dateKey: today, sessionType: { $in: ["DAILY_FIX", "WEAK_DRILL", "CHALLENGE"] } })),
    // Today's published capsule, else the latest published one
    C.ca().then((c) => c.findOne({ status: "PUBLISHED", dateKey: { $lte: today } }, { sort: { dateKey: -1 } })),
    weekSummary(user.userId),
    unreadCount(user),
    currentQuota(user),
    userView(user),
  ]);
  const topic = challengeTopic(user);
  return json({
    greetingName: user.name,
    targetExam: user.targetExam ?? null,
    daysToExam: user.examDate ? Math.max(0, daysBetweenIst(today, user.examDate)) : null,
    streakDays: view.streakDays,
    bestStreak: Math.max(user.bestStreak ?? 0, view.streakDays),
    weekActive: week.perDay.map((d) => d.count > 0),
    dailyTarget: { completed: Math.min(doneToday, 10), total: 10 },
    todayFixTopic: user.weakTopics[0]?.topic ?? null,
    weakTopics: user.weakTopics.slice(0, 6),
    caCapsuleDate: capsule?.dateKey ?? null,
    highYieldCA: (capsule?.items ?? [])
      .filter((i) => i.priority !== "SKIP")
      .sort((a, b) => (a.priority === b.priority ? 0 : a.priority === "HIGH" ? -1 : 1))
      .slice(0, 5)
      .map((i) => ({ id: i.id, priority: i.priority, headlineHinglish: i.headlineHinglish, staticGkNotes: i.staticGkNotes, sourceUrl: i.sourceUrl ?? null })),
    diagnosticCompleted: user.diagnosticCompleted,
    level: levelFor(user.xp ?? 0),
    studySecToday: week.perDay[6].seconds,
    studyTargetSec: (user.dailyStudyHours ?? 4) * 3600,
    weekStudySec: week.perDay.reduce((a, d) => a + d.seconds, 0),
    accuracy: accuracyOf(user),
    solved: user.stats?.attempted ?? 0,
    mistakeShare: week.mistakeShare,
    challenge: {
      topic,
      title: `${LIMITS.CHALLENGE_QUESTIONS} ${topic} Qs, ${LIMITS.CHALLENGE_SECONDS / 60} minute me`,
      subtitle: `3+ sahi = +${XP.CHALLENGE} XP`,
      questionCount: LIMITS.CHALLENGE_QUESTIONS,
      timeLimitSec: LIMITS.CHALLENGE_SECONDS,
      rewardXp: XP.CHALLENGE,
      done: user.challengeDoneDate === today,
    },
    unreadNotifications: unread,
    doubtsLeft: Math.max(0, quota.limit - quota.used),
  });
});
