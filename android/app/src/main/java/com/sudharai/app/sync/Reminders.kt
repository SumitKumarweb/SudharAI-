package com.sudharai.app.sync

import com.sudharai.app.core.tr
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.sudharai.app.MainActivity
import com.sudharai.app.R
import com.sudharai.app.SudharApp
import com.sudharai.app.data.local.AppSettings
import com.sudharai.app.data.remote.apiCall
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Local reminders (no push server needed):
 *  - STUDY   at the user's chosen time, skipped if they already studied today
 *  - STREAK  at 9 PM, only if today's practice is still pending
 *  - INBOX   at ~8:30 AM, shows new server notifications (e.g. the CA capsule) as a system notification
 */
object Reminders {
    const val CHANNEL_STUDY = "study"
    const val CHANNEL_UPDATES = "updates"
    private val IST = ZoneId.of("Asia/Kolkata")

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL_STUDY, "Study reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Daily study and streak reminders"
        })
        nm.createNotificationChannel(NotificationChannel(CHANNEL_UPDATES, "Updates", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Current affairs capsule, results and account updates"
        })
    }

    fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** (Re)schedules all reminders from the current settings. Safe to call often. */
    fun schedule(context: Context, s: AppSettings) {
        val wm = WorkManager.getInstance(context)
        fun daily(name: String, kind: String, hour: Int, minute: Int, enabled: Boolean) {
            if (!enabled) { wm.cancelUniqueWork(name); return }
            val req = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(delayUntil(hour, minute), TimeUnit.MILLISECONDS)
                .setInputData(workDataOf("kind" to kind))
                .build()
            wm.enqueueUniquePeriodicWork(name, ExistingPeriodicWorkPolicy.UPDATE, req)
        }
        daily("reminder_study", "STUDY", s.reminderHour, s.reminderMinute, s.studyReminder)
        daily("reminder_streak", "STREAK", 21, 0, s.streakReminder)
        daily("reminder_inbox", "INBOX", 8, 30, s.caAlerts)
    }

    private fun delayUntil(hour: Int, minute: Int): Long {
        val now = LocalDateTime.now(IST)
        var next = LocalDateTime.of(LocalDate.now(IST), LocalTime.of(hour, minute))
        if (!next.isAfter(now)) next = next.plusDays(1)
        return Duration.between(now, next).toMillis()
    }

    fun show(context: Context, id: Int, channel: String, title: String, body: String) {
        if (!canPost(context)) return
        val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(context, id, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_sudhar)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        try { NotificationManagerCompat.from(context).notify(id, n) } catch (_: SecurityException) {}
    }

    fun todayKey(): String = LocalDate.now(IST).toString()
}

class ReminderWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val c = (applicationContext as SudharApp).container
        if (!c.session.isLoggedIn()) return Result.success()
        val s = c.settings.current()
        val studiedToday = s.lastStudyDate == Reminders.todayKey()
        when (inputData.getString("kind")) {
            "STUDY" -> if (s.studyReminder && !studiedToday) Reminders.show(
                applicationContext, 101, Reminders.CHANNEL_STUDY,
                tr("Padhai ka time!", "Time to study!"), tr("Aaj ka 10-min Fix ready hai. Bas 10 sawaal — chalo shuru karein.", "Today's 10-min Fix is ready. Just 10 questions — let's start."),
            )
            "STREAK" -> if (s.streakReminder && !studiedToday) Reminders.show(
                applicationContext, 102, Reminders.CHANNEL_STUDY,
                tr("Streak bachao!", "Save your streak!"), tr("Aaj abhi tak practice nahi hui. 5 minute do, streak zinda rakho.", "You haven't practised today. Give it 5 minutes and keep your streak alive."),
            )
            "INBOX" -> if (s.caAlerts) {
                apiCall { c.api.notifications() }.onSuccess { res ->
                    val fresh = res.items.filter { !it.read && it.createdAt > s.lastSeenNotifAt }
                    fresh.take(3).forEachIndexed { i, n -> Reminders.show(applicationContext, 200 + i, Reminders.CHANNEL_UPDATES, n.title, n.body) }
                    res.items.maxOfOrNull { it.createdAt }?.let { c.settings.setLastSeenNotif(it) }
                }
            }
        }
        return Result.success()
    }
}
