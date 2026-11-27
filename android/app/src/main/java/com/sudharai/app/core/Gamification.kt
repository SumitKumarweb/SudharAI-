package com.sudharai.app.core

import com.sudharai.app.data.remote.LevelDto

/**
 * XP & levels — same rules as the server (backend src/lib/gamification.ts).
 *  - attempt: +2 XP, correct: +10 XP, daily challenge cleared: +50 XP, diagnostic done: +50 XP
 *  - level L starts at 50·L·(L−1) XP → L2 at 100, L3 at 300, L4 at 600, L5 at 1000 …
 */
object Gamification {
    const val XP_ATTEMPT = 2
    const val XP_CORRECT = 10
    const val XP_CHALLENGE = 50
    const val XP_DIAGNOSTIC = 50

    fun levelStart(level: Int): Int = 50 * level * (level - 1)

    fun levelFor(xp: Int): LevelDto {
        var l = 1
        while (levelStart(l + 1) <= xp) l++
        return LevelDto(level = l, xp = xp, levelStartXp = levelStart(l), nextLevelXp = levelStart(l + 1))
    }

    fun xpFor(attempted: Int, correct: Int): Int = attempted * XP_ATTEMPT + correct * XP_CORRECT

    fun levelTitle(level: Int): String = when {
        level >= 20 -> "Topper"
        level >= 12 -> "Selection Ready"
        level >= 7 -> "Serious Aspirant"
        level >= 3 -> "Aspirant"
        else -> "Beginner"
    }
}
