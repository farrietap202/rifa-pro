package com.rifapro.app.notifications

import android.app.job.JobParameters
import android.app.job.JobService
import com.rifapro.app.RifaProApp
import com.rifapro.app.data.RequestStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class RequestSyncJobService : JobService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartJob(params: JobParameters?): Boolean {
        val app = application as? RifaProApp ?: return false
        serviceScope.launch {
            try {
                val settings = app.repository.getSettings()
                if (!settings.notificationsEnabled) {
                    jobFinished(params, false)
                    return@launch
                }
                val db = app.repository.getCurrentDatabase()
                val synced = db.raffles.filter { it.cloudSynced && !it.archived }
                val newSeen = db.seenRequestIds.toMutableSet()
                val cachedUpdates = db.cachedRequests.toMutableMap()

                for (raffle in synced) {
                    val fetched = app.cloudSync.fetchRequests(raffle).getOrNull() ?: continue
                    cachedUpdates[raffle.id] = fetched
                    val unseenPending = fetched.filter {
                        it.status == RequestStatus.PENDING && !newSeen.contains(it.id)
                    }
                    if (unseenPending.isNotEmpty()) {
                        NotificationHelper.showNewRequestsNotification(
                            applicationContext,
                            raffle,
                            unseenPending
                        )
                        unseenPending.forEach { newSeen.add(it.id) }
                    }
                }

                app.repository.mutateDatabase { current ->
                    current.copy(
                        cachedRequests = current.cachedRequests + cachedUpdates,
                        seenRequestIds = current.seenRequestIds + newSeen
                    )
                }
                jobFinished(params, false)
            } catch (_: Throwable) {
                jobFinished(params, true)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        serviceScope.cancel()
        return true
    }
}
