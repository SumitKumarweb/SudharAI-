package com.sudharai.app.data.demo

import android.content.Context
import com.sudharai.app.core.Gamification
import com.sudharai.app.core.Grading
import com.sudharai.app.data.remote.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.UUID

@Serializable
data class DemoAttempt(
    val questionId: String, val topic: String, val subject: String,
    val isCorrect: Boolean, val errorTag: String, val dateKey: String,
    val timeSec: Int = 0, val sessionType: String = "DAILY_FIX",
)

@Serializable
data class DemoNotif(val id: String, val type: String, val title: String, val body: String, val createdAt: String, val read: Boolean = false)

@Serializable
data class DemoState(
    val user: UserDto? = null,
    val attempts: List<DemoAttempt> = emptyList(),
    val submissionIds: List<String> = emptyList(),
    val doubtDate: String = "",
    val practiceDate: String = "",
    val practiceServedToday: Int = 0,
    val activeDates: List<String> = emptyList(),
    val xp: Int = 0,
    val bestStreak: Int = 0,
    val challengeDoneDate: String = "",
    val reports: Int = 0,
    val chatDate: String = "",
    val chatUsedToday: Int = 0,
    val notifs: List<DemoNotif> = emptyList(),
)

/**
 * A fake backend that runs inside the app. Same contract and same rules as the real
 * server (IST daily reset, quotas, SSC marking, mistake classifier, XP, Pro gating),
 * so every screen and error path can be tested without a server.
 * State is saved to a file so it survives app restarts; Settings has "Reset demo data".
 */
class FakeApiService(context: Context) : ApiService {
    private val file = File(context.filesDir, "demo_state.json")
    private val lock = Mutex()
    private var state: DemoState = load()
    private val doubts = mutableMapOf<String, List<String>>() // doubtId -> steps

    companion object {
        const val FREE_DOUBTS = 3
        const val PRO_DOUBTS = 30
        const val FREE_CHAT = 10
        const val PRO_CHAT = 200
        const val FREE_PRACTICE_PER_DAY = 10
        private val IST = ZoneId.of("Asia/Kolkata")
        fun today(): String = LocalDate.now(IST).toString()
    }

    private fun load(): DemoState = runCatching {
        ApiJson.decodeFromString<DemoState>(file.readText())
    }.getOrDefault(DemoState())

    private fun save() = runCatching { file.writeText(ApiJson.encodeToString(state)) }

    /** Back to a fresh Free user (keeps onboarding answers) so every flow can be re-tested. */
    fun reset() {
        state = DemoState(
            user = state.user?.copy(
                planTier = "FREE", proExpiresAt = null, diagnosticCompleted = false,
                doubtsUsedToday = 0, dailyDoubtLimit = FREE_DOUBTS, streakDays = 0, overallAccuracy = null, xp = 0, level = 1,
            ),
            notifs = seedNotifs(),
        )
        save()
    }

    private suspend fun latency(ms: Long = 450) = delay(ms)
    private fun fail(e: AppError): Nothing = throw AppException(e)
    private fun requireUser(): UserDto = state.user ?: fail(AppError.Server("TOKEN_INVALID", "Login karo."))
    private fun now(): String = Instant.now().toString()

    private fun freshUser(name: String, email: String) = UserDto(userId = "usr_demo_0001", name = name, email = email, dailyDoubtLimit = FREE_DOUBTS)

    private fun seedNotifs(): List<DemoNotif> {
        val n = Instant.now()
        return listOf(
            DemoNotif("n1", "CA", "Aaj ka CA capsule ready", "3 high-yield items: RBI MPC, ISRO launch, Namami Gange. 2 minute me padho.", n.minusSeconds(3600).toString()),
            DemoNotif("n2", "PRO", "Pro Pass: 30 doubts / day", "Unlimited drills, full error analysis aur unlimited chat unlock karo.", n.minusSeconds(86400 * 2).toString(), read = true),
            DemoNotif("n3", "SYSTEM", "SudharAI me swagat hai!", "Pehle 10-min diagnostic do — hum aapki weak spots pakad lenge.", n.minusSeconds(86400 * 3).toString(), read = true),
        )
    }

    private fun addNotif(type: String, title: String, body: String) {
        state = state.copy(notifs = (listOf(DemoNotif("n_" + UUID.randomUUID().toString().take(6), type, title, body, now())) + state.notifs).take(50))
    }

    private fun withDailyReset(u: UserDto): UserDto {
        if (state.doubtDate == today()) return u
        state = state.copy(doubtDate = today())
        return u.copy(doubtsUsedToday = 0)
    }

    private fun limitFor(u: UserDto) = if (u.isPro) PRO_DOUBTS else FREE_DOUBTS

    private fun updateUser(f: (UserDto) -> UserDto): UserDto {
        val u = f(withDailyReset(requireUser()))
        val streak = streak()
        val lvl = Gamification.levelFor(state.xp)
        val final = u.copy(dailyDoubtLimit = limitFor(u), streakDays = streak, overallAccuracy = accuracy(), xp = state.xp, level = lvl.level)
        state = state.copy(user = final, bestStreak = maxOf(state.bestStreak, streak))
        save()
        return final
    }

    private fun streak(): Int {
        val days = state.activeDates.map { LocalDate.parse(it) }.toSortedSet().reversed()
        var count = 0
        var expect = LocalDate.now(IST)
        if (days.firstOrNull() != expect) expect = expect.minusDays(1)
        for (d in days) { if (d == expect) { count++; expect = expect.minusDays(1) } else if (d < expect) break }
        return count
    }

    private fun accuracy(): Double? {
        val att = state.attempts.filter { it.errorTag != "SKIPPED" }
        if (att.isEmpty()) return null
        return Math.round(att.count { it.isCorrect } * 1000.0 / att.size) / 10.0
    }

    private fun weakTopics(): List<WeakTopicDto> =
        state.attempts.takeLast(300).filter { it.errorTag != "SKIPPED" }.groupBy { it.topic }
            .map { (topic, list) ->
                val wrong = list.filter { it.errorTag != "NONE" }
                WeakTopicDto(
                    subject = list.first().subject, topic = topic,
                    errorRate = Math.round(wrong.size * 100.0 / list.size) / 100.0,
                    primaryErrorTag = wrong.groupingBy { it.errorTag }.eachCount().maxByOrNull { it.value }?.key,
                )
            }
            .filter { it.errorRate > 0 }
            .sortedByDescending { it.errorRate }
            .take(6)

    private fun studySec(date: String) = state.attempts.filter { it.dateKey == date }.sumOf { it.timeSec }

    // ---------------- Config / auth ----------------

    override suspend fun health() = HealthDto("ok", now(), "demo")

    override suspend fun config(): AppConfigDto {
        latency(300)
        return AppConfigDto(
            maintenanceMode = false, minSupportedVersionCode = 1, latestVersionCode = 1,
            exams = listOf(
                ExamOptionDto("SSC_CGL", "SSC CGL", true),
                ExamOptionDto("SSC_CHSL", "SSC CHSL", true),
                ExamOptionDto("BANKING", "Banking (IBPS / SBI)", false),
                ExamOptionDto("RAILWAYS", "Railways (RRB NTPC)", false),
                ExamOptionDto("UPSC", "UPSC", false),
                ExamOptionDto("STATE_PSC", "State PSCs", false),
            ),
        )
    }

    override suspend fun signIn(body: GoogleAuthRequest): AuthResponse = lock.withLock {
        latency()
        if (state.user == null) {
            state = state.copy(user = freshUser("Demo Aspirant", "demo@sudharai.app"), notifs = seedNotifs())
            save()
        }
        AuthResponse("demo_access", "demo_refresh", 3600, updateUser { it })
    }

    override suspend fun onboard(body: OnboardRequest): UserEnvelope = lock.withLock {
        latency()
        if (body.targetExam !in listOf("SSC_CGL", "SSC_CHSL")) fail(AppError.Server("EXAM_NOT_ACTIVE", "Abhi sirf SSC exams active hain."))
        UserEnvelope(updateUser {
            it.copy(targetExam = body.targetExam, examDate = body.examDate, dailyStudyHours = body.dailyStudyHours, onboarded = true)
        })
    }

    override suspend fun notifyMe(body: InterestRequest) = OkResponse(true, "Launch hote hi batayenge!")
    override suspend fun me(): UserEnvelope = lock.withLock { latency(200); UserEnvelope(updateUser { it }) }
    override suspend fun logout() = OkResponse()
    override suspend fun deleteAccount(): OkResponse = lock.withLock { state = DemoState(); save(); OkResponse(true, "Deleted") }

    // ---------------- Dashboard / profile ----------------

    override suspend fun dashboard(): DashboardDto = lock.withLock {
        latency()
        val u = updateUser { it }
        val today = today()
        val doneToday = state.attempts.count { it.dateKey == today && it.sessionType != "DIAGNOSTIC" }
        val weak = weakTopics()
        val week = (6 downTo 0).map { LocalDate.now(IST).minusDays(it.toLong()).toString() }
        val recentWrong = state.attempts.filter { it.dateKey in week }
        val challengeTopic = weak.firstOrNull()?.topic ?: "Percentage"
        DashboardDto(
            greetingName = u.name,
            targetExam = u.targetExam,
            daysToExam = u.examDate?.let { ChronoUnit.DAYS.between(LocalDate.now(IST), LocalDate.parse(it)).toInt().coerceAtLeast(0) },
            streakDays = u.streakDays,
            bestStreak = state.bestStreak,
            weekActive = week.map { it in state.activeDates },
            dailyTarget = DailyTargetDto(doneToday.coerceAtMost(10), 10),
            todayFixTopic = weak.firstOrNull()?.topic,
            weakTopics = weak,
            caCapsuleDate = today,
            highYieldCA = DemoContent.caItems.filter { it.priority != "SKIP" },
            diagnosticCompleted = u.diagnosticCompleted,
            level = Gamification.levelFor(state.xp),
            studySecToday = studySec(today),
            studyTargetSec = (u.dailyStudyHours ?: 4) * 3600,
            weekStudySec = week.sumOf { studySec(it) },
            accuracy = u.overallAccuracy,
            solved = state.attempts.count { it.errorTag != "SKIPPED" },
            mistakeShare = MistakeShareDto(
                recentWrong.count { it.errorTag == "CONCEPT_GAP" },
                recentWrong.count { it.errorTag == "CALCULATION_TRAP" },
                recentWrong.count { it.errorTag == "TIME_TRAP" },
            ),
            challenge = ChallengeDto(
                topic = challengeTopic, title = "5 $challengeTopic Qs, 3 minute me",
                subtitle = "3+ sahi = +${Gamification.XP_CHALLENGE} XP", done = state.challengeDoneDate == today,
            ),
            unreadNotifications = state.notifs.count { !it.read },
            doubtsLeft = (limitFor(u) - u.doubtsUsedToday).coerceAtLeast(0),
        )
    }

    override suspend fun profileStats(): ProfileStatsDto = lock.withLock {
        latency()
        val u = updateUser { it }
        val days = (6 downTo 0).map { LocalDate.now(IST).minusDays(it.toLong()) }
        val att = state.attempts.filter { it.errorTag != "SKIPPED" }
        ProfileStatsDto(
            level = Gamification.levelFor(state.xp),
            accuracy = u.overallAccuracy,
            solved = att.size,
            totalStudySec = state.attempts.sumOf { it.timeSec },
            bestStreak = state.bestStreak,
            weekStudy = days.map { DayStudyDto(it.dayOfWeek.name.take(1), studySec(it.toString())) },
            subjectAccuracy = listOf("Quantitative Aptitude", "Reasoning", "English", "General Awareness").map { sub ->
                val l = att.filter { it.subject == sub }
                SubjectAccuracyDto(sub, if (l.isEmpty()) 0.0 else Math.round(l.count { it.isCorrect } * 1000.0 / l.size) / 10.0, l.size)
            },
            badges = badges(),
        )
    }

    private fun badges(): List<BadgeDto> {
        val att = state.attempts
        val perDay = att.groupingBy { it.dateKey }.eachCount().values.maxOrNull() ?: 0
        val acc = accuracy() ?: 0.0
        return listOf(
            BadgeDto("streak7", "7-day streak", "flame", state.bestStreak >= 7),
            BadgeDto("first_mock", "First mock", "trophy", att.any { it.sessionType == "MOCK" }),
            BadgeDto("speedster", "Speedster", "bolt", state.challengeDoneDate.isNotEmpty()),
            BadgeDto("report_hero", "Report hero", "flag", state.reports > 0),
            BadgeDto("diagnosed", "Diagnosed", "target", state.user?.diagnosticCompleted == true),
            BadgeDto("century", "100 Qs in a day", "check", perDay >= 100),
            BadgeDto("concept_king", "Concept king", "crown", att.size >= 100 && acc >= 80),
            BadgeDto("streak30", "30-day streak", "flame", state.bestStreak >= 30),
        )
    }

    // ---------------- Notifications ----------------

    override suspend fun notifications(): NotificationsResponse = lock.withLock {
        latency(300)
        NotificationsResponse(state.notifs.map { NotificationDto(it.id, it.type, it.title, it.body, it.createdAt, it.read) }, state.notifs.count { !it.read })
    }

    override suspend fun markNotificationsRead(body: MarkReadRequest): NotificationsResponse = lock.withLock {
        state = state.copy(notifs = state.notifs.map { if (body.all || it.id in body.ids) it.copy(read = true) else it }); save()
        NotificationsResponse(state.notifs.map { NotificationDto(it.id, it.type, it.title, it.body, it.createdAt, it.read) }, state.notifs.count { !it.read })
    }

    // ---------------- Tests ----------------

    private fun hideAnswers(q: QuestionDto) = q.copy(correctIndex = null, explanationHinglish = null)

    override suspend fun diagnosticQuestions(): QuestionsResponse = lock.withLock {
        latency(600)
        val u = updateUser { it }
        if (u.diagnosticCompleted && !u.isPro) fail(AppError.ProRequired)
        QuestionsResponse("sess_" + UUID.randomUUID(), DemoContent.diagnosticIds.map { hideAnswers(DemoContent.byId.getValue(it)) }, 600)
    }

    override suspend fun submitDiagnostic(body: SubmitRequest): SubmitResponse = lock.withLock {
        latency(700)
        val first = state.user?.diagnosticCompleted != true
        val res = grade(body, detailed = true, bonusXp = if (first) Gamification.XP_DIAGNOSTIC else 0)
        updateUser { it.copy(diagnosticCompleted = true) }
        res
    }

    override suspend fun practice(body: PracticeRequest): QuestionsResponse = lock.withLock {
        latency(600)
        val u = updateUser { it }
        if (state.practiceDate != today()) state = state.copy(practiceDate = today(), practiceServedToday = 0)
        val isChallenge = body.mode == "CHALLENGE"
        if (!u.isPro && !isChallenge && state.practiceServedToday >= FREE_PRACTICE_PER_DAY) fail(AppError.ProRequired)
        val wanted = if (isChallenge) 5 else body.count
        val count = if (u.isPro || isChallenge) wanted else minOf(wanted, FREE_PRACTICE_PER_DAY - state.practiceServedToday)
        val attempted = state.attempts.map { it.questionId }.toSet()
        val topics = body.topic?.let { listOf(it) } ?: weakTopics().map { it.topic }
        val pool = DemoContent.questions
        val picked = (pool.filter { it.topic in topics && it.questionId !in attempted } +
            pool.filter { it.topic in topics } +
            pool.filter { it.questionId !in attempted } +
            pool.shuffled())
            .distinctBy { it.questionId }
            .take(count)
        if (!isChallenge) state = state.copy(practiceServedToday = state.practiceServedToday + picked.size)
        save()
        QuestionsResponse("sess_" + UUID.randomUUID(), picked, if (isChallenge) 180 else null)
    }

    override suspend fun submitAttempts(body: SubmitRequest): SubmitResponse = lock.withLock {
        latency(500)
        val res = grade(body, detailed = requireUser().isPro || body.sessionType == "CHALLENGE")
        if (body.sessionType == "MOCK") addNotif("RESULT", "Mock result: ${trim(res.score)} / ${trim(res.maxScore)}", "Accuracy ${res.accuracy}%. Result card me galtiyon ka breakdown dekho.")
        res
    }

    override suspend fun mocks(): MockListResponse = lock.withLock {
        latency()
        val u = requireUser()
        val done = state.attempts.map { it.questionId }.toSet()
        MockListResponse(DemoContent.mocks.map { m ->
            MockInfoDto(m.id, m.title, m.ids.size, m.durationMin, locked = m.proOnly && !u.isPro, attempted = m.ids.all { it in done })
        })
    }

    override suspend fun startMock(body: MockStartRequest): QuestionsResponse = lock.withLock {
        latency(700)
        val m = DemoContent.mocks.find { it.id == body.mockId } ?: fail(AppError.Server("NOT_FOUND", "Mock nahi mila."))
        if (m.proOnly && !requireUser().isPro) fail(AppError.ProRequired)
        QuestionsResponse("sess_" + UUID.randomUUID(), m.ids.map { hideAnswers(DemoContent.byId.getValue(it)) }, m.durationMin * 60)
    }

    private fun trim(d: Double) = if (d % 1.0 == 0.0) d.toInt().toString() else d.toString()

    /** Server-side grading: answers come from the bank, never from the client. Idempotent. */
    private fun grade(body: SubmitRequest, detailed: Boolean, bonusXp: Int = 0): SubmitResponse {
        val results = body.responses.mapNotNull { a ->
            val q = DemoContent.byId[a.questionId] ?: return@mapNotNull null
            val correct = q.correctIndex!!
            QuestionResultDto(
                questionId = q.questionId, correctIndex = correct, selectedIndex = a.selectedIndex,
                isCorrect = a.selectedIndex == correct,
                errorTag = Grading.errorTag(a.selectedIndex, correct, a.timeTakenSec, q.targetTimeSec),
                timeTakenSec = a.timeTakenSec, targetTimeSec = q.targetTimeSec,
                explanationHinglish = q.explanationHinglish,
            )
        }
        val s = Grading.summarize(results.map { it.selectedIndex to it.correctIndex })
        val totalTime = results.sumOf { it.timeTakenSec }
        val isChallenge = body.sessionType == "CHALLENGE"
        val challengeCleared = isChallenge && s.correct >= 3 && totalTime <= 180 && state.challengeDoneDate != today()
        var xpEarned = 0
        if (body.clientSubmissionId !in state.submissionIds) {
            val today = today()
            xpEarned = Gamification.xpFor(s.correct + s.wrong, s.correct) + bonusXp + (if (challengeCleared) Gamification.XP_CHALLENGE else 0)
            val before = Gamification.levelFor(state.xp).level
            state = state.copy(
                attempts = state.attempts + results.map { r ->
                    val q = DemoContent.byId.getValue(r.questionId)
                    DemoAttempt(r.questionId, q.topic, q.subject, r.isCorrect, r.errorTag, today, r.timeTakenSec, body.sessionType)
                },
                submissionIds = (state.submissionIds + body.clientSubmissionId).takeLast(200),
                activeDates = (state.activeDates + today).distinct().takeLast(400),
                xp = state.xp + xpEarned,
                challengeDoneDate = if (challengeCleared) today else state.challengeDoneDate,
            )
            val after = Gamification.levelFor(state.xp).level
            if (after > before) addNotif("SYSTEM", "Level up! Ab aap Level $after par ho", "Keep going — ${Gamification.levelTitle(after)} ban gaye.")
            save()
        }
        val tags = results.groupingBy { it.errorTag }.eachCount()
        val weak = results.filter { !it.isCorrect && it.selectedIndex != null }
            .map { DemoContent.byId.getValue(it.questionId).topic }
            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(3).map { it.key }
        return SubmitResponse(
            score = s.score, maxScore = s.maxScore, correct = s.correct, wrong = s.wrong, skipped = s.skipped,
            totalQuestions = results.size, accuracy = s.accuracy, topWeakTopics = weak,
            errorBreakdown = ErrorBreakdownDto(tags["CONCEPT_GAP"] ?: 0, tags["CALCULATION_TRAP"] ?: 0, tags["TIME_TRAP"] ?: 0, tags["SKIPPED"] ?: 0),
            results = results, detailedAnalytics = detailed, xpEarned = xpEarned, totalTimeSec = totalTime,
            challengeCompleted = challengeCleared,
        )
    }

    override suspend fun currentAffairs(date: String?): CaDayDto = lock.withLock {
        latency()
        val dates = DemoCa.dates(LocalDate.now(IST))
        val idx = date?.let { dates.indexOf(it) }?.takeIf { it >= 0 } ?: 0
        CaDayDto(dates[idx], null, DemoCa.day(idx), dates, listOf("PIB", "RBI"))
    }

    override suspend fun reportCa(body: CaReportRequest): OkResponse = lock.withLock {
        state = state.copy(reports = state.reports + 1); save()
        OkResponse(true, com.sudharai.app.core.tr("Report mil gaya. Team check karegi, thanks!", "Report received. Our team will check it, thanks!"))
    }

    override suspend fun report(body: ReportRequest): OkResponse = lock.withLock {
        state = state.copy(reports = state.reports + 1); save()
        OkResponse(true, "Reported")
    }

    // ---------------- Doubts ----------------

    override suspend fun doubt(body: DoubtRequest): DoubtResponse = lock.withLock {
        latency(1500)
        val u = updateUser { it }
        if (u.doubtsUsedToday >= limitFor(u)) fail(AppError.QuotaExceeded(limitFor(u)))
        val text = body.ocrText?.trim().orEmpty()
        val canned = DemoDoubts.match(text)
        if (canned == null && text.length < 8) {
            fail(AppError.Unreadable("Photo me question padh nahi paye. Saaf photo lo aur sirf ek question crop karo. (Quota deduct nahi hua)"))
        }
        val sol = canned ?: DemoDoubts.generic(text)
        val updated = updateUser { it.copy(doubtsUsedToday = it.doubtsUsedToday + 1) }
        val id = "dbt_" + UUID.randomUUID().toString().take(8)
        doubts[id] = sol.steps
        DoubtResponse(id, sol.extracted, sol.steps, sol.trick, cacheHit = canned != null && canned.cached,
            quota = QuotaDto(updated.doubtsUsedToday, updated.dailyDoubtLimit))
    }

    override suspend fun explainEasier(body: ExplainEasierRequest): ExplainEasierResponse {
        latency(1200)
        val step = doubts[body.doubtId]?.getOrNull(body.stepNumber - 1)
            ?: fail(AppError.Server("NOT_FOUND", "Doubt expire ho gaya, dobara photo bhejo."))
        return ExplainEasierResponse(body.doubtId, body.stepNumber, DemoDoubts.easier(step))
    }

    override suspend fun doubtChat(body: ChatRequest): ChatResponse = lock.withLock {
        latency(if (body.imageBase64 != null) 1700 else 1100)
        val u = updateUser { it }
        if (state.chatDate != today()) state = state.copy(chatDate = today(), chatUsedToday = 0)
        val limit = if (u.isPro) PRO_CHAT else FREE_CHAT
        if (state.chatUsedToday >= limit) fail(AppError.Server("CHAT_LIMIT", "Aaj ke $limit chat messages khatam. Pro Pass me unlimited chat milta hai."))
        val reply = if (body.imageBase64 != null) {
            val sol = DemoDoubts.match(body.ocrText.orEmpty()) ?: DemoDoubts.generic(body.ocrText.orEmpty())
            ChatReplyDto("Question mil gaya! Ye raha solution:", sol.steps)
        } else DemoChat.reply(body.message.orEmpty(), body.history)
        state = state.copy(chatUsedToday = state.chatUsedToday + 1); save()
        ChatResponse(reply, QuotaDto(state.chatUsedToday, limit))
    }

    // ---------------- Billing (simulated) ----------------

    override suspend fun billingPrepare(key: String, body: BillingPrepareRequest) =
        BillingPrepareResponse("txn_demo_" + UUID.randomUUID().toString().take(8), "acc_demo")

    override suspend fun billingVerify(key: String, body: BillingVerifyRequest): BillingVerifyResponse = lock.withLock {
        latency(900)
        val days = if (body.productId.contains("quarterly")) 90L else 30L
        val until = LocalDate.now(IST).plusDays(days).toString() + "T23:59:59+05:30"
        val u = updateUser { it.copy(planTier = "PRO", proExpiresAt = until) }
        addNotif("PRO", "Pro Pass active!", "30 doubts/day, unlimited drills aur chat ab unlocked hain.")
        save()
        BillingVerifyResponse(true, "PRO", u.proExpiresAt, EntitlementsDto(PRO_DOUBTS, true))
    }
}
