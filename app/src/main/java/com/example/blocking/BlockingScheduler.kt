package com.example.blocking

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.user.BlockedAppEntity
import com.example.data.user.UserDatabase
import com.example.data.user.UserPreferencesRepository
import com.example.domain.ReadingDayClock
import java.util.TimeZone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object BlockingScheduler {

    private const val REQ_RESET = 2001
    private const val REQ_REMINDER = 2002
    private const val REQ_PAUSE_END = 2003
    private const val WATCHDOG_JOB_ID = 3001
    const val REMINDER_CHANNEL_ID = "tikbible_daily_reminder"

    suspend fun evaluateAndSync(context: Context) {
        val appContext = context.applicationContext
        val prefs = UserPreferencesRepository(appContext)
        val db = UserDatabase.getInstance(appContext)
        val settings = prefs.getSettingsOnce()

        scheduleResetAlarm(appContext, settings.resetHour, settings.resetMinute)
        scheduleReminderAlarm(appContext, settings.reminderEnabled, settings.reminderHour, settings.reminderMinute)
        scheduleWatchdogJob(appContext)

        if (settings.pauseUntilEpochMs > System.currentTimeMillis()) {
            schedulePauseEndAlarm(appContext, settings.pauseUntilEpochMs)
        }

        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val eval = ReadingDayClock.evaluateWithTamperGuard(
            nowWallMs = nowWall,
            nowElapsedMs = nowElapsed,
            timeZone = TimeZone.getDefault(),
            resetHour = settings.resetHour,
            resetMinute = settings.resetMinute,
            lastAnchorWallMs = settings.lastAnchorWallMs,
            lastAnchorElapsedMs = settings.lastAnchorElapsedMs,
            maxLogicalDateSeenIso = settings.maxLogicalDateSeen,
        )
        if (!eval.isBackwardTamperDetected) {
            prefs.updateClockAnchor(nowWall, nowElapsed, eval.logicalDate.toIsoString())
        }

        val isTodayDone = db.dailyCompletionDao().getByDate(eval.logicalDate.toIsoString()) != null
        val isPaused = settings.pauseUntilEpochMs > nowWall
        val hasBlockedApps = db.blockedAppDao().getBlockedAppsOnce().isNotEmpty()
        val hasPerms = PermissionHelper.hasUsageAccess(appContext) &&
            PermissionHelper.hasOverlayPermission(appContext)

        val shouldMonitor = settings.onboardingCompleted && !isTodayDone && !isPaused && hasBlockedApps && hasPerms
        val serviceIntent = Intent(appContext, AppMonitorService::class.java)
        if (shouldMonitor) {
            runCatching { ContextCompat.startForegroundService(appContext, serviceIntent) }
        } else {
            appContext.stopService(serviceIntent)
        }
    }

    fun scheduleResetAlarm(context: Context, resetHour: Int, resetMinute: Int) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerAt = ReadingDayClock.nextResetEpochMs(
            nowEpochMs = System.currentTimeMillis(),
            timeZone = TimeZone.getDefault(),
            resetHour = resetHour,
            resetMinute = resetMinute,
        )
        val pi = PendingIntent.getBroadcast(
            context,
            REQ_RESET,
            Intent(context, ResetAlarmReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        scheduleExactOrFallback(am, triggerAt, pi)
    }

    fun schedulePauseEndAlarm(context: Context, pauseUntilEpochMs: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(
            context,
            REQ_PAUSE_END,
            Intent(context, ResetAlarmReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        scheduleExactOrFallback(am, pauseUntilEpochMs, pi)
    }

    fun scheduleReminderAlarm(
        context: Context,
        enabled: Boolean,
        reminderHour: Int,
        reminderMinute: Int,
    ) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(
            context,
            REQ_REMINDER,
            Intent(context, ReminderAlarmReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (!enabled) {
            am.cancel(pi)
            return
        }
        val triggerAt = ReadingDayClock.nextReminderEpochMs(
            nowEpochMs = System.currentTimeMillis(),
            timeZone = TimeZone.getDefault(),
            reminderHour = reminderHour,
            reminderMinute = reminderMinute,
        )
        scheduleExactOrFallback(am, triggerAt, pi)
    }

    fun scheduleWatchdogJob(context: Context) {
        val js = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
        if (js.allPendingJobs.any { it.id == WATCHDOG_JOB_ID }) return
        val job = JobInfo.Builder(
            WATCHDOG_JOB_ID,
            ComponentName(context, BlockWatchdogJobService::class.java),
        )
            .setPeriodic(15 * 60 * 1000L)
            .setPersisted(true)
            .build()
        runCatching { js.schedule(job) }
    }

    private fun scheduleExactOrFallback(am: AlarmManager, triggerAtMs: Long, pi: PendingIntent) {
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        if (canExact) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
        }
    }
}

class ResetAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                BlockingScheduler.evaluateAndSync(context)
            } finally {
                pending.finish()
            }
        }
    }
}

class BootAndTimeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                BlockingScheduler.evaluateAndSync(context)
            } finally {
                pending.finish()
            }
        }
    }
}

class PackageAddedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_PACKAGE_ADDED) return
        if (intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return
        val pkg = intent.data?.schemeSpecificPart ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val protectedSet = SocialAppDiscovery.protectedSystemPackages(context)
                if (pkg in protectedSet) return@launch
                val pm = context.packageManager
                val appInfo = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull() ?: return@launch
                if (SocialAppDiscovery.isSocialApp(appInfo)) {
                    val label = pm.getApplicationLabel(appInfo).toString().ifBlank { pkg }
                    UserDatabase.getInstance(context).blockedAppDao().upsert(
                        BlockedAppEntity(
                            packageName = pkg,
                            label = label,
                            isBlocked = true,
                            isKnownSocial = true,
                        )
                    )
                    BlockingScheduler.evaluateAndSync(context)
                }
            } finally {
                pending.finish()
            }
        }
    }
}

class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val prefs = UserPreferencesRepository(context)
                val db = UserDatabase.getInstance(context)
                val settings = prefs.getSettingsOnce()
                // Reschedule tomorrow's reminder immediately
                BlockingScheduler.scheduleReminderAlarm(
                    context = context,
                    enabled = settings.reminderEnabled,
                    reminderHour = settings.reminderHour,
                    reminderMinute = settings.reminderMinute,
                )
                if (!settings.onboardingCompleted || !settings.reminderEnabled) return@launch

                val eval = ReadingDayClock.evaluateWithTamperGuard(
                    nowWallMs = System.currentTimeMillis(),
                    nowElapsedMs = SystemClock.elapsedRealtime(),
                    timeZone = TimeZone.getDefault(),
                    resetHour = settings.resetHour,
                    resetMinute = settings.resetMinute,
                    lastAnchorWallMs = settings.lastAnchorWallMs,
                    lastAnchorElapsedMs = settings.lastAnchorElapsedMs,
                    maxLogicalDateSeenIso = settings.maxLogicalDateSeen,
                )
                val alreadyDone = db.dailyCompletionDao().getByDate(eval.logicalDate.toIsoString()) != null
                if (alreadyDone) return@launch

                if (!PermissionHelper.hasNotificationPermission(context)) return@launch
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    nm.createNotificationChannel(
                        NotificationChannel(
                            BlockingScheduler.REMINDER_CHANNEL_ID,
                            context.getString(R.string.channel_reminder_name),
                            NotificationManager.IMPORTANCE_DEFAULT,
                        )
                    )
                }
                val openPi = PendingIntent.getActivity(
                    context,
                    2099,
                    Intent(context, MainActivity::class.java).apply {
                        action = MainActivity.ACTION_OPEN_TODAY_READER
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                val notif = NotificationCompat.Builder(context, BlockingScheduler.REMINDER_CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_stat_tikbible)
                    .setContentTitle(context.getString(R.string.notif_reminder_title))
                    .setContentText(context.getString(R.string.notif_reminder_body))
                    .setAutoCancel(true)
                    .setContentIntent(openPi)
                    .build()
                nm.notify(2002, notif)
            } finally {
                pending.finish()
            }
        }
    }
}

class BlockWatchdogJobService : JobService() {
    override fun onStartJob(params: JobParameters?): Boolean {
        CoroutineScope(Dispatchers.Default).launch {
            try {
                BlockingScheduler.evaluateAndSync(applicationContext)
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean = true
}
