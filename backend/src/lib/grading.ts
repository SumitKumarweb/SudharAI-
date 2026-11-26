import type { ErrorTag } from "./types";

/**
 * Mistake classifier — identical to the Android app's core/Grading.kt.
 *  - no option chosen                       → SKIPPED
 *  - time > 1.4 × target (right or wrong)   → TIME_TRAP (takes precedence)
 *  - correct                                → NONE
 *  - wrong and time < 0.5 × target          → CALCULATION_TRAP (rushed / silly slip)
 *  - wrong otherwise                        → CONCEPT_GAP
 */
export const TIME_TRAP_RATIO = 1.4;
export const FAST_RATIO = 0.5;
export const MARK_CORRECT = 2;
export const MARK_WRONG = -0.5;

export function errorTag(selected: number | null, correct: number, timeSec: number, targetSec: number): ErrorTag {
  if (selected === null || selected === undefined) return "SKIPPED";
  const ratio = timeSec / Math.max(1, targetSec);
  if (ratio > TIME_TRAP_RATIO) return "TIME_TRAP";
  if (selected === correct) return "NONE";
  return ratio < FAST_RATIO ? "CALCULATION_TRAP" : "CONCEPT_GAP";
}

export function summarize(rows: { selected: number | null; correct: number }[]) {
  let c = 0, w = 0, s = 0;
  for (const r of rows) {
    if (r.selected === null) s++;
    else if (r.selected === r.correct) c++;
    else w++;
  }
  const attempted = c + w;
  return {
    score: c * MARK_CORRECT + w * MARK_WRONG,
    maxScore: rows.length * MARK_CORRECT,
    correct: c, wrong: w, skipped: s,
    accuracy: attempted === 0 ? 0 : Math.round((c * 1000) / attempted) / 10,
  };
}
