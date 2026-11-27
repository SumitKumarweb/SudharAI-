package com.sudharai.app.data.remote

import com.sudharai.app.core.tr
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException

/** One error type for the whole UI layer. */
sealed class AppError(open val userMessage: String) {
    data object Offline : AppError(tr("Internet nahi hai. Connection check karke retry karo.", "No internet. Check your connection and retry."))
    data object Timeout : AppError(tr("Server slow hai. Thodi der me phir try karo.", "The server is slow. Please try again in a bit."))
    data class QuotaExceeded(val limit: Int) : AppError(tr("Aaj ke $limit photo doubts khatam. Pro Pass me 30/day milte hain.", "Today's $limit photo doubts are used up. Pro Pass gives 30/day."))
    data object ProRequired : AppError(tr("Ye feature Pro Pass me hai.", "This feature is in Pro Pass."))
    data object Blocked : AppError(tr("Aapka account block hai. Support se contact karo.", "Your account is blocked. Please contact support."))
    data object SessionMoved : AppError(tr("Aapne doosre phone pe login kiya hai, isliye yahan se logout ho gaye.", "You logged in on another phone, so you were logged out here."))
    data class RateLimited(val retryAfterSec: Int?) : AppError(tr("Bahut fast requests. ${retryAfterSec ?: 30} sec baad try karo.", "Too many requests. Try again in ${retryAfterSec ?: 30} sec."))
    data object Maintenance : AppError(tr("App maintenance me hai. Thodi der me wapas aao.", "The app is under maintenance. Please come back in a while."))
    data object UpgradeRequired : AppError(tr("Naya version install karo.", "Please install the new version."))
    data class Unreadable(override val userMessage: String) : AppError(userMessage)
    data class Server(val code: String, override val userMessage: String) : AppError(userMessage)
    data class Unknown(override val userMessage: String = tr("Kuch galat ho gaya. Retry karo.", "Something went wrong. Please retry.")) : AppError(userMessage)
}

class AppException(val error: AppError) : Exception(error.userMessage)

private val errJson = Json { ignoreUnknownKeys = true }

fun Throwable.toAppError(): AppError = when (this) {
    is AppException -> error
    is SocketTimeoutException -> AppError.Timeout
    is IOException -> AppError.Offline
    is HttpException -> {
        val body = runCatching {
            response()?.errorBody()?.string()?.let { errJson.decodeFromString<ApiErrorBody>(it).error }
        }.getOrNull()
        mapServerError(code(), body)
    }
    else -> AppError.Unknown()
}

fun mapServerError(http: Int, body: ApiErrorDetail?): AppError = when (body?.code) {
    "ACCOUNT_BLOCKED" -> AppError.Blocked
    "SESSION_MOVED_TO_ANOTHER_DEVICE" -> AppError.SessionMoved
    "QUOTA_EXCEEDED" -> AppError.QuotaExceeded(body.message.filter { it.isDigit() }.toIntOrNull() ?: 3)
    "PRO_REQUIRED" -> AppError.ProRequired
    "RATE_LIMITED" -> AppError.RateLimited(body.retryAfterSec)
    "MAINTENANCE" -> AppError.Maintenance
    "UPGRADE_REQUIRED" -> AppError.UpgradeRequired
    "IMAGE_UNREADABLE" -> AppError.Unreadable(
        body.message.ifBlank { tr("Photo clear nahi hai. Sirf ek question crop karke dobara bhejo. (Quota deduct nahi hua)", "The photo isn't clear. Crop just one question and send again. (Quota not used)") }
    )
    "AI_TIMEOUT" -> AppError.Timeout
    null -> if (http >= 500) AppError.Server("HTTP_$http", tr("Server error. Thodi der me try karo.", "Server error. Please try again in a bit.")) else AppError.Unknown()
    else -> AppError.Server(body.code, body.message.ifBlank { "Request fail hui (${body.code})." })
}

/** Run an API call and convert any failure into AppError. */
suspend fun <T> apiCall(block: suspend () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: Throwable) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        Result.failure(AppException(e.toAppError()))
    }

val Throwable.appError: AppError get() = toAppError()
