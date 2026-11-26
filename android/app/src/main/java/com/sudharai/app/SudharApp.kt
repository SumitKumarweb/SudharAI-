package com.sudharai.app

import android.app.Application
import android.content.Context
import com.sudharai.app.billing.BillingManager
import com.sudharai.app.core.ConnectivityObserver
import com.sudharai.app.data.demo.FakeApiService
import com.sudharai.app.data.local.AppDatabase
import com.sudharai.app.data.local.SessionStore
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
    val billing by lazy { BillingManager(context, api, session) }
}

class SudharApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
