package com.example.blocking

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.user.UserDatabase
import com.example.data.user.UserPreferencesRepository
import com.example.domain.ReadingDayClock
import com.example.domain.ReadingPlanEngine
import com.example.domain.ReadingPlanType
import java.util.TimeZone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Foreground monitoring service active ONLY while today's reading goal is incomplete,
 * blocking is not paused, and permissions are granted. Stops itself automatically on completion.
 */
class AppMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var monitorJob: Job? = null
    private lateinit var overlayController: BlockOverlayController
    private var lastForegroundPackage: String? = null

    override fun onCreate() {
        super.onCreate()
        overlayController = BlockOverlayController(this)
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = buildForegroundNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        if (monitorJob?.isActive != true) {
            monitorJob = serviceScope.launch { monitorLoop() }
        }
        return START_STICKY
    }

    private suspend fun monitorLoop() {
        val db = UserDatabase.getInstance(applicationContext)
        val prefs = UserPreferencesRepository(applicationContext)
        val protectedPackages = SocialAppDiscovery.protectedSystemPackages(applicationContext)
        val usageStats = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

        while (serviceScope.isActive) {
            val settings = prefs.getSettingsOnce()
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
            val hasPerms = PermissionHelper.hasUsageAccess(applicationContext) &&
                PermissionHelper.hasOverlayPermission(applicationContext)

            if (!settings.onboardingCompleted || isTodayDone || isPaused || !hasPerms) {
                withContext(Dispatchers.Main) { overlayController.dismiss() }
                stopSelf()
                return
            }

            val blockedMap = db.blockedAppDao().getBlockedAppsOnce()
                .filter { it.packageName !in protectedPackages }
                .associateBy { it.packageName }

            if (blockedMap.isEmpty()) {
                withContext(Dispatchers.Main) { overlayController.dismiss() }
                stopSelf()
                return
            }

            val fgPackage = detectForegroundPackage(usageStats, nowWall)
            val blockedEntity = fgPackage?.let { blockedMap[it] }

            if (blockedEntity != null) {
                val planType = ReadingPlanType.fromId(settings.activePlanId)
                val planKey = ReadingPlanEngine.stateKey(planType, settings.customPlanBookCodes)
                val planState = db.readingPlanDao().getByPlanId(planKey)
                val chapters = ReadingPlanEngine.getTodaysChapters(
                    plan = planType,
                    currentIndex = planState?.currentChapterIndex ?: 0,
                    dailyGoalChapters = settings.dailyGoalChapters,
                    customBookCodes = settings.customPlanBookCodes,
                )
                val summary = ReadingPlanEngine.formatPassageSummary(chapters, settings.uiLanguage)
                withContext(Dispatchers.Main) {
                    overlayController.show(
                        blockedPackage = blockedEntity.packageName,
                        appLabel = blockedEntity.label,
                        passageSummary = summary,
                    )
                }
            } else if (fgPackage != null && fgPackage != packageName) {
                withContext(Dispatchers.Main) { overlayController.dismiss() }
            }

            delay(450L)
        }
    }

    private fun detectForegroundPackage(
        usageStats: UsageStatsManager,
        nowWall: Long,
    ): String? {
        val events = usageStats.queryEvents(nowWall - 15_000L, nowWall)
        val event = UsageEvents.Event()
        var latestPkg: String? = null
        var latestTs = 0L
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val isResume = event.eventType == UsageEvents.Event.ACTIVITY_RESUMED ||
                @Suppress("DEPRECATION")
                (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                    event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND)
            if (isResume && event.timeStamp >= latestTs) {
                latestTs = event.timeStamp
                latestPkg = event.packageName
            }
        }
        if (latestPkg != null) {
            lastForegroundPackage = latestPkg
        }
        return lastForegroundPackage
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.channel_blocking_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.channel_blocking_desc)
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildForegroundNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            101,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_tikbible)
            .setContentTitle(getString(R.string.notif_blocking_active_title))
            .setContentText(getString(R.string.notif_blocking_active_body))
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openIntent)
            .build()
    }

    override fun onDestroy() {
        overlayController.dismiss()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "tikbible_blocker_monitor"
        const val NOTIFICATION_ID = 1001
    }
}
