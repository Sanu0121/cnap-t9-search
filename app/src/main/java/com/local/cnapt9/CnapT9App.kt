package com.local.cnapt9

import android.app.Application
import com.local.cnapt9.data.CallLogRepository
import com.local.cnapt9.data.db.AppDatabase
import com.local.cnapt9.data.prefs.PreferencesManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class AppContainer(application: Application) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val preferences = PreferencesManager(application)
    val database = AppDatabase.getInstance(application)
    val repository = CallLogRepository(
        context = application,
        dao = database.callerDao(),
        prefs = preferences
    )
}

class CnapT9App : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
