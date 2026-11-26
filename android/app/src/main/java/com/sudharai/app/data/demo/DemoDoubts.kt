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
