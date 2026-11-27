package com.sudharai.app.data.demo

import com.sudharai.app.core.Lang
import com.sudharai.app.data.remote.CaItemDto
import com.sudharai.app.data.remote.CaMcqDto

/**
 * Demo-mode current affairs. Headlines are clearly marked [Sample] — they are not real news.
 * Static GK lines and MCQ facts are standard textbook facts. The real app gets daily items
 * from official sources (PIB, RBI) through the backend pipeline.
 */
object DemoCa {
    private class S(
        val id: String, val priority: String, val category: String,
        val hi: String, val en: String, val sumHi: String, val sumEn: String,
        val gk: List<String>, val source: String, val url: String,
        val q: String, val opts: List<String>, val ans: Int, val exHi: String, val exEn: String,
    )

    private val days: List<List<S>> = listOf(
        listOf(
            S("d0_1", "HIGH", "ECONOMY", "[Sample] RBI MPC ne repo rate par faisla liya", "[Sample] RBI MPC announces its repo rate decision",
                "Monetary Policy Committee ki meeting ke baad policy rate ka announcement hua.", "The policy rate was announced after the Monetary Policy Committee meeting.",
                listOf("RBI sthapana: 1 April 1935 (RBI Act, 1934)", "RBI HQ: Mumbai", "MPC me 6 members hote hain; RBI Governor chair karte hain"),
                "RBI", "https://www.rbi.org.in/",
                "How many members are there in RBI's Monetary Policy Committee?", listOf("4", "5", "6", "8"), 2,
                "MPC me 6 members hote hain — 3 RBI se, 3 government nominate karti hai.", "The MPC has 6 members — 3 from RBI and 3 nominated by the government."),
            S("d0_2", "HIGH", "SCIENCE", "[Sample] ISRO ne Sriharikota se earth observation satellite launch kiya", "[Sample] ISRO launches an earth observation satellite from Sriharikota",
                "Launch Satish Dhawan Space Centre se hua.", "The launch took place from the Satish Dhawan Space Centre.",
                listOf("ISRO sthapana: 15 August 1969, HQ Bengaluru", "Satish Dhawan Space Centre: Sriharikota, Andhra Pradesh"),
                "PIB", "https://pib.gov.in/",
                "Satish Dhawan Space Centre is located in which state?", listOf("Tamil Nadu", "Kerala", "Andhra Pradesh", "Odisha"), 2,
                "Sriharikota Andhra Pradesh ke Tirupati district me hai.", "Sriharikota is in Andhra Pradesh."),
            S("d0_3", "HIGH", "SCHEMES", "[Sample] PM-KISAN ki nayi kist jaari", "[Sample] New PM-KISAN instalment released",
                "Eligible kisaan parivaron ke bank account me DBT se paisa bheja gaya.", "Money was sent by DBT to eligible farmer families' bank accounts.",
                listOf("PM-KISAN launch: February 2019", "Benefit: ₹6,000 per year, 3 kiston me", "Ministry: Agriculture & Farmers Welfare"),
                "PIB", "https://pib.gov.in/",
                "Under PM-KISAN, how much money does an eligible farmer family get per year?", listOf("₹4,000", "₹6,000", "₹8,000", "₹12,000"), 1,
                "₹6,000 saal ka, ₹2,000 ki 3 kiston me.", "₹6,000 a year in 3 instalments of ₹2,000."),
            S("d0_4", "MEDIUM", "ENVIRONMENT", "[Sample] Namami Gange ke naye projects ka review", "[Sample] Review of new Namami Gange projects",
                "Ganga safai ke projects ki progress dekhi gayi.", "Progress of Ganga clean-up projects was reviewed.",
                listOf("Namami Gange: 2014 me approve hua", "Ganga ka udgam: Gangotri glacier (Gaumukh)"),
                "PIB", "https://pib.gov.in/",
                "The Ganga originates from which glacier?", listOf("Siachen", "Gangotri", "Zemu", "Yamunotri"), 1,
                "Ganga Gangotri glacier ke Gaumukh se nikalti hai.", "The Ganga rises at Gaumukh, the snout of the Gangotri glacier."),
            S("d0_5", "MEDIUM", "SPORTS", "[Sample] India ne Asian championship me gold jeeta", "[Sample] India wins gold at an Asian championship",
                "Indian team ne final me jeet hasil ki.", "The Indian team won the final.",
                listOf("Major Dhyan Chand Khel Ratna: India ka sabse bada khel samman", "National Sports Day: 29 August"),
                "PIB", "https://pib.gov.in/",
                "National Sports Day in India is celebrated on:", listOf("29 August", "15 September", "2 October", "14 November"), 0,
                "29 August Major Dhyan Chand ka janmdin hai.", "29 August is Major Dhyan Chand's birthday."),
        ),
        listOf(
            S("d1_1", "HIGH", "POLITY", "[Sample] Rajya Sabha me naya bill pass hua", "[Sample] A new bill is passed in the Rajya Sabha",
                "Bill ab President ki manzoori ke liye jayega.", "The bill now goes to the President for assent.",
                listOf("Rajya Sabha ke max members: 250", "Vice-President Rajya Sabha ke Chairman hote hain", "Article 111: President ki assent"),
                "PIB", "https://pib.gov.in/",
                "Who is the ex-officio Chairman of the Rajya Sabha?", listOf("President", "Prime Minister", "Vice-President", "Speaker"), 2,
                "Vice-President Rajya Sabha ke ex-officio Chairman hote hain (Article 64).", "The Vice-President is the ex-officio Chairman (Article 64)."),
            S("d1_2", "HIGH", "DEFENCE", "[Sample] Indian Navy ka joint exercise shuru", "[Sample] Indian Navy begins a joint exercise",
                "Exercise me kai deshon ki navies hissa le rahi hain.", "Navies of several countries are taking part.",
                listOf("Indian Navy Day: 4 December", "Navy HQ: New Delhi"),
                "PIB", "https://pib.gov.in/",
                "Indian Navy Day is observed on:", listOf("15 January", "8 October", "4 December", "26 July"), 2,
                "4 December — 1971 ke Operation Trident ki yaad me.", "4 December — to mark Operation Trident in 1971."),
            S("d1_3", "MEDIUM", "APPOINTMENTS", "[Sample] Naye Chief Election Commissioner ne pad sambhala", "[Sample] New Chief Election Commissioner takes charge",
                "Appointment President ne ki.", "The appointment was made by the President.",
                listOf("Election Commission: Article 324", "ECI sthapana: 25 January 1950 (National Voters' Day)"),
                "PIB", "https://pib.gov.in/",
                "Which Article of the Constitution deals with the Election Commission?", listOf("Article 280", "Article 315", "Article 324", "Article 356"), 2,
                "Article 324 me Election Commission ka provision hai.", "Article 324 provides for the Election Commission."),
        ),
    )

    fun dates(today: java.time.LocalDate): List<String> = days.indices.map { today.minusDays(it.toLong()).toString() }

    fun day(index: Int): List<CaItemDto> {
        val en = Lang.english
        return days.getOrNull(index).orEmpty().map { s ->
            CaItemDto(
                id = s.id, priority = s.priority, category = s.category,
                headlineHinglish = s.hi, headline = if (en) s.en else s.hi, summary = if (en) s.sumEn else s.sumHi,
                staticGkNotes = s.gk, sourceName = s.source, sourceUrl = s.url,
                mcqs = listOf(CaMcqDto("${s.id}_q", s.q, s.opts, s.ans, if (en) s.exEn else s.exHi)),
            )
        }
    }
}
