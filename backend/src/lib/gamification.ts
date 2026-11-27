/**
 * XP & levels — must match the app (android core/Gamification.kt).
 *  - attempt +2 XP, correct +10 XP, daily challenge cleared +50 XP, diagnostic done +50 XP
 *  - level L starts at 50·L·(L−1) XP → L2 at 100, L3 at 300, L4 at 600, L5 at 1000 …
 */
export const XP = { ATTEMPT: 2, CORRECT: 10, CHALLENGE: 50, DIAGNOSTIC: 50 } as const;

export const levelStart = (level: number) => 50 * level * (level - 1);

export function levelFor(xp: number) {
  const x = Math.max(0, Math.floor(xp || 0));
  let l = 1;
  while (levelStart(l + 1) <= x) l++;
  return { level: l, xp: x, levelStartXp: levelStart(l), nextLevelXp: levelStart(l + 1) };
}

export const xpFor = (attempted: number, correct: number) => attempted * XP.ATTEMPT + correct * XP.CORRECT;

export function levelTitle(level: number) {
  if (level >= 20) return "Topper";
  if (level >= 12) return "Selection Ready";
  if (level >= 7) return "Serious Aspirant";
  if (level >= 3) return "Aspirant";
  return "Beginner";
}

/** Challenge rule: ≥3 correct out of 5 within the time limit, once per IST day. */
export function challengeCleared(correct: number, totalTimeSec: number, limitSec: number, alreadyDoneToday: boolean) {
  return !alreadyDoneToday && correct >= 3 && totalTimeSec <= limitSec;
}

export interface BadgeInput {
  bestStreak: number;
  tookMock: boolean;
  clearedChallenge: boolean;
  reportsFiled: number;
  diagnosticCompleted: boolean;
  maxQuestionsInADay: number;
  attempted: number;
  accuracy: number | null;
}

export function badges(b: BadgeInput) {
  return [
    { id: "streak7", label: "7-day streak", icon: "flame", unlocked: b.bestStreak >= 7 },
    { id: "first_mock", label: "First mock", icon: "trophy", unlocked: b.tookMock },
    { id: "speedster", label: "Speedster", icon: "bolt", unlocked: b.clearedChallenge },
    { id: "report_hero", label: "Report hero", icon: "flag", unlocked: b.reportsFiled > 0 },
    { id: "diagnosed", label: "Diagnosed", icon: "target", unlocked: b.diagnosticCompleted },
    { id: "century", label: "100 Qs in a day", icon: "check", unlocked: b.maxQuestionsInADay >= 100 },
    { id: "concept_king", label: "Concept king", icon: "crown", unlocked: b.attempted >= 100 && (b.accuracy ?? 0) >= 80 },
    { id: "streak30", label: "30-day streak", icon: "flame", unlocked: b.bestStreak >= 30 },
  ];
}
