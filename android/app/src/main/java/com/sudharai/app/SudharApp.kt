package com.sudharai.app

import android.app.Application
import android.content.Context
import com.sudharai.app.billing.BillingManager
import com.sudharai.app.core.ConnectivityObserver
import com.sudharai.app.data.demo.FakeApiService
import com.sudharai.app.data.local.AppDatabase
import com.sudharai.app.data.local.SessionStore
import com.sudharai.app.data.local.SettingsStore
import com.sudharai.app.sync.Reminders
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import com.sudharai.app.core.Lang
import com.sudharai.app.data.remote.ApiService
import com.sudharai.app.data.remote.NetworkFactory
import com.sudharai.app.data.repo.AuthRepository
import com.sudharai.app.data.repo.DoubtRepository
import com.sudharai.app.data.repo.StudyRepository

/** Manual DI: one place that builds and owns the app's singletons. */
class AppContainer(context: Context) {
    val session = SessionStore(context).also { it.warmUp() }
    val db = AppDatabase.build(context)
    val demoApi: FakeApiService? = if (BuildConfig.DEMO_MODE) FakeApiService(context) else null
    val api: ApiService = demoApi ?: NetworkFactory.create(session)
    val connectivity = ConnectivityObserver(context)
    val auth = AuthRepository(api, session, db.studyDao())
    val study = StudyRepository(api, db.studyDao(), context)
    val doubts = DoubtRepository(api)
    val settings = SettingsStore(context)
    val billing by lazy { BillingManager(context, api, session) }
}

class SudharApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        Reminders.createChannels(this)
        // Language must be known before the first frame (one tiny DataStore read).
        Lang.current = runBlocking { container.settings.current().language }
        // Keep reminder schedules in sync with the user's switches and chosen time.
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            container.settings.flow
                .map { Triple(it.studyReminder, it.reminderHour * 60 + it.reminderMinute, it.streakReminder to it.caAlerts) }
                .distinctUntilChanged()
                .collect { Reminders.schedule(this@SudharApp, container.settings.current()) }
        }
        CoroutineScope(SupervisorJob() + Dispatchers.Main).launch {
            container.settings.flow.map { it.language }.distinctUntilChanged().collect { Lang.current = it }
        }
    }
}
