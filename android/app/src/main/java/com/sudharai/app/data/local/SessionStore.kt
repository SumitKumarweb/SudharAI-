package com.sudharai.app.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.sudharai.app.data.remote.UserDto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

private val Context.dataStore by preferencesDataStore(name = "session")

/**
 * Tokens + cached user. Tokens are also kept in memory so the OkHttp interceptor
 * never blocks on disk for every request.
 */
class SessionStore(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }

    private object K {
        val access = stringPreferencesKey("access_token")
        val refresh = stringPreferencesKey("refresh_token")
        val user = stringPreferencesKey("user_json")
        val deviceId = stringPreferencesKey("device_id")
    }

    @Volatile var accessToken: String? = null; private set
    @Volatile var refreshToken: String? = null; private set
    lateinit var deviceId: String; private set

    /** Call once from Application.onCreate (small, one-time read). */
    fun warmUp() = runBlocking {
        val p = context.dataStore.data.first()
        accessToken = p[K.access]
        refreshToken = p[K.refresh]
        deviceId = p[K.deviceId] ?: ("dev_android_" + UUID.randomUUID().toString().replace("-", "").take(16)).also { id ->
            context.dataStore.edit { it[K.deviceId] = id }
        }
    }

    val userFlow: Flow<UserDto?> = context.dataStore.data.map { p ->
        p[K.user]?.let { runCatching { json.decodeFromString<UserDto>(it) }.getOrNull() }
    }

    suspend fun currentUser(): UserDto? = userFlow.first()

    fun isLoggedIn() = !refreshToken.isNullOrBlank()

    suspend fun saveTokens(access: String, refresh: String) {
        accessToken = access; refreshToken = refresh
        context.dataStore.edit { it[K.access] = access; it[K.refresh] = refresh }
    }

    /** Used by the OkHttp Authenticator thread. */
    fun saveTokensBlocking(access: String, refresh: String) = runBlocking { saveTokens(access, refresh) }

    suspend fun saveUser(user: UserDto) {
        context.dataStore.edit { it[K.user] = json.encodeToString(user) }
    }

    suspend fun clear() {
        accessToken = null; refreshToken = null
        context.dataStore.edit { it.remove(K.access); it.remove(K.refresh); it.remove(K.user) }
    }

    fun clearBlocking() = runBlocking { clear() }
}
