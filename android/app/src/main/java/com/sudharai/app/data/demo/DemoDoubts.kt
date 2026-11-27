package com.sudharai.app.data.demo

/** Canned Hinglish solutions so Snap Doubt can be tested without Gemini. */
object DemoDoubts {
    data class Solution(val extracted: String, val steps: List<String>, val trick: String?, val cached: Boolean = false)

    private val library = listOf(
        listOf("x+1/x", "1/x", "x³", "x^3") to Solution(
            "If x + 1/x = 3, find x³ + 1/x³",
            listOf(
                "Formula identify karo: (x + 1/x)³ = x³ + 1/x³ + 3(x + 1/x)",
                "Values substitute karo: (3)³ = x³ + 1/x³ + 3(3)",
                "Simplify karo: 27 = x³ + 1/x³ + 9 ⇒ x³ + 1/x³ = 18",
            ),
            "Direct formula: N³ − 3N = 3³ − 3(3) = 18", cached = true,
        ),
        listOf("%", "percent", "pratishat") to Solution(
            "A number's 35% is 140. Find the number.",
            listOf(
                "Number ko x maan lo: x ka 35% = 140, yaani 0.35x = 140",
                "x = 140 ÷ 0.35 nikalo",
                "x = 400. Answer: 400",
            ),
            "35% = 7/20, toh 140 × 20/7 = 400 (mental math me fast)",
        ),
        listOf("train", "km/h", "kmph", "pole") to Solution(
            "A train at 72 km/h crosses a pole in 15 s. Find its length.",
            listOf(
                "Speed ko m/s me badlo: 72 × 5/18 = 20 m/s",
                "Pole cross karne me train apni length jitni doori tay karti hai: Length = Speed × Time",
                "Length = 20 × 15 = 300 m",
            ),
            "km/h → m/s ke liye ×5/18; 72 ka 5/18 = 20 yaad rakho",
        ),
        listOf("days", "din", "work", "kaam") to Solution(
            "A can do a work in 12 days and B in 24 days. In how many days will they finish together?",
            listOf(
                "Total work = LCM(12, 24) = 24 units maan lo",
                "A ki efficiency = 24/12 = 2 units/din, B ki = 24/24 = 1 unit/din",
                "Saath me = 3 units/din ⇒ 24 ÷ 3 = 8 din",
            ),
            "Together = (a × b)/(a + b) = (12 × 24)/36 = 8",
        ),
        listOf("sin", "cos", "tan") to Solution(
            "If tanθ = 3/4, find sinθ.",
            listOf(
                "tanθ = Perpendicular/Base = 3/4, toh P = 3, B = 4 lo",
                "Hypotenuse = √(3² + 4²) = √25 = 5",
                "sinθ = P/H = 3/5",
            ),
            "3-4-5, 5-12-13, 8-15-17 triplets yaad rakho",
        ),
    )

    fun match(ocr: String): Solution? {
        val t = ocr.lowercase().replace(" ", "")
        if (t.isBlank()) return null
        return library.firstOrNull { (keys, _) -> keys.any { t.contains(it.replace(" ", "").lowercase()) } }
            ?.second?.copy(extracted = ocr.trim().take(300))
    }

    fun generic(ocr: String) = Solution(
        extracted = ocr.trim().take(300),
        steps = listOf(
            "Question me di gayi values aur jo poocha gaya hai, use alag-alag likho",
            "Topic ka core formula/concept identify karo aur values usme lagao",
            "Calculation step-by-step karo aur options se match karo (Demo mode: real AI solution backend se aayega)",
        ),
        trick = null,
    )

    fun easier(step: String): String =
        "Simple bhasha me: \"$step\" — iska matlab hai ki hum ek-ek cheez alag karke dekh rahe hain. " +
            "Pehle jo value di hai use pehchano, phir usi value ko formula me jahan-jahan woh expression aata hai wahan rakh do. " +
            "Ek baar paper pe khud likh ke try karo, turant clear ho jayega."
}

/** Canned Hinglish mentor replies for chat in demo mode (real app: Gemini). */
object DemoChat {
    fun reply(raw: String, history: List<com.sudharai.app.data.remote.ChatTurnDto>): com.sudharai.app.data.remote.ChatReplyDto {
        val x = raw.lowercase()
        val askedSimilar = history.lastOrNull { it.role == "ai" }?.text?.contains("25% = 60") == true
        fun r(text: String, steps: List<String> = emptyList()) = com.sudharai.app.data.remote.ChatReplyDto(text, steps)
        return when {
            askedSimilar && Regex("""\b(b|240)\b""").containsMatchIn(x) -> r("Sahi jawab! 25% = 1/4, toh 60 × 4 = 240. Ek aur try karein?")
            askedSimilar && Regex("""\b(a|c|d|200|250|300)\b""").containsMatchIn(x) -> r("Close, par nahi. 25% matlab 1/4 — toh number = 60 × 4. Dobara socho!")
            "step 2" in x -> r("Step 2 me bas itna hai: jahan (x + 1/x) likha hai wahan seedha 3 rakh do. 3³ = 27 aur 3 × 3 = 9. Baaki sirf simplify karna hai.")
            listOf("percent", "%", "pratishat").any { it in x } -> r("Percentage ki 3 sabse kaam ki tricks:", listOf(
                "Fractions yaad karo: 12.5% = 1/8, 16.66% = 1/6, 37.5% = 3/8",
                "Successive change: a + b + ab/100 (20% up, 10% down = +8%)",
                "A, B se x% zyada → B, A se x/(100+x) × 100 % kam",
            ))
            listOf("work", "kaam", "din", "days").any { it in x } -> r("Time & Work ka LCM method — fractions ki zaroorat hi nahi:", listOf(
                "Total kaam = sabke din ka LCM maan lo (12 aur 24 → 24 units)",
                "Efficiency = total ÷ apne din (A = 2/din, B = 1/din)",
                "Saath me = 3/din, toh 24 ÷ 3 = 8 din",
            ))
            listOf("weak", "kamzor").any { it in x } -> r("Home screen pe 'Weak topics' dekho — wahi topics jahan aapki galti rate sabse zyada hai. Aaj ka challenge bhi usi topic pe hai, try karo!")
            listOf("aasaan", "easy", "samajh", "simple").any { it in x } -> r("Ek example se: 100 rupaye 20% badhe → 120. Ab 120 ka 20% ghatao → 24 kam, bacha 96. Isliye '20% up phir 20% down' me hamesha 4% loss hota hai.")
            listOf("similar", "practice", "question do").any { it in x } -> r("Ye try karo: Ek number ka 25% = 60 hai. Number kya hai?  (a) 200  (b) 240  (c) 250  (d) 300 — answer bhejo, main check karunga.")
            listOf("trick", "short").any { it in x } -> r("Short trick: x + 1/x = N ho, toh x³ + 1/x³ = N³ − 3N. N = 3 → 27 − 9 = 18. Exam me 10 second ka kaam!")
            else -> r("Achha sawaal! Thoda detail me likho — topic aur numbers ke saath — ya question ki photo bhej do, main 3 steps me samjha dunga. (Demo mode: real AI backend se aayega)")
        }
    }
}
