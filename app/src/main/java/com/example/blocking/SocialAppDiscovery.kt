package com.example.blocking

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import com.example.data.user.BlockedAppEntity

data class InstalledAppCandidate(
    val packageName: String,
    val label: String,
    val isKnownSocial: Boolean,
)

object SocialAppDiscovery {

    val KNOWN_SOCIAL_PACKAGES: Set<String> = setOf(
        "com.zhiliaoapp.musically",      // TikTok
        "com.ss.android.ugc.trill",      // TikTok (global variant)
        "com.ss.android.ugc.aweme",      // TikTok / Douyin
        "org.telegram.messenger",        // Telegram
        "org.telegram.messenger.web",    // Telegram Web APK
        "org.telegram.plus",             // Plus Messenger
        "org.thunderdog.challegram",     // Telegram X
        "com.facebook.katana",           // Facebook
        "com.facebook.lite",             // Facebook Lite
        "com.facebook.orca",             // Messenger
        "com.facebook.mlite",            // Messenger Lite
        "com.instagram.android",         // Instagram
        "com.instagram.lite",            // Instagram Lite
        "com.instagram.barcelona",       // Threads
        "com.google.android.youtube",    // YouTube
        "com.whatsapp",                  // WhatsApp
        "com.whatsapp.w4b",              // WhatsApp Business
        "com.snapchat.android",          // Snapchat
        "com.twitter.android",           // X (Twitter)
        "com.twitter.android.lite",      // X Lite
        "com.reddit.frontpage",          // Reddit
        "com.discord",                   // Discord
        "com.imo.android.imoim",         // imo
        "com.linkedin.android",          // LinkedIn
        "com.pinterest",                 // Pinterest
    )

    private val ALWAYS_PROTECTED_PACKAGES: Set<String> = setOf(
        "com.android.settings",
        "com.android.dialer",
        "com.google.android.dialer",
        "com.samsung.android.dialer",
        "com.android.phone",
        "com.android.incallui",
        "com.samsung.android.incallui",
        "com.android.systemui",
        "com.android.emergency",
    )

    fun protectedSystemPackages(context: Context): Set<String> {
        val protectedSet = ALWAYS_PROTECTED_PACKAGES.toMutableSet()
        protectedSet.add(context.packageName)

        val pm = context.packageManager
        val dialIntent = Intent(Intent.ACTION_DIAL)
        pm.queryIntentActivities(dialIntent, PackageManager.MATCH_DEFAULT_ONLY).forEach {
            protectedSet.add(it.activityInfo.packageName)
        }
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        pm.queryIntentActivities(homeIntent, PackageManager.MATCH_DEFAULT_ONLY).forEach {
            protectedSet.add(it.activityInfo.packageName)
        }
        return protectedSet
    }

    fun isSocialApp(appInfo: ApplicationInfo): Boolean {
        if (appInfo.packageName in KNOWN_SOCIAL_PACKAGES) return true
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            appInfo.category == ApplicationInfo.CATEGORY_SOCIAL
    }

    fun discoverLaunchableApps(context: Context): List<InstalledAppCandidate> {
        val pm = context.packageManager
        val protectedSet = protectedSystemPackages(context)
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = pm.queryIntentActivities(launcherIntent, 0)

        val seen = LinkedHashMap<String, InstalledAppCandidate>()
        for (ri in resolved) {
            val pkg = ri.activityInfo?.packageName ?: continue
            if (pkg in protectedSet || seen.containsKey(pkg)) continue
            val appInfo = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull() ?: continue
            val label = ri.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: pkg
            seen[pkg] = InstalledAppCandidate(
                packageName = pkg,
                label = label,
                isKnownSocial = isSocialApp(appInfo),
            )
        }
        return seen.values.sortedWith(
            compareByDescending<InstalledAppCandidate> { it.isKnownSocial }
                .thenBy { it.label.lowercase() }
        )
    }

    fun mergeWithExisting(
        discovered: List<InstalledAppCandidate>,
        existing: List<BlockedAppEntity>,
        isInitialSetup: Boolean,
    ): List<BlockedAppEntity> {
        val existingMap = existing.associateBy { it.packageName }
        return discovered.map { candidate ->
            val prev = existingMap[candidate.packageName]
            BlockedAppEntity(
                packageName = candidate.packageName,
                label = candidate.label,
                isBlocked = prev?.isBlocked ?: (if (isInitialSetup) candidate.isKnownSocial else candidate.isKnownSocial),
                isKnownSocial = candidate.isKnownSocial,
            )
        }
    }
}
