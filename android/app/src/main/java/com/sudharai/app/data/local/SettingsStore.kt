package com.sudharai.app.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import com.sudharai.app.core.AppLang

private val Context.settingsStore by preferencesDataStore(name = "settings")

enum class ThemePref { SYSTEM, LIGHT, DARK }

data class AppSettings(
    val theme: ThemePref = ThemePref.SYSTEM,
    val language: AppLang = AppLang.HINGLISH,
    val languageChosen: Boolean = false,
    val studyReminder: Boolean = true,
    val reminderHour: Int = 19,
    val reminderMinute: Int = 0,
    val caAlerts: Boolean = true,
    val streakReminder: Boolean = true,
    val mockTips: Boolean = true,
    val lastStudyDate: String = "",
    val lastSeenNotifAt: String = "",
)

/** Device-local preferences: appearance and reminder switches (work offline, no server needed). */
class SettingsStore(private val context: Context) {
    private object K {
        val theme = stringPreferencesKey("theme")
        val language = stringPreferencesKey("language")
        val studyReminder = booleanPreferencesKey("study_reminder")
        val reminderHour = intPreferencesKey("reminder_hour")
        val reminderMinute = intPreferencesKey("reminder_minute")
        val caAlerts = booleanPreferencesKey("ca_alerts")
        val streakReminder = booleanPreferencesKey("streak_reminder")
        val mockTips = booleanPreferencesKey("mock_tips")
        val lastStudyDate = stringPreferencesKey("last_study_date")
        val lastSeenNotifAt = stringPreferencesKey("last_seen_notif_at")
    }

    val flow: Flow<AppSettings> = context.settingsStore.data.map { p ->
        AppSettings(
            theme = runCatching { ThemePref.valueOf(p[K.theme] ?: "SYSTEM") }.getOrDefault(ThemePref.SYSTEM),
            language = runCatching { AppLang.valueOf(p[K.language] ?: "HINGLISH") }.getOrDefault(AppLang.HINGLISH),
            languageChosen = p[K.language] != null,
            studyReminder = p[K.studyReminder] ?: true,
            reminderHour = p[K.reminderHour] ?: 19,
            reminderMinute = p[K.reminderMinute] ?: 0,
            caAlerts = p[K.caAlerts] ?: true,
            streakReminder = p[K.streakReminder] ?: true,
            mockTips = p[K.mockTips] ?: true,
            lastStudyDate = p[K.lastStudyDate] ?: "",
            lastSeenNotifAt = p[K.lastSeenNotifAt] ?: "",
        )
    }

    suspend fun current(): AppSettings = flow.first()

    suspend fun setTheme(t: ThemePref) = context.settingsStore.edit { it[K.theme] = t.name }
    suspend fun setLanguage(l: AppLang) = context.settingsStore.edit { it[K.language] = l.name }
    suspend fun setStudyReminder(on: Boolean) = context.settingsStore.edit { it[K.studyReminder] = on }
    suspend fun setReminderTime(h: Int, m: Int) = context.settingsStore.edit { it[K.reminderHour] = h; it[K.reminderMinute] = m }
    suspend fun setCaAlerts(on: Boolean) = context.settingsStore.edit { it[K.caAlerts] = on }
    suspend fun setStreakReminder(on: Boolean) = context.settingsStore.edit { it[K.streakReminder] = on }
    suspend fun setMockTips(on: Boolean) = context.settingsStore.edit { it[K.mockTips] = on }
    suspend fun markStudied(dateKey: String) = context.settingsStore.edit { it[K.lastStudyDate] = dateKey }
    suspend fun setLastSeenNotif(iso: String) = context.settingsStore.edit { it[K.lastSeenNotifAt] = iso }
}
