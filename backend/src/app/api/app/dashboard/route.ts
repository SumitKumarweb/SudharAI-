import { C } from "@/lib/db";
import { json, route } from "@/lib/http";
import { rateLimit } from "@/lib/rateLimit";
import { requireUser } from "@/lib/authGuard";
import { assertAppAvailable, userView } from "@/lib/services";
import { daysBetweenIst, istDateKey } from "@/lib/util";

export const dynamic = "force-dynamic";

export const GET = route(async (req) => {
  const user = await requireUser(req);
  await assertAppAvailable(req);
  rateLimit(req, "read", user.userId);
  const today = istDateKey();
  const [doneToday, capsule] = await Promise.all([
    C.attempts().then((c) => c.countDocuments({ userId: user.userId, dateKey: today, sessionType: { $in: ["DAILY_FIX", "WEAK_DRILL"] } })),
    // Today's published capsule, else the latest published one
    C.ca().then((c) => c.findOne({ status: "PUBLISHED", dateKey: { $lte: today } }, { sort: { dateKey: -1 } })),
  ]);
  const view = await userView(user);
  return json({
    greetingName: user.name,
    targetExam: user.targetExam ?? null,
    daysToExam: user.examDate ? Math.max(0, daysBetweenIst(today, user.examDate)) : null,
    streakDays: view.streakDays,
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
  });
});
