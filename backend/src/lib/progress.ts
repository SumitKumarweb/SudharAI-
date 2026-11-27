import { C } from "./db";
import { istDateKey } from "./util";
import type { UserDoc } from "./types";

/** Last n IST date keys, oldest first (today last). */
export function lastDays(n: number) {
  return Array.from({ length: n }, (_, i) => istDateKey(new Date(Date.now() - (n - 1 - i) * 86_400_000)));
}

/** Per-day study seconds / question counts / mistake tags for the last 7 IST days. */
export async function weekSummary(userId: string) {
  const days = lastDays(7);
  const rows = await (await C.attempts()).aggregate<{ _id: string; sec: number; n: number; cg: number; ct: number; tt: number }>([
    { $match: { userId, dateKey: { $in: days } } },
    {
      $group: {
        _id: "$dateKey",
        sec: { $sum: "$timeTakenSec" },
        n: { $sum: 1 },
        cg: { $sum: { $cond: [{ $eq: ["$errorTag", "CONCEPT_GAP"] }, 1, 0] } },
        ct: { $sum: { $cond: [{ $eq: ["$errorTag", "CALCULATION_TRAP"] }, 1, 0] } },
        tt: { $sum: { $cond: [{ $eq: ["$errorTag", "TIME_TRAP"] }, 1, 0] } },
      },
    },
  ]).toArray();
  const by = new Map(rows.map((r) => [r._id, r]));
  return {
    days,
    perDay: days.map((d) => ({ dateKey: d, seconds: by.get(d)?.sec ?? 0, count: by.get(d)?.n ?? 0 })),
    mistakeShare: {
      conceptGap: rows.reduce((a, r) => a + r.cg, 0),
      calculationTrap: rows.reduce((a, r) => a + r.ct, 0),
      timeTrap: rows.reduce((a, r) => a + r.tt, 0),
    },
  };
}

export const dayLetter = (dateKey: string) => "SMTWTFS"[new Date(dateKey + "T12:00:00+05:30").getUTCDay()];

export function accuracyOf(u: Pick<UserDoc, "stats">) {
  return u.stats?.attempted ? Math.round((u.stats.correct * 1000) / u.stats.attempted) / 10 : null;
}
