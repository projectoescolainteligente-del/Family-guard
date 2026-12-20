package com.example.util

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import android.provider.Settings
import com.example.data.model.AppCategory
import java.util.Calendar

data class DailyAppUsageEntry(
    val packageName: String,
    val appName: String,
    val category: AppCategory,
    val minutesToday: Int
)

data class DeviceUsageReport(
    val totalMinutesToday: Int,
    val apps: List<DailyAppUsageEntry>
)

/**
 * Transparent, opt-in helper for reading real daily foreground app usage via Android's
 * UsageStatsManager when the user explicitly grants Usage Access permission.
 */
object UsageStatsHelper {

    fun hasUsageStatsPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun openUsageStatsSettings(context: Context) {
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun readTodayUsage(context: Context, maxApps: Int = 15): DeviceUsageReport {
        if (!hasUsageStatsPermission(context)) {
            return DeviceUsageReport(totalMinutesToday = 0, apps = emptyList())
        }
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return DeviceUsageReport(totalMinutesToday = 0, apps = emptyList())

        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startMs = cal.timeInMillis
        val endMs = System.currentTimeMillis().coerceAtLeast(startMs + 1000L)

        val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, startMs, endMs)
            .orEmpty()

        val totalsByPkg = mutableMapOf<String, Long>()
        for (item in stats) {
            val pkg = item.packageName ?: continue
            val fg = item.totalTimeInForeground
            if (fg <= 0L) continue
            if (pkg == context.packageName) continue
            if (isIgnoredSystemPackage(pkg)) continue
            totalsByPkg[pkg] = (totalsByPkg[pkg] ?: 0L) + fg
        }

        val pm = context.packageManager
        val entries = totalsByPkg.entries
            .mapNotNull { (pkg, fgMs) ->
                val minutes = (fgMs / 60_000L).toInt().coerceIn(0, 1440)
                if (minutes <= 0) return@mapNotNull null
                val label = resolveLabel(pm, pkg).take(80)
                DailyAppUsageEntry(
                    packageName = pkg.take(160),
                    appName = label,
                    category = categorizePackage(pkg),
                    minutesToday = minutes
                )
            }
            .sortedByDescending { it.minutesToday }

        val totalMinutes = entries.sumOf { it.minutesToday }.coerceIn(0, 1440)
        return DeviceUsageReport(
            totalMinutesToday = totalMinutes,
            apps = entries.take(maxApps)
        )
    }

    private fun isIgnoredSystemPackage(pkg: String): Boolean {
        return pkg.contains("launcher", ignoreCase = true) ||
            pkg == "com.android.settings" ||
            pkg == "com.android.systemui" ||
            pkg == "com.google.android.gms" ||
            pkg == "android"
    }

    private fun resolveLabel(pm: android.content.pm.PackageManager, pkg: String): String {
        return try {
            val info = pm.getApplicationInfo(pkg, 0)
            pm.getApplicationLabel(info).toString().ifBlank { pkg.substringAfterLast('.') }
        } catch (_: Exception) {
            pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        }
    }

    private fun categorizePackage(pkg: String): AppCategory {
        val lower = pkg.lowercase()
        return when {
            lower.contains("whatsapp") || lower.contains("telegram") || lower.contains("messaging") ||
                lower.contains("orca") || lower.contains("signal") || lower.contains("viber") ||
                lower.contains("mms") || lower.contains("discord") || lower.contains("phone") ->
                AppCategory.COMMUNICATION
            lower.contains("instagram") || lower.contains("facebook") || lower.contains("tiktok") ||
                lower.contains("musically") || lower.contains("snapchat") || lower.contains("twitter") ||
                lower.contains("trill") || lower.contains("threads") ->
                AppCategory.SOCIAL
            lower.contains("youtube") || lower.contains("netflix") || lower.contains("twitch") ||
                lower.contains("spotify") || lower.contains("prime") || lower.contains("disney") ->
                AppCategory.VIDEO
            lower.contains("game") || lower.contains("roblox") || lower.contains("minecraft") ||
                lower.contains("supercell") || lower.contains("pubg") || lower.contains("freefire") ||
                lower.contains("ea.") || lower.contains("unity") ->
                AppCategory.GAMES
            lower.contains("classroom") || lower.contains("duolingo") || lower.contains("khan") ||
                lower.contains("quizlet") || lower.contains("docs") || lower.contains("translate") ||
                lower.contains("wikipedia") || lower.contains("notion") ->
                AppCategory.EDUCATION
            lower.contains("chrome") || lower.contains("browser") || lower.contains("maps") ||
                lower.contains("calculator") || lower.contains("calendar") || lower.contains("camera") ->
                AppCategory.UTILITIES
            else -> AppCategory.OTHER
        }
    }
}
