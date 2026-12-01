package com.example

import android.app.Application
import com.example.data.ReelGuardDatabase
import com.example.data.ReelGuardRepository
import com.example.data.SettingsRepository
import com.example.service.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ReelGuardApp : Application() {

    lateinit var database: ReelGuardDatabase
        private set

    lateinit var settingsRepository: SettingsRepository
        private set

    lateinit var repository: ReelGuardRepository
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        database = ReelGuardDatabase.getInstance(this)
        settingsRepository = SettingsRepository(this)
        repository = ReelGuardRepository(this, database, settingsRepository)
        NotificationHelper.ensureChannels(this)
        appScope.launch {
            repository.ensureInitialized()
        }
    }
}
