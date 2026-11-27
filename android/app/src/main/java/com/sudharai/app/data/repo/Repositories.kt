package com.sudharai.app.data.repo

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.sudharai.app.BuildConfig
import com.sudharai.app.core.DeviceInfo
import com.sudharai.app.core.Grading
import com.sudharai.app.data.local.CachedQuestionEntity
import com.sudharai.app.data.local.PendingSubmissionEntity
import com.sudharai.app.data.local.SessionStore
import com.sudharai.app.data.local.StudyDao
import com.sudharai.app.data.local.TestProgressEntity
import com.sudharai.app.data.remote.*
import com.sudharai.app.sync.SyncWorker
import kotlinx.serialization.encodeToString
import java.util.UUID

class AuthRepository(
    private val api: ApiService,
    private val session: SessionStore,
    private val dao: StudyDao,
) {
    /** Google sign-in via Credential Manager (needs an Activity context for the bottom sheet). */
    suspend fun signInWithGoogle(activityContext: Context): Result<UserDto> {
        if (BuildConfig.DEMO_MODE) return completeSignIn("demo_id_token")
        if (BuildConfig.GOOGLE_WEB_CLIENT_ID.isBlank()) {
            return Result.failure(AppException(AppError.Unknown("GOOGLE_WEB_CLIENT_ID local.properties me set nahi hai.")))
        }
        val idToken = try {
            val option = GetGoogleIdOption.Builder()
                .setServerClientId(BuildConfig.GOOGLE_WEB_CLIENT_ID)
                .setFilterByAuthorizedAccounts(false)
                .setAutoSelectEnabled(true)
                .build()
            val req = GetCredentialRequest.Builder().addCredentialOption(option).build()
            val cred = CredentialManager.create(activityContext).getCredential(activityContext, req).credential
            if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                GoogleIdTokenCredential.createFrom(cred.data).idToken
            } else return Result.failure(AppException(AppError.Unknown("Google account read nahi hua.")))
        } catch (e: GetCredentialCancellationException) {
            return Result.failure(AppException(AppError.Unknown("Sign-in cancel hua.")))
        } catch (e: NoCredentialException) {
            return Result.failure(AppException(AppError.Unknown("Phone pe koi Google account nahi mila.")))
        } catch (e: Exception) {
            return Result.failure(AppException(AppError.Unknown("Google sign-in fail: ${e.message}")))
        }

        return completeSignIn(idToken)
    }

    private suspend fun completeSignIn(idToken: String): Result<UserDto> {
        return apiCall {
            val res = api.signIn(GoogleAuthRequest(idToken, session.deviceId, DeviceInfo.name))
            session.saveTokens(res.accessToken, res.refreshToken)
            session.saveUser(res.user)
            res.user
        }
    }

    suspend fun refreshMe(): Result<UserDto> = apiCall { api.me().user.also { session.saveUser(it) } }

    suspend fun onboard(req: OnboardRequest): Result<UserDto> =
        apiCall { api.onboard(req).user.also { session.saveUser(it) } }

    suspend fun notifyMe(exam: String) = apiCall { api.notifyMe(InterestRequest(exam)) }

    suspend fun logout() {
        runCatching { api.logout() }
        wipeLocal()
    }

    suspend fun deleteAccount(): Result<Unit> = apiCall { api.deleteAccount() }.map { wipeLocal() }

    suspend fun wipeLocal() {
        session.clear()
        dao.clearCache()
        dao.clearAllProgress()
    }
}

enum class TestKind { DIAGNOSTIC, DAILY_FIX, WEAK_DRILL, CHALLENGE, MOCK }

class StudyRepository(
    private val api: ApiService,
    private val dao: StudyDao,
    private val appContext: Context,
) {
    suspend fun dashboard() = apiCall { api.dashboard() }
    suspend fun mocks() = apiCall { api.mocks() }
    suspend fun profileStats() = apiCall { api.profileStats() }
    suspend fun currentAffairs(date: String? = null) = apiCall { api.currentAffairs(date) }
    suspend fun reportCa(dateKey: String, itemId: String, mcqId: String?, reason: String, comment: String?) =
        apiCall { api.reportCa(CaReportRequest(dateKey, itemId, mcqId, reason, comment)) }
    suspend fun notifications() = apiCall { api.notifications() }
    suspend fun markRead(ids: List<String>, all: Boolean = false) = apiCall { api.markNotificationsRead(MarkReadRequest(ids, all)) }

    /** Loads questions; practice falls back to offline cache when the network fails. */
    suspend fun load(kind: TestKind, topic: String?, mockId: String?): Result<QuestionsResponse> {
        val remote = apiCall {
            when (kind) {
                TestKind.DIAGNOSTIC -> api.diagnosticQuestions()
                TestKind.MOCK -> api.startMock(MockStartRequest(mockId ?: error("mockId missing")))
                TestKind.DAILY_FIX, TestKind.WEAK_DRILL ->
                    api.practice(PracticeRequest(kind.name, topic, 10))
                TestKind.CHALLENGE -> api.practice(PracticeRequest("CHALLENGE", topic, 5))
            }
        }
        remote.onSuccess { res ->
            if (kind == TestKind.DAILY_FIX || kind == TestKind.WEAK_DRILL) {
                val now = System.currentTimeMillis()
                dao.cacheQuestions(res.questions.filter { it.correctIndex != null }.map {
                    CachedQuestionEntity(it.questionId, it.topic, ApiJson.encodeToString(it), now)
                })
                dao.pruneOlderThan(now - 14L * 24 * 3600 * 1000)
            }
            return remote
        }
        val err = remote.exceptionOrNull()?.appError
        if ((kind == TestKind.DAILY_FIX || kind == TestKind.WEAK_DRILL) &&
            (err is AppError.Offline || err is AppError.Timeout)
        ) {
            val cached = dao.unattempted(topic, 10).ifEmpty { dao.unattempted(null, 10) }
            if (cached.isNotEmpty()) {
                return Result.success(QuestionsResponse(
                    sessionId = "offline_" + UUID.randomUUID(),
                    questions = cached.map { ApiJson.decodeFromString<QuestionDto>(it.json) },
                ))
            }
        }
        return remote
    }

    /**
     * Submits answers. If offline and the questions carry answers (practice), grades locally,
     * queues the submission for background sync, and returns the local result.
     */
    suspend fun submit(kind: TestKind, req: SubmitRequest, questions: List<QuestionDto>): Result<Pair<SubmitResponse, Boolean>> {
        val remote = apiCall {
            if (kind == TestKind.DIAGNOSTIC) api.submitDiagnostic(req) else api.submitAttempts(req)
        }
        remote.onSuccess {
            dao.markAttempted(req.responses.map { r -> r.questionId })
            return Result.success(it to false)
        }
        val err = remote.exceptionOrNull()?.appError
        val canGradeLocally = questions.all { it.correctIndex != null }
        if ((err is AppError.Offline || err is AppError.Timeout) && canGradeLocally) {
            dao.addPending(PendingSubmissionEntity(req.clientSubmissionId, ApiJson.encodeToString(req), System.currentTimeMillis()))
            dao.markAttempted(req.responses.map { it.questionId })
            enqueueSync()
            return Result.success(gradeLocally(req, questions) to true)
        }
        return Result.failure(remote.exceptionOrNull()!!)
    }

    private fun gradeLocally(req: SubmitRequest, questions: List<QuestionDto>): SubmitResponse {
        val byId = questions.associateBy { it.questionId }
        val results = req.responses.mapNotNull { a ->
            val q = byId[a.questionId] ?: return@mapNotNull null
            val correct = q.correctIndex ?: return@mapNotNull null
            QuestionResultDto(
                questionId = q.questionId, correctIndex = correct, selectedIndex = a.selectedIndex,
                isCorrect = a.selectedIndex == correct,
                errorTag = Grading.errorTag(a.selectedIndex, correct, a.timeTakenSec, q.targetTimeSec),
                timeTakenSec = a.timeTakenSec, targetTimeSec = q.targetTimeSec,
                explanationHinglish = q.explanationHinglish,
            )
        }
        val s = Grading.summarize(results.map { it.selectedIndex to it.correctIndex })
        val tags = results.groupingBy { it.errorTag }.eachCount()
        val weak = results.filter { !it.isCorrect }.mapNotNull { byId[it.questionId]?.topic }
            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(3).map { it.key }
        return SubmitResponse(
            score = s.score, maxScore = s.maxScore, correct = s.correct, wrong = s.wrong, skipped = s.skipped,
            totalQuestions = results.size, accuracy = s.accuracy, topWeakTopics = weak,
            errorBreakdown = ErrorBreakdownDto(
                tags["CONCEPT_GAP"] ?: 0, tags["CALCULATION_TRAP"] ?: 0, tags["TIME_TRAP"] ?: 0, tags["SKIPPED"] ?: 0,
            ),
            results = results,
        )
    }

    fun enqueueSync() {
        val req = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(appContext).enqueueUniqueWork("sync_attempts", ExistingWorkPolicy.KEEP, req)
    }

    suspend fun report(questionId: String, reason: String, comment: String?) =
        apiCall { api.report(ReportRequest(questionId, reason, comment)) }

    // ---- mid-test auto-save ----
    suspend fun saveProgress(key: String, json: String) =
        dao.saveProgress(TestProgressEntity(key, json, System.currentTimeMillis()))
    suspend fun loadProgress(key: String) = dao.progress(key)
    suspend fun clearProgress(key: String) = dao.clearProgress(key)
}

class DoubtRepository(private val api: ApiService) {
    suspend fun chat(message: String?, history: List<ChatTurnDto>, imageDataUrl: String? = null, ocrText: String? = null, subject: String? = null) =
        apiCall { api.doubtChat(ChatRequest(message, history.takeLast(6), imageDataUrl, ocrText, subject)) }

    suspend fun solve(imageDataUrl: String, ocrText: String?, subject: String) =
        apiCall { api.doubt(DoubtRequest(imageDataUrl, ocrText, subject)) }

    suspend fun explainEasier(doubtId: String, step: Int) =
        apiCall { api.explainEasier(ExplainEasierRequest(doubtId, step)) }
}
