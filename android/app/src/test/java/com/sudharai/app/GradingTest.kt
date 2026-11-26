package com.sudharai.app

import com.sudharai.app.core.Grading
import org.junit.Assert.assertEquals
import org.junit.Test

class GradingTest {
    @Test fun skipped() = assertEquals("SKIPPED", Grading.errorTag(null, 1, 30, 45))
    @Test fun correctOnTime() = assertEquals("NONE", Grading.errorTag(1, 1, 40, 45))
    @Test fun correctButSlow() = assertEquals("TIME_TRAP", Grading.errorTag(1, 1, 64, 45)) // 1.42x
    @Test fun wrongAndRushed() = assertEquals("CALCULATION_TRAP", Grading.errorTag(0, 1, 20, 45)) // 0.44x
    @Test fun wrongNormalTime() = assertEquals("CONCEPT_GAP", Grading.errorTag(0, 1, 40, 45))
    @Test fun wrongAndSlowIsTimeTrap() = assertEquals("TIME_TRAP", Grading.errorTag(0, 1, 85, 45))

    @Test fun sscMarking() {
        // 9 correct, 3 wrong, 3 skipped -> 18 - 1.5 = 16.5 / 30, accuracy 9/12 = 75%
        val rows = List(9) { 1 to 1 } + List(3) { 0 to 1 } + List(3) { null to 1 }
        val s = Grading.summarize(rows)
        assertEquals(16.5, s.score, 0.001)
        assertEquals(30.0, s.maxScore, 0.001)
        assertEquals(75.0, s.accuracy, 0.001)
    }
}
