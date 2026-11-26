package com.sudharai.app.data.demo

import android.content.Context
import com.sudharai.app.core.Grading
import com.sudharai.app.data.remote.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.UUID

@Serializable
data class DemoAttempt(
    val questionId: String, val topic: String, val subject: String,
    val isCorrect: Boolean, val errorTag: String, val dateKey: String,
)

@Serializable
data class DemoState(
    val user: UserDto? = null,
    val attempts: List<DemoAttempt> = emptyList(),
    val submissionIds: List<String> = emptyList(),
    val doubtDate: String = "",
    val practiceDate: String = "",
    val practiceServedToday: Int = 0,
    val activeDates: List<String> = emptyList(),
)

/**
 * A fake backend that runs inside the app. Same contract and same rules as the real
 * server (IST daily reset, quotas, SSC marking, mistake classifier, Pro gating),
 * so every screen and error path can be tested without a server.
 * State is saved to a file so it survives app restarts; Profile has "Reset demo data".
 */
class FakeApiService(context: Context) : ApiService {
    private val file = File(context.filesDir, "demo_state.json")
    private val lock = Mutex()
    private var state: DemoState = load()
    private val doubts = mutableMapOf<String, List<String>>() // doubtId -> steps

    companion object {
        const val FREE_DOUBTS = 3
        const val PRO_DOUBTS = 30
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
        state = DemoState(user = state.user?.copy(
            planTier = "FREE", proExpiresAt = null, diagnosticCompleted = false,
            doubtsUsedToday = 0, dailyDoubtLimit = FREE_DOUBTS, streakDays = 0, overallAccuracy = null,
        ))
        save()
    }

    private suspend fun latency(ms: Long = 450) = delay(ms)

    private fun fail(e: AppError): Nothing = throw AppException(e)

    private fun requireUser(): UserDto = state.user ?: fail(AppError.Server("TOKEN_INVALID", "Login karo."))

    private fun freshUser(name: String, email: String) = UserDto(
        userId = "usr_demo_0001", name = name, email = email, dailyDoubtLimit = FREE_DOUBTS,
    )

    /** Lazy IST reset of the daily doubt counter (same as server). */
    private fun withDailyReset(u: UserDto): UserDto {
        if (state.doubtDate == today()) return u
        state = state.copy(doubtDate = today())
        return u.copy(doubtsUsedToday = 0)
    }

    private fun limitFor(u: UserDto) = if (u.isPro) PRO_DOUBTS else FREE_DOUBTS

    private fun updateUser(f: (UserDto) -> UserDto): UserDto {
        val u = f(withDailyReset(requireUser()))
        val final = u.copy(dailyDoubtLimit = limitFor(u), streakDays = streak(), overallAccuracy = accuracy())
        state = state.copy(user = final); save()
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

    // ---------------- Config / auth ----------------

    override suspend fun health() = HealthDto("ok", java.time.Instant.now().toString(), "demo")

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
        val u = state.user ?: freshUser("Demo Aspirant", "demo@sudharai.app").also { state = state.copy(user = it); save() }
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

    override suspend fun deleteAccount(): OkResponse = lock.withLock {
        state = DemoState(); save(); OkResponse(true, "Deleted")
    }

    // ---------------- Dashboard ----------------

    override suspend fun dashboard(): DashboardDto = lock.withLock {
        latency()
        val u = updateUser { it }
        val today = today()
        val doneToday = state.attempts.count { it.dateKey == today }
        val weak = weakTopics()
        DashboardDto(
            greetingName = u.name,
            targetExam = u.targetExam,
            daysToExam = u.examDate?.let { ChronoUnit.DAYS.between(LocalDate.now(IST), LocalDate.parse(it)).toInt().coerceAtLeast(0) },
            streakDays = u.streakDays,
            dailyTarget = DailyTargetDto(doneToday.coerceAtMost(10), 10),
            todayFixTopic = weak.firstOrNull()?.topic,
            weakTopics = weak,
            caCapsuleDate = today,
            highYieldCA = DemoContent.caItems.filter { it.priority != "SKIP" },
            diagnosticCompleted = u.diagnosticCompleted,
        )
    }

    // ---------------- Tests ----------------

    private fun hideAnswers(q: QuestionDto) = q.copy(correctIndex = null, explanationHinglish = null)

    override suspend fun diagnosticQuestions(): QuestionsResponse = lock.withLock {
        latency(600)
        val u = updateUser { it }
        if (u.diagnosticCompleted && !u.isPro) fail(AppError.ProRequired) // Free: 1 diagnostic
        QuestionsResponse("sess_" + UUID.randomUUID(), DemoContent.diagnosticIds.map { hideAnswers(DemoContent.byId.getValue(it)) }, 600)
    }

    override suspend fun submitDiagnostic(body: SubmitRequest): SubmitResponse = lock.withLock {
        latency(700)
        val res = grade(body, detailed = true)
        updateUser { it.copy(diagnosticCompleted = true) }
        res
    }

    override suspend fun practice(body: PracticeRequest): QuestionsResponse = lock.withLock {
        latency(600)
        val u = updateUser { it }
        if (state.practiceDate != today()) state = state.copy(practiceDate = today(), practiceServedToday = 0)
        if (!u.isPro && state.practiceServedToday >= FREE_PRACTICE_PER_DAY) fail(AppError.ProRequired)

        val count = if (u.isPro) body.count else minOf(body.count, FREE_PRACTICE_PER_DAY - state.practiceServedToday)
        val attempted = state.attempts.map { it.questionId }.toSet()
        val topics = body.topic?.let { listOf(it) } ?: weakTopics().map { it.topic }
        // Cache-first: unattempted in weak topics -> any unattempted -> recycle oldest (stands in for AI twin generation)
        val pool = DemoContent.questions
        val picked = (pool.filter { it.topic in topics && it.questionId !in attempted } +
            pool.filter { it.topic in topics } +
            pool.filter { it.questionId !in attempted } +
            pool.shuffled())
            .distinctBy { it.questionId }
            .take(count)
        state = state.copy(practiceServedToday = state.practiceServedToday + picked.size); save()
        QuestionsResponse("sess_" + UUID.randomUUID(), picked)
    }

    override suspend fun submitAttempts(body: SubmitRequest): SubmitResponse = lock.withLock {
        latency(500)
        grade(body, detailed = requireUser().isPro)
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

    /** Server-side grading: answers come from the bank, never from the client. Idempotent. */
    private fun grade(body: SubmitRequest, detailed: Boolean): SubmitResponse {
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
        if (body.clientSubmissionId !in state.submissionIds) {
            val today = today()
            state = state.copy(
                attempts = state.attempts + results.map { r ->
                    val q = DemoContent.byId.getValue(r.questionId)
                    DemoAttempt(r.questionId, q.topic, q.subject, r.isCorrect, r.errorTag, today)
                },
                submissionIds = (state.submissionIds + body.clientSubmissionId).takeLast(200),
                activeDates = (state.activeDates + today).distinct().takeLast(400),
            )
            save()
        }
        val s = Grading.summarize(results.map { it.selectedIndex to it.correctIndex })
        val tags = results.groupingBy { it.errorTag }.eachCount()
        val weak = results.filter { !it.isCorrect && it.selectedIndex != null }
            .map { DemoContent.byId.getValue(it.questionId).topic }
            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(3).map { it.key }
        return SubmitResponse(
            score = s.score, maxScore = s.maxScore, correct = s.correct, wrong = s.wrong, skipped = s.skipped,
            totalQuestions = results.size, accuracy = s.accuracy, topWeakTopics = weak,
            errorBreakdown = ErrorBreakdownDto(tags["CONCEPT_GAP"] ?: 0, tags["CALCULATION_TRAP"] ?: 0, tags["TIME_TRAP"] ?: 0, tags["SKIPPED"] ?: 0),
            results = results, detailedAnalytics = detailed,
        )
    }

    override suspend fun report(body: ReportRequest) = OkResponse(true, "Reported")

    // ---------------- Doubts ----------------

    override suspend fun doubt(body: DoubtRequest): DoubtResponse = lock.withLock {
        latency(1500)
        val u = updateUser { it }
        if (u.doubtsUsedToday >= limitFor(u)) fail(AppError.QuotaExceeded(limitFor(u)))
        val text = body.ocrText?.trim().orEmpty()
        val canned = DemoDoubts.match(text)
        if (canned == null && text.length < 8) {
            // Blurry / no text: no quota deducted (same rule as server)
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

    // ---------------- Billing (simulated) ----------------

    override suspend fun billingPrepare(key: String, body: BillingPrepareRequest) =
        BillingPrepareResponse("txn_demo_" + UUID.randomUUID().toString().take(8), "acc_demo")

    override suspend fun billingVerify(key: String, body: BillingVerifyRequest): BillingVerifyResponse = lock.withLock {
        latency(900)
        val days = if (body.productId.contains("quarterly")) 90L else 30L
        val until = LocalDate.now(IST).plusDays(days).toString() + "T23:59:59+05:30"
        val u = updateUser { it.copy(planTier = "PRO", proExpiresAt = until) }
        BillingVerifyResponse(true, "PRO", u.proExpiresAt, EntitlementsDto(PRO_DOUBTS, true))
    }
}
