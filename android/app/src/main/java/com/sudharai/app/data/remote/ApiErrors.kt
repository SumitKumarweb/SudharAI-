package com.sudharai.app.data.remote

import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException

/** One error type for the whole UI layer. */
sealed class AppError(open val userMessage: String) {
    data object Offline : AppError("Internet nahi hai. Connection check karke retry karo.")
    data object Timeout : AppError("Server slow hai. Thodi der me phir try karo.")
    data class QuotaExceeded(val limit: Int) : AppError("Aaj ke $limit photo doubts khatam. Pro Pass me 30/day milte hain.")
    data object ProRequired : AppError("Ye feature Pro Pass me hai.")
    data object Blocked : AppError("Aapka account block hai. Support se contact karo.")
    data object SessionMoved : AppError("Aapne doosre phone pe login kiya hai, isliye yahan se logout ho gaye.")
    data class RateLimited(val retryAfterSec: Int?) : AppError("Bahut fast requests. ${retryAfterSec ?: 30} sec baad try karo.")
    data object Maintenance : AppError("App maintenance me hai. Thodi der me wapas aao.")
    data object UpgradeRequired : AppError("Naya version install karo.")
    data class Unreadable(override val userMessage: String) : AppError(userMessage)
    data class Server(val code: String, override val userMessage: String) : AppError(userMessage)
    data class Unknown(override val userMessage: String = "Kuch galat ho gaya. Retry karo.") : AppError(userMessage)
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
        body.message.ifBlank { "Photo clear nahi hai. Sirf ek question crop karke dobara bhejo. (Quota deduct nahi hua)" }
    )
    "AI_TIMEOUT" -> AppError.Timeout
    null -> if (http >= 500) AppError.Server("HTTP_$http", "Server error. Thodi der me try karo.") else AppError.Unknown()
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
