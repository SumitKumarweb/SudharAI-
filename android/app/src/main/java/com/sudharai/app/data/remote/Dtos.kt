package com.sudharai.app.data.remote

import kotlinx.serialization.Serializable

/*
 * API contract v2 (matches docs/PRD-v2.md). The signed-in user always comes from the
 * Bearer token on the server, so no request body carries a userId.
 */

// ---------- Config / health ----------
@Serializable
data class HealthDto(val status: String, val timestamp: String? = null, val version: String? = null)

@Serializable
data class ExamOptionDto(val code: String, val name: String, val active: Boolean)

@Serializable
data class AppConfigDto(
    val maintenanceMode: Boolean = false,
    val maintenanceMessage: String? = null,
    val estimatedEta: String? = null,
    val minSupportedVersionCode: Int = 0,
    val latestVersionCode: Int = 0,
    val updateUrl: String? = null,
    val forceUpdateTitle: String? = null,
    val forceUpdateBody: String? = null,
    val exams: List<ExamOptionDto> = emptyList(),
)

// ---------- Auth ----------
@Serializable
data class GoogleAuthRequest(
    val idToken: String,
    val deviceId: String,
    val deviceName: String,
    val fcmToken: String? = null,
)

@Serializable
data class RefreshRequest(val refreshToken: String, val deviceId: String)

@Serializable
data class AuthResponse(
    val accessToken: String,
    val refreshToken: String,
    val expiresIn: Long,
    val user: UserDto,
)

@Serializable
data class UserDto(
    val userId: String,
    val name: String,
    val email: String,
    val targetExam: String? = null,
    val examDate: String? = null,
    val dailyStudyHours: Int? = null,
    val onboarded: Boolean = false,
    val planTier: String = "FREE",
    val proExpiresAt: String? = null,
    val dailyDoubtLimit: Int = 3,
    val doubtsUsedToday: Int = 0,
    val diagnosticCompleted: Boolean = false,
    val streakDays: Int = 0,
    val overallAccuracy: Double? = null,
    val xp: Int = 0,
    val level: Int = 1,
) {
    val isPro: Boolean get() = planTier == "PRO"
}

@Serializable
data class OnboardRequest(
    val targetExam: String,
    val examDate: String,
    val dailyStudyHours: Int,
    val interestedExams: List<String> = emptyList(),
)

@Serializable
data class UserEnvelope(val user: UserDto)

@Serializable
data class InterestRequest(val exam: String)

// ---------- Questions & tests ----------
@Serializable
data class QuestionDto(
    val questionId: String,
    val subject: String,
    val topic: String,
    val questionText: String,
    val options: List<String>,
    val targetTimeSec: Int,
    val difficulty: String? = null,
    // Present for practice (enables offline grading); withheld for diagnostic & mocks until submit.
    val correctIndex: Int? = null,
    val explanationHinglish: String? = null,
    val explanationEnglish: String? = null,
)

@Serializable
data class QuestionsResponse(
    val sessionId: String,
    val questions: List<QuestionDto>,
    val durationSec: Int? = null,
)

@Serializable
data class AnswerDto(
    val questionId: String,
    val selectedIndex: Int?,
    val timeTakenSec: Int,
)

@Serializable
data class SubmitRequest(
    val sessionId: String,
    val sessionType: String, // DIAGNOSTIC | DAILY_FIX | WEAK_DRILL | CHALLENGE | MOCK
    val clientSubmissionId: String, // idempotency for offline re-sync
    val responses: List<AnswerDto>,
)

@Serializable
data class ErrorBreakdownDto(
    val conceptGap: Int = 0,
    val calculationTrap: Int = 0,
    val timeTrap: Int = 0,
    val skipped: Int = 0,
)

@Serializable
data class QuestionResultDto(
    val questionId: String,
    val correctIndex: Int,
    val selectedIndex: Int? = null,
    val isCorrect: Boolean,
    val errorTag: String,
    val timeTakenSec: Int,
    val targetTimeSec: Int,
    val explanationHinglish: String? = null,
    val explanationEnglish: String? = null,
)

@Serializable
data class SubmitResponse(
    val score: Double,      // SSC marking: +2 correct, −0.5 wrong
    val maxScore: Double,
    val correct: Int,
    val wrong: Int,
    val skipped: Int,
    val totalQuestions: Int,
    val accuracy: Double,   // correct / attempted × 100
    val topWeakTopics: List<String> = emptyList(),
    val errorBreakdown: ErrorBreakdownDto = ErrorBreakdownDto(),
    val results: List<QuestionResultDto> = emptyList(),
    val detailedAnalytics: Boolean = true, // false for FREE (basic score only)
    val xpEarned: Int = 0,
    val totalTimeSec: Int = 0,
    val challengeCompleted: Boolean = false,
)

@Serializable
data class PracticeRequest(
    val mode: String, // DAILY_FIX | WEAK_DRILL | CHALLENGE
    val topic: String? = null,
    val count: Int = 10,
)

@Serializable
data class MockInfoDto(
    val mockId: String,
    val title: String,
    val questionCount: Int,
    val durationMin: Int,
    val locked: Boolean,
    val attempted: Boolean = false,
)

@Serializable
data class MockListResponse(val mocks: List<MockInfoDto>)

@Serializable
data class MockStartRequest(val mockId: String)

@Serializable
data class ReportRequest(val questionId: String, val reason: String, val comment: String? = null)

@Serializable
data class OkResponse(val success: Boolean = true, val message: String? = null)

// ---------- Dashboard ----------
@Serializable
data class WeakTopicDto(
    val subject: String? = null,
    val topic: String,
    val errorRate: Double,
    val primaryErrorTag: String? = null,
)

@Serializable
data class CaMcqDto(
    val id: String,
    val questionText: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String = "",
)

@Serializable
data class CaItemDto(
    val id: String,
    val priority: String,
    val headlineHinglish: String,
    val headline: String? = null,
    val summary: String? = null,
    val category: String = "OTHER",
    val staticGkNotes: List<String> = emptyList(),
    val sourceUrl: String? = null,
    val sourceName: String? = null,
    val mcqs: List<CaMcqDto> = emptyList(),
) {
    val title: String get() = headline?.takeIf { it.isNotBlank() } ?: headlineHinglish
}

@Serializable
data class CaDayDto(
    val dateKey: String? = null,
    val publishedAt: String? = null,
    val items: List<CaItemDto> = emptyList(),
    val dates: List<String> = emptyList(),
    val sources: List<String> = emptyList(),
)

@Serializable
data class CaReportRequest(val dateKey: String, val itemId: String, val mcqId: String? = null, val reason: String, val comment: String? = null)

@Serializable
data class DailyTargetDto(val completed: Int, val total: Int)

@Serializable
data class MistakeShareDto(val conceptGap: Int = 0, val calculationTrap: Int = 0, val timeTrap: Int = 0) {
    val total: Int get() = conceptGap + calculationTrap + timeTrap
}

@Serializable
data class ChallengeDto(
    val topic: String,
    val title: String,
    val subtitle: String,
    val questionCount: Int = 5,
    val timeLimitSec: Int = 180,
    val rewardXp: Int = 50,
    val done: Boolean = false,
)

@Serializable
data class LevelDto(val level: Int = 1, val xp: Int = 0, val levelStartXp: Int = 0, val nextLevelXp: Int = 100) {
    val progress: Float get() = if (nextLevelXp <= levelStartXp) 1f else ((xp - levelStartXp).toFloat() / (nextLevelXp - levelStartXp)).coerceIn(0f, 1f)
}

@Serializable
data class DashboardDto(
    val greetingName: String,
    val targetExam: String? = null,
    val daysToExam: Int? = null,
    val streakDays: Int = 0,
    val bestStreak: Int = 0,
    val weekActive: List<Boolean> = emptyList(), // last 7 IST days, oldest first
    val dailyTarget: DailyTargetDto = DailyTargetDto(0, 10),
    val todayFixTopic: String? = null,
    val weakTopics: List<WeakTopicDto> = emptyList(),
    val caCapsuleDate: String? = null,
    val highYieldCA: List<CaItemDto> = emptyList(),
    val diagnosticCompleted: Boolean = false,
    val level: LevelDto = LevelDto(),
    val studySecToday: Int = 0,
    val studyTargetSec: Int = 4 * 3600,
    val weekStudySec: Int = 0,
    val accuracy: Double? = null,
    val solved: Int = 0,
    val mistakeShare: MistakeShareDto = MistakeShareDto(),
    val challenge: ChallengeDto? = null,
    val unreadNotifications: Int = 0,
    val doubtsLeft: Int = 0,
)

// ---------- Notifications ----------
@Serializable
data class NotificationDto(
    val id: String,
    val type: String, // CA | STREAK | RESULT | EXAM | REPORT | PRO | SYSTEM
    val title: String,
    val body: String,
    val createdAt: String,
    val read: Boolean = false,
)

@Serializable
data class NotificationsResponse(val items: List<NotificationDto>, val unread: Int)

@Serializable
data class MarkReadRequest(val ids: List<String> = emptyList(), val all: Boolean = false)

// ---------- Profile stats ----------
@Serializable
data class DayStudyDto(val label: String, val seconds: Int)

@Serializable
data class SubjectAccuracyDto(val subject: String, val accuracy: Double, val attempted: Int = 0)

@Serializable
data class BadgeDto(val id: String, val label: String, val icon: String, val unlocked: Boolean)

@Serializable
data class ProfileStatsDto(
    val level: LevelDto = LevelDto(),
    val accuracy: Double? = null,
    val solved: Int = 0,
    val totalStudySec: Int = 0,
    val bestStreak: Int = 0,
    val weekStudy: List<DayStudyDto> = emptyList(),
    val subjectAccuracy: List<SubjectAccuracyDto> = emptyList(),
    val badges: List<BadgeDto> = emptyList(),
)

// ---------- Doubt chat ----------
@Serializable
data class ChatTurnDto(val role: String, val text: String) // role: user | ai

@Serializable
data class ChatRequest(
    val message: String? = null,
    val history: List<ChatTurnDto> = emptyList(), // last few turns only, server caps it again
    val imageBase64: String? = null,
    val ocrText: String? = null,
    val subject: String? = null,
)

@Serializable
data class ChatReplyDto(val text: String, val steps: List<String> = emptyList())

@Serializable
data class ChatResponse(val reply: ChatReplyDto, val quota: QuotaDto, val xpAwarded: Int = 0)

// ---------- Doubts ----------
@Serializable
data class DoubtRequest(
    val imageBase64: String,
    val ocrText: String? = null, // on-device ML Kit text; lets the server hit the cache before any AI call
    val subject: String,
)

@Serializable
data class QuotaDto(val used: Int, val limit: Int)

@Serializable
data class DoubtResponse(
    val doubtId: String,
    val extractedText: String,
    val steps: List<String>,
    val shortTrick: String? = null,
    val cacheHit: Boolean = false,
    val quota: QuotaDto,
)

@Serializable
data class ExplainEasierRequest(val doubtId: String, val stepNumber: Int)

@Serializable
data class ExplainEasierResponse(val doubtId: String, val stepNumber: Int, val simplifiedExplanation: String)

// ---------- Billing ----------
@Serializable
data class BillingPrepareRequest(val productId: String)

@Serializable
data class BillingPrepareResponse(val transactionId: String, val obfuscatedAccountId: String)

@Serializable
data class BillingVerifyRequest(val transactionId: String, val productId: String, val purchaseToken: String)

@Serializable
data class EntitlementsDto(val dailyDoubtLimit: Int, val unlimitedMocks: Boolean)

@Serializable
data class BillingVerifyResponse(
    val success: Boolean,
    val planTier: String,
    val proExpiresAt: String? = null,
    val entitlements: EntitlementsDto,
)

// ---------- Errors ----------
@Serializable
data class ApiErrorBody(val error: ApiErrorDetail)

@Serializable
data class ApiErrorDetail(val code: String, val message: String = "", val retryAfterSec: Int? = null)
