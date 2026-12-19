package com.rifapro.app

import android.app.Application
import com.rifapro.app.data.AppUpdater
import com.rifapro.app.data.CloudSyncClient
import com.rifapro.app.data.RaffleRepository
import com.rifapro.app.notifications.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class RifaProApp : Application() {
    lateinit var repository: RaffleRepository
        private set
    lateinit var cloudSync: CloudSyncClient
        private set
    lateinit var updater: AppUpdater
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        repository = RaffleRepository(this)
        cloudSync = CloudSyncClient()
        updater = AppUpdater(this)
        NotificationHelper.createChannels(this)
        appScope.launch {
            val settings = repository.getSettings()
            NotificationHelper.scheduleBackgroundSync(this@RifaProApp, settings.notificationsEnabled)
        }
    }
}
