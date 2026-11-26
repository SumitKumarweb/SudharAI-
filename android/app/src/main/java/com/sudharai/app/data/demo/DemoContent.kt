package com.sudharai.app.data.demo

import com.sudharai.app.data.remote.CaItemDto
import com.sudharai.app.data.remote.QuestionDto

/**
 * Dummy SSC-pattern content for demo mode (no backend needed).
 * Original practice questions written in SSC CGL/CHSL Tier-1 style — not copied PYQs.
 */
object DemoContent {
    private const val Q = "Quantitative Aptitude"
    private const val R = "Reasoning"
    private const val E = "English"
    private const val G = "General Awareness"

    /** Rotates options by a stable per-question offset so correct answers spread across A–D. */
    private fun q(id: String, subject: String, topic: String, text: String, options: List<String>, correct: Int, sec: Int, expl: String): QuestionDto {
        val shift = id.sumOf { it.code } % 4
        val rotated = List(4) { i -> options[(i + shift) % 4] }
        val newCorrect = (correct - shift + 4) % 4
        return QuestionDto(id, subject, topic, text, rotated, sec, "MEDIUM", newCorrect, expl)
    }

    val questions: List<QuestionDto> = listOf(
        // ---------------- Quant ----------------
        q("q_101", Q, "Percentage", "Ek number ka 35% = 140 hai. Number kya hai?",
            listOf("400", "420", "380", "350"), 0, 45,
            "Number = 140 ÷ 0.35 = 400. Trick: 35% = 7/20, toh 140 × 20/7 = 400."),
        q("q_102", Q, "Percentage", "Kisi item ka price pehle 20% badhaya gaya, phir 20% ghataya gaya. Net change kya hai?",
            listOf("Koi change nahi", "4% decrease", "4% increase", "2% decrease"), 1, 40,
            "Successive change: a + b + ab/100 = 20 − 20 − 400/100 = −4%. Yaani 4% decrease."),
        q("q_103", Q, "Percentage", "A ki salary B se 25% zyada hai. B ki salary A se kitne % kam hai?",
            listOf("25%", "20%", "30%", "15%"), 1, 45,
            "A = 125, B = 100. Kam = 25/125 × 100 = 20%. Trick: x/(100+x) × 100."),
        q("q_104", Q, "Profit & Loss", "Ek saaman ka CP ₹800 aur SP ₹920 hai. Profit % kitna hai?",
            listOf("12%", "15%", "18%", "20%"), 1, 40,
            "Profit = 920 − 800 = 120. Profit % = 120/800 × 100 = 15%."),
        q("q_105", Q, "Profit & Loss", "Marked price ₹1500 hai aur 20% discount diya gaya. Selling price kya hai?",
            listOf("₹1200", "₹1250", "₹1180", "₹1300"), 0, 35,
            "SP = 1500 × 80/100 = ₹1200."),
        q("q_106", Q, "Algebra", "Agar x + 1/x = 3 hai, toh x³ + 1/x³ ka maan kya hai?",
            listOf("18", "27", "24", "21"), 0, 50,
            "(x + 1/x)³ = x³ + 1/x³ + 3(x + 1/x) → 27 = x³ + 1/x³ + 9 → 18. Trick: N³ − 3N = 27 − 9 = 18."),
        q("q_107", Q, "Algebra", "Agar a + b = 10 aur ab = 21 hai, toh a² + b² = ?",
            listOf("79", "58", "100", "42"), 1, 45,
            "a² + b² = (a + b)² − 2ab = 100 − 42 = 58."),
        q("q_108", Q, "Time & Work", "A ek kaam 12 din me aur B 24 din me karta hai. Dono milkar kitne din me karenge?",
            listOf("6", "8", "9", "10"), 1, 45,
            "1/12 + 1/24 = 3/24 = 1/8. Toh 8 din. LCM method: total work 24, A = 2/din, B = 1/din, together 3/din → 8 din."),
        q("q_109", Q, "Time & Work", "A akela ek kaam 10 din me karta hai, A aur B milkar 6 din me. B akela kitne din me karega?",
            listOf("12", "18", "15", "20"), 2, 50,
            "B = 1/6 − 1/10 = (5 − 3)/30 = 1/15. Toh B akela 15 din."),
        q("q_110", Q, "Trigonometry", "Agar tanθ = 3/4 hai (θ acute angle), toh sinθ = ?",
            listOf("3/5", "4/5", "3/4", "5/3"), 0, 40,
            "Perpendicular 3, base 4, hypotenuse 5 (3-4-5 triplet). sinθ = P/H = 3/5."),
        q("q_111", Q, "Trigonometry", "sin30° + cos60° ka maan kya hai?",
            listOf("1/2", "√3/2", "1", "0"), 2, 30,
            "sin30° = 1/2, cos60° = 1/2. Total = 1."),
        q("q_112", Q, "Ratio & Proportion", "A : B = 2 : 3 aur B : C = 4 : 5 hai. A : B : C kya hai?",
            listOf("2 : 3 : 5", "8 : 12 : 15", "4 : 6 : 5", "8 : 12 : 5"), 1, 45,
            "B ko common banao: A:B = 8:12, B:C = 12:15. Toh A:B:C = 8:12:15."),
        q("q_113", Q, "Simple Interest", "₹5000 par 8% vaarshik dar se 3 saal ka simple interest kitna hoga?",
            listOf("₹1000", "₹1500", "₹1200", "₹1800"), 2, 35,
            "SI = P × R × T / 100 = 5000 × 8 × 3 / 100 = ₹1200."),
        q("q_114", Q, "Average", "Pehle 10 natural numbers ka average kya hai?",
            listOf("5", "5.5", "6", "4.5"), 1, 30,
            "Sum = 10 × 11 / 2 = 55. Average = 55/10 = 5.5. Trick: (first + last)/2 = (1 + 10)/2."),
        q("q_115", Q, "Speed & Distance", "72 km/h ki speed wali train ek pole ko 15 second me cross karti hai. Train ki length kya hai?",
            listOf("250 m", "360 m", "300 m", "200 m"), 2, 45,
            "72 km/h = 72 × 5/18 = 20 m/s. Length = 20 × 15 = 300 m."),
        q("q_116", Q, "Number System", "12, 18 aur 24 ka LCM kya hai?",
            listOf("72", "36", "48", "144"), 0, 35,
            "12 = 2²·3, 18 = 2·3², 24 = 2³·3. LCM = 2³ · 3² = 72."),

        // ---------------- Reasoning ----------------
        q("r_201", R, "Number Series", "Series poori karo: 2, 6, 12, 20, 30, ?",
            listOf("40", "42", "44", "36"), 1, 35,
            "Pattern n(n+1): 1×2, 2×3, 3×4, 4×5, 5×6, agla 6×7 = 42. (Differences 4, 6, 8, 10, 12)"),
        q("r_202", R, "Number Series", "Series poori karo: 3, 9, 27, 81, ?",
            listOf("243", "162", "216", "324"), 0, 25,
            "Har term ×3. 81 × 3 = 243."),
        q("r_203", R, "Coding-Decoding", "Agar CAT = 24 (letters ki position ka sum) hai, toh DOG = ?",
            listOf("24", "27", "26", "25"), 2, 40,
            "C(3) + A(1) + T(20) = 24. D(4) + O(15) + G(7) = 26."),
        q("r_204", R, "Coding-Decoding", "Ek code me BOOK ko CPPL likha jata hai. DESK ko kaise likhenge?",
            listOf("DFTL", "EFTL", "EFUL", "EGTL"), 1, 35,
            "Har letter +1: D→E, E→F, S→T, K→L = EFTL."),
        q("r_205", R, "Analogy", "Doctor : Hospital :: Teacher : ?",
            listOf("Book", "School", "Student", "Chalk"), 1, 20,
            "Doctor hospital me kaam karta hai, teacher school me."),
        q("r_206", R, "Blood Relations", "B, A ki maa hai. C, B ka bhai hai. C, A ka kya lagta hai?",
            listOf("Brother", "Paternal uncle (Chacha)", "Grandfather", "Maternal uncle (Mama)"), 3, 40,
            "Maa ka bhai = Mama (maternal uncle)."),
        q("r_207", R, "Direction Sense", "Ravi 5 km North chalta hai, right mudkar 3 km chalta hai, phir right mudkar 5 km chalta hai. Woh start point se kitni door hai?",
            listOf("3 km", "5 km", "8 km", "13 km"), 0, 45,
            "North 5, East 3, South 5 → North-South cancel. Bacha sirf 3 km East."),
        q("r_208", R, "Odd One Out", "Odd one chuno: 3, 5, 9, 11",
            listOf("3", "5", "9", "11"), 2, 25,
            "3, 5, 11 prime hain; 9 = 3 × 3 prime nahi hai."),
        q("r_209", R, "Letter Series", "Series poori karo: A, C, F, J, O, ?",
            listOf("T", "U", "V", "S"), 1, 40,
            "Gap +2, +3, +4, +5, +6. O(15) + 6 = 21 = U."),
        q("r_210", R, "Calendar", "Agar 1 January 2025 ko Wednesday tha, toh 1 January 2026 ko kaunsa din hoga?",
            listOf("Wednesday", "Friday", "Thursday", "Tuesday"), 2, 40,
            "2025 leap year nahi hai → 365 din = 52 weeks + 1 odd day. Wednesday + 1 = Thursday."),
        q("r_211", R, "Analogy", "4 : 16 :: 7 : ?",
            listOf("28", "49", "56", "14"), 1, 20,
            "4² = 16, toh 7² = 49."),
        q("r_212", R, "Ranking", "40 logon ki row me Ravi left se 15th hai. Right se uski position kya hai?",
            listOf("25th", "27th", "26th", "24th"), 2, 30,
            "Right se = Total − Left + 1 = 40 − 15 + 1 = 26th."),

        // ---------------- English ----------------
        q("e_301", E, "Synonyms", "Choose the synonym of 'ABUNDANT'.",
            listOf("Scarce", "Plentiful", "Rare", "Meagre"), 1, 20,
            "Abundant = bahut zyada = Plentiful. Baaki teeno opposite meaning ke hain."),
        q("e_302", E, "Antonyms", "Choose the antonym of 'ANCIENT'.",
            listOf("Old", "Antique", "Modern", "Archaic"), 2, 20,
            "Ancient = purana; ulta = Modern. Old, Antique, Archaic sab synonyms hain."),
        q("e_303", E, "Idioms", "Meaning of the idiom 'Break the ice':",
            listOf("To break something", "To start a conversation / ease tension", "To feel very cold", "To end a friendship"), 1, 25,
            "Break the ice = kisi awkward situation me baat-cheet shuru karna."),
        q("e_304", E, "Fill in the Blanks", "She has been working here ___ 2019.",
            listOf("for", "since", "from", "by"), 1, 20,
            "Point of time (2019) ke saath 'since'; period of time (5 years) ke saath 'for'."),
        q("e_305", E, "Error Spotting", "Find the error: He / do not / like coffee. / No error",
            listOf("He", "do not", "like coffee", "No error"), 1, 25,
            "Third person singular 'He' ke saath 'does not' aayega, 'do not' nahi."),
        q("e_306", E, "One Word Substitution", "One who knows everything:",
            listOf("Omnipotent", "Omnipresent", "Omniscient", "Optimist"), 2, 20,
            "Omniscient = sab jaanne wala. Omnipotent = sarvashaktimaan, Omnipresent = har jagah maujood."),
        q("e_307", E, "Spelling", "Choose the correctly spelt word.",
            listOf("Accommodate", "Acommodate", "Accomodate", "Acomodate"), 0, 20,
            "Sahi spelling: Accommodate (double c, double m)."),
        q("e_308", E, "Antonyms", "Choose the antonym of 'GENEROUS'.",
            listOf("Kind", "Stingy", "Liberal", "Noble"), 1, 20,
            "Generous = dil khol ke dene wala; ulta = Stingy (kanjoos)."),
        q("e_309", E, "Synonyms", "Choose the synonym of 'CANDID'.",
            listOf("Frank", "Secretive", "Clever", "Rude"), 0, 20,
            "Candid = seedha, saaf baat karne wala = Frank."),
        q("e_310", E, "Active & Passive Voice", "Change into active voice: 'The letter was written by Ram.'",
            listOf("Ram writes the letter.", "Ram wrote the letter.", "Ram has written the letter.", "Ram had written the letter."), 1, 30,
            "'was written' = simple past passive → active me 'wrote'."),

        // ---------------- General Awareness ----------------
        q("g_401", G, "Indian Polity", "Bharatiya Samvidhan ka kaunsa Article 'Equality before Law' deta hai?",
            listOf("Article 12", "Article 14", "Article 19", "Article 21"), 1, 15,
            "Article 14: Equality before law & equal protection of laws."),
        q("g_402", G, "Indian Polity", "India ke Chief Election Commissioner ki niyukti kaun karta hai?",
            listOf("Prime Minister", "Chief Justice of India", "President", "Parliament"), 2, 15,
            "CEC ki niyukti President karte hain (Article 324)."),
        q("g_403", G, "Indian Polity", "Fundamental Duties kis Constitutional Amendment se jode gaye?",
            listOf("42nd", "44th", "52nd", "73rd"), 0, 15,
            "42nd Amendment, 1976 (Swaran Singh Committee ki sifarish pe), Article 51A."),
        q("g_404", G, "History", "Plassey ka yudh kis saal hua tha?",
            listOf("1757", "1764", "1857", "1761"), 0, 15,
            "Battle of Plassey: 1757 (Robert Clive vs Siraj-ud-Daulah). 1764 = Buxar."),
        q("g_405", G, "History", "Indian National Congress (1885) ki sthapana kisne ki?",
            listOf("Dadabhai Naoroji", "A.O. Hume", "W.C. Bonnerjee", "Bal Gangadhar Tilak"), 1, 15,
            "Founder: A.O. Hume. Pehle President: W.C. Bonnerjee."),
        q("g_406", G, "Geography", "India ki sabse lambi nadi kaunsi hai?",
            listOf("Godavari", "Yamuna", "Ganga", "Brahmaputra"), 2, 15,
            "Ganga India ki sabse lambi nadi hai. Godavari = Dakshin Ganga (2nd longest)."),
        q("g_407", G, "Geography", "Tropic of Cancer kis state se NAHI guzarti?",
            listOf("Gujarat", "Rajasthan", "Odisha", "Jharkhand"), 2, 20,
            "Tropic of Cancer 8 states se guzarti hai: Gujarat, Rajasthan, MP, Chhattisgarh, Jharkhand, WB, Tripura, Mizoram. Odisha nahi."),
        q("g_408", G, "Geography", "Kshetrafal (area) me India ka sabse bada state kaunsa hai?",
            listOf("Madhya Pradesh", "Maharashtra", "Rajasthan", "Uttar Pradesh"), 2, 15,
            "Rajasthan area me sabse bada; MP doosre number pe."),
        q("g_409", G, "Science", "Common salt ka chemical formula kya hai?",
            listOf("NaCl", "KCl", "Na₂CO₃", "NaHCO₃"), 0, 15,
            "Common salt = Sodium chloride = NaCl. Na₂CO₃ = washing soda, NaHCO₃ = baking soda."),
        q("g_410", G, "Science", "Vitamin C ki kami se kaunsa rog hota hai?",
            listOf("Rickets", "Scurvy", "Beriberi", "Night blindness"), 1, 15,
            "Vit C → Scurvy, Vit D → Rickets, Vit B1 → Beriberi, Vit A → Night blindness."),
        q("g_411", G, "Science", "Force ki SI unit kya hai?",
            listOf("Joule", "Pascal", "Newton", "Watt"), 2, 15,
            "Force = Newton; Energy = Joule; Pressure = Pascal; Power = Watt."),
        q("g_412", G, "Economy", "Reserve Bank of India ki sthapana kab hui?",
            listOf("1949", "1935", "1947", "1950"), 1, 15,
            "RBI: 1 April 1935, RBI Act 1934 ke tahat. Nationalisation 1949 me hua."),
    )

    val byId = questions.associateBy { it.questionId }

    /** 15 Qs: 5 Quant, 4 Reasoning, 3 English, 3 GA */
    val diagnosticIds = listOf(
        "q_102", "q_104", "q_106", "q_108", "q_110",
        "r_201", "r_204", "r_206", "r_209",
        "e_301", "e_304", "e_305",
        "g_401", "g_404", "g_410",
    )

    data class DemoMock(val id: String, val title: String, val ids: List<String>, val durationMin: Int, val proOnly: Boolean)

    val mocks = listOf(
        DemoMock("mock_s1", "SSC CGL Sample Mini Mock 1", questions.filterIndexed { i, _ -> i % 2 == 0 }.take(20).map { it.questionId }, 15, false),
        DemoMock("mock_s2", "SSC CHSL Sample Mini Mock 2", questions.filterIndexed { i, _ -> i % 2 == 1 }.take(20).map { it.questionId }, 15, false),
        DemoMock("mock_pro1", "Full-Length AI Mock (All 50 Qs)", questions.map { it.questionId }, 50, true),
    )

    /** Sample capsule. Headlines are placeholders; the Static GK lines are stable facts. */
    val caItems = listOf(
        CaItemDto(
            "ca_1", "HIGH", "[Sample] RBI ki Monetary Policy Committee ne repo rate review kiya",
            listOf("RBI sthapana: 1 April 1935 (RBI Act, 1934)", "RBI headquarters: Mumbai", "MPC members: 6 (RBI Governor chair karte hain)"),
        ),
        CaItemDto(
            "ca_2", "HIGH", "[Sample] ISRO ne Sriharikota se naya earth observation satellite launch kiya",
            listOf("ISRO sthapana: 15 August 1969, HQ Bengaluru", "Satish Dhawan Space Centre, Sriharikota (Andhra Pradesh)"),
        ),
        CaItemDto(
            "ca_3", "MEDIUM", "[Sample] Namami Gange mission ke tahat naye projects ka review",
            listOf("Namami Gange programme: 2014 me approve hua", "Ganga: India ki sabse lambi nadi; Gangotri glacier se udgam"),
        ),
    )
}
