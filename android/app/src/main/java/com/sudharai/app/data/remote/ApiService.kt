package com.sudharai.app.data.remote

import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST

interface ApiService {
    @GET("api/health")
    suspend fun health(): HealthDto

    @GET("api/app/config")
    suspend fun config(): AppConfigDto

    @POST("api/app/auth")
    suspend fun signIn(@Body body: GoogleAuthRequest): AuthResponse

    @POST("api/app/onboard")
    suspend fun onboard(@Body body: OnboardRequest): UserEnvelope

    @POST("api/app/interest")
    suspend fun notifyMe(@Body body: InterestRequest): OkResponse

    @GET("api/app/me")
    suspend fun me(): UserEnvelope

    @GET("api/app/dashboard")
    suspend fun dashboard(): DashboardDto

    @GET("api/app/diagnostic")
    suspend fun diagnosticQuestions(): QuestionsResponse

    @POST("api/app/diagnostic")
    suspend fun submitDiagnostic(@Body body: SubmitRequest): SubmitResponse

    @POST("api/app/practice")
    suspend fun practice(@Body body: PracticeRequest): QuestionsResponse

    @POST("api/app/attempts")
    suspend fun submitAttempts(@Body body: SubmitRequest): SubmitResponse

    @GET("api/app/mock-lab")
    suspend fun mocks(): MockListResponse

    @POST("api/app/mock-lab")
    suspend fun startMock(@Body body: MockStartRequest): QuestionsResponse

    @POST("api/app/doubts")
    suspend fun doubt(@Body body: DoubtRequest): DoubtResponse

    @POST("api/app/doubts/explain-easier")
    suspend fun explainEasier(@Body body: ExplainEasierRequest): ExplainEasierResponse

    @GET("api/app/notifications")
    suspend fun notifications(): NotificationsResponse

    @POST("api/app/notifications/read")
    suspend fun markNotificationsRead(@Body body: MarkReadRequest): NotificationsResponse

    @GET("api/app/profile/stats")
    suspend fun profileStats(): ProfileStatsDto

    @POST("api/app/doubts/chat")
    suspend fun doubtChat(@Body body: ChatRequest): ChatResponse

    @GET("api/app/ca")
    suspend fun currentAffairs(@retrofit2.http.Query("date") date: String? = null): CaDayDto

    @POST("api/app/ca/report")
    suspend fun reportCa(@Body body: CaReportRequest): OkResponse

    @POST("api/app/questions/report")
    suspend fun report(@Body body: ReportRequest): OkResponse

    @POST("api/app/billing/prepare")
    suspend fun billingPrepare(
        @Header("Idempotency-Key") key: String,
        @Body body: BillingPrepareRequest,
    ): BillingPrepareResponse

    @POST("api/app/billing/verify")
    suspend fun billingVerify(
        @Header("Idempotency-Key") key: String,
        @Body body: BillingVerifyRequest,
    ): BillingVerifyResponse

    @POST("api/app/logout")
    suspend fun logout(): OkResponse

    @DELETE("api/app/account")
    suspend fun deleteAccount(): OkResponse
}

/** Separate tiny interface used by the token Authenticator (no auth interceptor on it). */
interface AuthRefreshService {
    @POST("api/app/auth/refresh")
    fun refresh(@Body body: RefreshRequest): retrofit2.Call<AuthResponse>
}
