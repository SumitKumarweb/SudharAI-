package com.sudharai.app.core

/**
 * Mistake classifier — identical rules on the server (src/lib/grading.ts).
 *
 *  - Skipped (no option)                     -> SKIPPED
 *  - time > 1.4 × target (right OR wrong)    -> TIME_TRAP   (takes precedence)
 *  - correct                                 -> NONE
 *  - wrong and time < 0.5 × target           -> CALCULATION_TRAP (rushed / silly slip)
 *  - wrong otherwise                         -> CONCEPT_GAP
 *
 * Scoring follows SSC CGL Tier-1 / CHSL: +2 correct, −0.5 wrong, 0 skipped.
 */
object Grading {
    const val TIME_TRAP_RATIO = 1.4
    const val FAST_RATIO = 0.5
    const val MARK_CORRECT = 2.0
    const val MARK_WRONG = -0.5

    fun errorTag(selectedIndex: Int?, correctIndex: Int, timeTakenSec: Int, targetTimeSec: Int): String {
        if (selectedIndex == null) return "SKIPPED"
        val target = targetTimeSec.coerceAtLeast(1)
        val ratio = timeTakenSec.toDouble() / target
        if (ratio > TIME_TRAP_RATIO) return "TIME_TRAP"
        if (selectedIndex == correctIndex) return "NONE"
        return if (ratio < FAST_RATIO) "CALCULATION_TRAP" else "CONCEPT_GAP"
    }

    data class Summary(
        val score: Double, val maxScore: Double, val correct: Int, val wrong: Int,
        val skipped: Int, val accuracy: Double,
    )

    fun summarize(results: List<Pair<Int?, Int>>): Summary {
        var c = 0; var w = 0; var s = 0
        results.forEach { (sel, cor) ->
            when {
                sel == null -> s++
                sel == cor -> c++
                else -> w++
            }
        }
        val attempted = c + w
        return Summary(
            score = c * MARK_CORRECT + w * MARK_WRONG,
            maxScore = results.size * MARK_CORRECT,
            correct = c, wrong = w, skipped = s,
            accuracy = if (attempted == 0) 0.0 else Math.round(c * 1000.0 / attempted) / 10.0,
        )
    }

    fun label(tag: String): String = when (tag) {
        "CONCEPT_GAP" -> "Concept Gap"
        "CALCULATION_TRAP" -> "Calculation Trap"
        "TIME_TRAP" -> "Time Trap"
        "SKIPPED" -> "Skipped"
        else -> "Correct"
    }
}
