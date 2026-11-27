package com.sudharai.app.data.remote

import com.sudharai.app.BuildConfig
import com.sudharai.app.core.SessionEvents
import com.sudharai.app.data.local.SessionStore
import kotlinx.serialization.json.Json
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

val ApiJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
}

/** Adds Bearer token + device headers to every app request. */
class AuthHeaderInterceptor(private val session: SessionStore) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val b = chain.request().newBuilder()
            .header("x-device-id", session.deviceId)
            .header("x-app-version", BuildConfig.VERSION_CODE.toString())
            .header("x-app-lang", com.sudharai.app.core.Lang.current.header)
        session.accessToken?.let { b.header("Authorization", "Bearer $it") }
        val res = chain.proceed(b.build())
        // Account-level problems end the session immediately, app-wide.
        if (res.code == 403 || res.code == 409) {
            val code = res.peekBody(2048).string().let { body ->
                runCatching { ApiJson.decodeFromString<ApiErrorBody>(body).error.code }.getOrNull()
            }
            when (code) {
                "ACCOUNT_BLOCKED" -> SessionEvents.emit(SessionEvents.Event.Blocked)
                "SESSION_MOVED_TO_ANOTHER_DEVICE" -> SessionEvents.emit(SessionEvents.Event.SessionMoved)
            }
        }
        return res
    }
}

/**
 * On 401 TOKEN_EXPIRED, refresh once (synchronously, serialized) and retry.
 * If refresh fails the user is logged out.
 */
class TokenAuthenticator(
    private val session: SessionStore,
    private val refreshApi: AuthRefreshService,
) : Authenticator {
    private val lock = Any()

    override fun authenticate(route: Route?, response: Response): Request? {
        if (response.request.header("x-retried") != null) return null
        val code = runCatching {
            ApiJson.decodeFromString<ApiErrorBody>(response.peekBody(2048).string()).error.code
        }.getOrNull()
        if (code != "TOKEN_EXPIRED") return null

        synchronized(lock) {
            val sentToken = response.request.header("Authorization")?.removePrefix("Bearer ")
            // Another thread may already have refreshed.
            if (session.accessToken != null && session.accessToken != sentToken) {
                return response.request.newBuilder()
                    .header("Authorization", "Bearer ${session.accessToken}")
                    .header("x-retried", "1").build()
            }
            val refresh = session.refreshToken ?: return null
            val res = runCatching { refreshApi.refresh(RefreshRequest(refresh, session.deviceId)).execute() }.getOrNull()
            val body = res?.body()
            if (res == null || !res.isSuccessful || body == null) {
                if (res != null && res.code() in 400..499) {
                    session.clearBlocking()
                    SessionEvents.emit(SessionEvents.Event.LoggedOut)
                }
                return null
            }
            session.saveTokensBlocking(body.accessToken, body.refreshToken)
            return response.request.newBuilder()
                .header("Authorization", "Bearer ${body.accessToken}")
                .header("x-retried", "1").build()
        }
    }
}

object NetworkFactory {
    fun create(session: SessionStore): ApiService {
        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC else HttpLoggingInterceptor.Level.NONE
        }
        val converter = ApiJson.asConverterFactory("application/json".toMediaType())

        val bare = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                chain.proceed(chain.request().newBuilder().header("x-device-id", session.deviceId).build())
            }
            .build()
        val refreshApi = Retrofit.Builder().baseUrl(BuildConfig.BASE_URL).client(bare)
            .addConverterFactory(converter).build().create(AuthRefreshService::class.java)

        val client = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)  // Render cold start can be slow to accept
            .readTimeout(20, TimeUnit.SECONDS)     // AI calls time out server-side at 15s
            .writeTimeout(20, TimeUnit.SECONDS)
            .addInterceptor(AuthHeaderInterceptor(session))
            .authenticator(TokenAuthenticator(session, refreshApi))
            .addInterceptor(logging)
            .build()

        return Retrofit.Builder()
            .baseUrl(BuildConfig.BASE_URL)
            .client(client)
            .addConverterFactory(converter)
            .build()
            .create(ApiService::class.java)
    }
}
