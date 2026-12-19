package com.rifapro.app.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.rifapro.app.MainActivity
import com.rifapro.app.R
import com.rifapro.app.data.Raffle
import com.rifapro.app.data.TicketRequest
import com.rifapro.app.data.formatMoneyByCode

object NotificationHelper {
    const val CHANNEL_ID = "rifapro_requests"
    const val EXTRA_OPEN_REQUESTS_RAFFLE_ID = "open_requests_raffle_id"
    private const val JOB_ID = 4201
    private const val INTERVAL_MS = 15L * 60L * 1000L

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_requests),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notification_channel_requests_desc)
                enableVibration(true)
                enableLights(true)
            }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showNewRequestsNotification(
        context: Context,
        raffle: Raffle,
        newRequests: List<TicketRequest>
    ) {
        if (newRequests.isEmpty() || !hasNotificationPermission(context)) return

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_REQUESTS_RAFFLE_ID, raffle.id)
        }
        val pi = PendingIntent.getActivity(
            context,
            raffle.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title: String
        val body: String
        if (newRequests.size == 1) {
            val r = newRequests.first()
            title = "Nueva solicitud · ${raffle.title}"
            val nums = r.numbers.joinToString(", ")
            val total = formatMoneyByCode(r.totalAmount, r.currency)
            body = "${r.buyerName} quiere el #$nums ($total). Toca para aprobar."
        } else {
            val totalNums = newRequests.sumOf { it.numbers.size }
            title = "${newRequests.size} nuevas solicitudes · ${raffle.title}"
            body = "$totalNums números solicitados en total. Toca para revisar y agregarlos."
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(raffle.id.hashCode(), notification)
        }
    }

    fun scheduleBackgroundSync(context: Context, enabled: Boolean) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        if (!enabled) {
            scheduler.cancel(JOB_ID)
            return
        }
        val alreadyScheduled = scheduler.allPendingJobs.any { it.id == JOB_ID }
        if (alreadyScheduled) return

        val component = ComponentName(context, RequestSyncJobService::class.java)
        val info = JobInfo.Builder(JOB_ID, component)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(INTERVAL_MS)
            .setPersisted(true)
            .build()
        runCatching { scheduler.schedule(info) }
    }
}
