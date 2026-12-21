package com.rescuebackup.app.backup

import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.usage.NetworkStatsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.Process
import android.os.StatFs
import android.view.WindowManager
import java.net.Inet4Address
import java.net.NetworkInterface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class AppUsageEntry(
    val appName: String,
    val packageName: String,
    val foregroundMillis: Long
)

data class InstalledAppEntry(
    val appName: String,
    val packageName: String,
    val versionName: String,
    val isSystemApp: Boolean,
    val firstInstallTimeMillis: Long
)

data class DataUsageReport(
    val periodDays: Int,
    val available: Boolean,
    val wifiRxBytes: Long,
    val wifiTxBytes: Long,
    val mobileRxBytes: Long,
    val mobileTxBytes: Long,
    val note: String
) {
    val wifiTotalBytes: Long get() = wifiRxBytes + wifiTxBytes
    val mobileTotalBytes: Long get() = mobileRxBytes + mobileTxBytes
    val combinedTotalBytes: Long get() = wifiTotalBytes + mobileTotalBytes
}

data class ActivityReportBundle(
    val generatedAtMillis: Long,
    val usageAccessGranted: Boolean,
    val deviceSpecs: Map<String, String>,
    val screenTime7Days: List<AppUsageEntry>,
    val screenTime30Days: List<AppUsageEntry>,
    val dataUsage: DataUsageReport,
    val installedApps: List<InstalledAppEntry>,
    val unavailableNotes: List<String>
)

object ActivityReportCollector {

    fun hasUsageAccess(context: Context): Boolean {
        return try {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
                ?: return false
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
            mode == AppOpsManager.MODE_ALLOWED
        } catch (_: Exception) {
            false
        }
    }

    fun collect(context: Context): ActivityReportBundle {
        val now = System.currentTimeMillis()
        val usageGranted = hasUsageAccess(context)
        val specs = collectDeviceSpecs(context)
        val apps = collectInstalledApps(context)
        val screenTime7 = if (usageGranted) collectScreenTime(context, now, 7) else emptyList()
        val screenTime30 = if (usageGranted) collectScreenTime(context, now, 30) else emptyList()
        val dataUsage = if (usageGranted) {
            collectDataUsage(context, now, 30)
        } else {
            DataUsageReport(
                periodDays = 30,
                available = false,
                wifiRxBytes = 0L,
                wifiTxBytes = 0L,
                mobileRxBytes = 0L,
                mobileTxBytes = 0L,
                note = "Usage Access permission not granted in Android Settings."
            )
        }

        val notes = listOf(
            "IMEI number: Restricted by Android 10+ for non-system apps (skipped safely).",
            "Wi-Fi passwords: Encrypted by Android OS and inaccessible without root (skipped safely)."
        )

        return ActivityReportBundle(
            generatedAtMillis = now,
            usageAccessGranted = usageGranted,
            deviceSpecs = specs,
            screenTime7Days = screenTime7,
            screenTime30Days = screenTime30,
            dataUsage = dataUsage,
            installedApps = apps,
            unavailableNotes = notes
        )
    }

    private fun collectDeviceSpecs(context: Context): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        map["Manufacturer"] = Build.MANUFACTURER.orEmpty()
        map["Brand"] = Build.BRAND.orEmpty()
        map["Model"] = Build.MODEL.orEmpty()
        map["Device"] = Build.DEVICE.orEmpty()
        map["Android Version"] = "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            map["Security Patch"] = Build.VERSION.SECURITY_PATCH.orEmpty()
        }
        map["Build Display"] = Build.DISPLAY.orEmpty()
        map["Hardware / SoC"] = Build.HARDWARE.orEmpty()
        map["Supported ABIs"] = Build.SUPPORTED_ABIS.joinToString(", ")
        map["CPU Cores"] = Runtime.getRuntime().availableProcessors().toString()

        // RAM
        try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            if (am != null) {
                val mem = ActivityManager.MemoryInfo()
                am.getMemoryInfo(mem)
                map["RAM Total"] = BackupPathHelper.formatBytes(mem.totalMem)
                map["RAM Available"] = BackupPathHelper.formatBytes(mem.availMem)
            }
        } catch (_: Exception) {
            // Safe fallback
        }

        // Internal Storage
        try {
            val stat = StatFs(Environment.getDataDirectory().absolutePath)
            map["Storage Total"] = BackupPathHelper.formatBytes(stat.totalBytes)
            map["Storage Free"] = BackupPathHelper.formatBytes(stat.availableBytes)
        } catch (_: Exception) {
            // Safe fallback
        }

        // Battery
        try {
            val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            if (battery != null) {
                val level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                val pct = if (level >= 0) (level * 100) / scale else -1
                val tempC = battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10.0
                val voltageMv = battery.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)
                val status = battery.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                val statusText = when (status) {
                    BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"
                    BatteryManager.BATTERY_STATUS_FULL -> "Full"
                    BatteryManager.BATTERY_STATUS_DISCHARGING -> "Discharging"
                    else -> "Unknown"
                }
                val tech = battery.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY).orEmpty()
                if (pct >= 0) map["Battery Level"] = "$pct% ($statusText)"
                if (tempC > 0) map["Battery Temp"] = String.format(Locale.US, "%.1f °C", tempC)
                if (voltageMv > 0) map["Battery Voltage"] = "$voltageMv mV"
                if (tech.isNotBlank()) map["Battery Tech"] = tech
            }
        } catch (_: Exception) {
            // Safe fallback
        }

        // Display
        try {
            val dm = context.resources.displayMetrics
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            val refreshRate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                context.display?.refreshRate
            } else {
                @Suppress("DEPRECATION")
                wm?.defaultDisplay?.refreshRate
            }
            map["Display Resolution"] = "${dm.widthPixels} x ${dm.heightPixels} px"
            map["Display Density"] = "${dm.densityDpi} dpi"
            if (refreshRate != null && refreshRate > 0f) {
                map["Display Refresh"] = String.format(Locale.US, "%.0f Hz", refreshRate)
            }
        } catch (_: Exception) {
            // Safe fallback
        }

        // Local IP (offline interface read, no INTERNET permission needed)
        map["Local IP Address"] = getLocalIpAddresses().ifEmpty { listOf("Offline / None") }
            .joinToString(", ")

        return map
    }

    private fun getLocalIpAddresses(): List<String> {
        val result = mutableListOf<String>()
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return result
            while (interfaces.hasMoreElements()) {
                val nif = interfaces.nextElement()
                if (!nif.isUp || nif.isLoopback) continue
                val addrs = nif.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (!addr.isLoopbackAddress && addr is Inet4Address) {
                        val host = addr.hostAddress
                        if (!host.isNullOrBlank()) {
                            result.add("${nif.name}: $host")
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Safe fallback
        }
        return result
    }

    private fun collectInstalledApps(context: Context): List<InstalledAppEntry> {
        val pm = context.packageManager
        val list = mutableListOf<InstalledAppEntry>()
        try {
            val apps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledApplications(0)
            }
            for (info in apps) {
                val pkg = info.packageName ?: continue
                val label = try {
                    pm.getApplicationLabel(info).toString()
                } catch (_: Exception) {
                    pkg
                }
                val pkgInfo = try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
                    } else {
                        @Suppress("DEPRECATION")
                        pm.getPackageInfo(pkg, 0)
                    }
                } catch (_: Exception) {
                    null
                }
                val isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                list.add(
                    InstalledAppEntry(
                        appName = label,
                        packageName = pkg,
                        versionName = pkgInfo?.versionName ?: "",
                        isSystemApp = isSystem,
                        firstInstallTimeMillis = pkgInfo?.firstInstallTime ?: 0L
                    )
                )
            }
        } catch (_: Exception) {
            // Safe fallback
        }
        return list.sortedWith(compareBy<InstalledAppEntry> { it.isSystemApp }.thenBy { it.appName.lowercase(Locale.US) })
    }

    private fun collectScreenTime(context: Context, nowMillis: Long, days: Int): List<AppUsageEntry> {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return emptyList()
        val pm = context.packageManager
        val startMillis = nowMillis - days.toLong() * 24L * 60L * 60L * 1000L

        return try {
            val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, startMillis, nowMillis)
                ?: return emptyList()
            val merged = HashMap<String, Long>()
            for (s in stats) {
                val pkg = s.packageName ?: continue
                val fg = s.totalTimeInForeground
                if (fg > 0L) {
                    merged[pkg] = (merged[pkg] ?: 0L) + fg
                }
            }
            merged.entries
                .map { (pkg, ms) ->
                    val name = try {
                        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
                        } else {
                            @Suppress("DEPRECATION")
                            pm.getApplicationInfo(pkg, 0)
                        }
                        pm.getApplicationLabel(info).toString()
                    } catch (_: Exception) {
                        pkg
                    }
                    AppUsageEntry(name, pkg, ms)
                }
                .sortedByDescending { it.foregroundMillis }
                .take(150)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun collectDataUsage(context: Context, nowMillis: Long, days: Int): DataUsageReport {
        val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as? NetworkStatsManager
            ?: return DataUsageReport(days, false, 0L, 0L, 0L, 0L, "NetworkStatsManager unavailable")
        val startMillis = nowMillis - days.toLong() * 24L * 60L * 60L * 1000L

        var wifiRx = 0L
        var wifiTx = 0L
        var mobRx = 0L
        var mobTx = 0L
        var anyOk = false

        try {
            @Suppress("DEPRECATION")
            val wifiBucket = nsm.querySummaryForDevice(ConnectivityManager.TYPE_WIFI, null, startMillis, nowMillis)
            if (wifiBucket != null) {
                wifiRx = wifiBucket.rxBytes.coerceAtLeast(0L)
                wifiTx = wifiBucket.txBytes.coerceAtLeast(0L)
                anyOk = true
            }
        } catch (_: Exception) {
            // Some OEMs restrict Wi-Fi stats
        }

        try {
            @Suppress("DEPRECATION")
            val mobileBucket = nsm.querySummaryForDevice(ConnectivityManager.TYPE_MOBILE, null, startMillis, nowMillis)
            if (mobileBucket != null) {
                mobRx = mobileBucket.rxBytes.coerceAtLeast(0L)
                mobTx = mobileBucket.txBytes.coerceAtLeast(0L)
                anyOk = true
            }
        } catch (_: Exception) {
            // Expected on Wi-Fi only tablets or when subscriber ID is restricted
        }

        return DataUsageReport(
            periodDays = days,
            available = anyOk,
            wifiRxBytes = wifiRx,
            wifiTxBytes = wifiTx,
            mobileRxBytes = mobRx,
            mobileTxBytes = mobTx,
            note = if (anyOk) "Last $days days summary" else "Restricted by device/OS"
        )
    }

    fun formatDeviceInfoText(bundle: ActivityReportBundle, timeZone: TimeZone = TimeZone.getDefault()): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).apply {
            this.timeZone = timeZone
        }
        val sb = StringBuilder()
        sb.append("RESCUE BACKUP - DEVICE & SYSTEM REPORT\n")
        sb.append("Generated: ${fmt.format(Date(bundle.generatedAtMillis))}\n")
        sb.append("========================================\n\n")
        for ((k, v) in bundle.deviceSpecs) {
            sb.append(String.format(Locale.US, "%-20s %s\n", "$k:", v))
        }
        sb.append("\nRESTRICTED / SKIPPED FIELDS\n")
        sb.append("----------------------------------------\n")
        for (n in bundle.unavailableNotes) {
            sb.append("- $n\n")
        }
        return sb.toString()
    }

    fun formatScreenTimeCsv(entries: List<AppUsageEntry>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append("App Name,Package Name,Foreground Time,Minutes\r\n")
        for (e in entries) {
            val minutes = String.format(Locale.US, "%.1f", e.foregroundMillis / 60_000.0)
            sb.append(BackupPathHelper.escapeCsvField(e.appName)).append(',')
            sb.append(BackupPathHelper.escapeCsvField(e.packageName)).append(',')
            sb.append(BackupPathHelper.escapeCsvField(BackupPathHelper.formatDuration(e.foregroundMillis))).append(',')
            sb.append(minutes).append("\r\n")
        }
        return sb.toString()
    }

    fun formatScreenTimeSummary(bundle: ActivityReportBundle): String {
        val sb = StringBuilder()
        sb.append("RESCUE BACKUP - SCREEN TIME REPORT\n")
        sb.append("========================================\n")
        if (!bundle.usageAccessGranted) {
            sb.append("Usage Access permission was NOT granted in Android Settings.\n")
            sb.append("Enable: Settings -> Apps -> Special app access -> Usage access -> Rescue Backup\n")
            return sb.toString()
        }
        val total7 = bundle.screenTime7Days.sumOf { it.foregroundMillis }
        val total30 = bundle.screenTime30Days.sumOf { it.foregroundMillis }
        sb.append("Last 7 days total:  ${BackupPathHelper.formatDuration(total7)}\n")
        sb.append("Last 30 days total: ${BackupPathHelper.formatDuration(total30)}\n\n")
        sb.append("TOP APPS (LAST 7 DAYS)\n")
        sb.append("----------------------------------------\n")
        for ((idx, e) in bundle.screenTime7Days.take(40).withIndex()) {
            sb.append(
                String.format(
                    Locale.US,
                    "%2d. %-28s %s (%s)\n",
                    idx + 1,
                    e.appName.take(28),
                    BackupPathHelper.formatDuration(e.foregroundMillis),
                    e.packageName
                )
            )
        }
        return sb.toString()
    }

    fun formatDataUsageText(report: DataUsageReport): String {
        val sb = StringBuilder()
        sb.append("RESCUE BACKUP - DATA USAGE (${report.periodDays} DAYS)\n")
        sb.append("========================================\n")
        if (!report.available) {
            sb.append("Status: Unavailable (${report.note})\n")
            return sb.toString()
        }
        sb.append("Wi-Fi Downloaded:   ${BackupPathHelper.formatBytes(report.wifiRxBytes)}\n")
        sb.append("Wi-Fi Uploaded:     ${BackupPathHelper.formatBytes(report.wifiTxBytes)}\n")
        sb.append("Wi-Fi Total:        ${BackupPathHelper.formatBytes(report.wifiTotalBytes)}\n\n")
        sb.append("Mobile Downloaded:  ${BackupPathHelper.formatBytes(report.mobileRxBytes)}\n")
        sb.append("Mobile Uploaded:    ${BackupPathHelper.formatBytes(report.mobileTxBytes)}\n")
        sb.append("Mobile Total:       ${BackupPathHelper.formatBytes(report.mobileTotalBytes)}\n\n")
        sb.append("Combined Total:     ${BackupPathHelper.formatBytes(report.combinedTotalBytes)}\n")
        return sb.toString()
    }

    fun formatInstalledAppsCsv(apps: List<InstalledAppEntry>, timeZone: TimeZone = TimeZone.getDefault()): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { this.timeZone = timeZone }
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append("App Name,Package Name,Version,Type,Installed Date\r\n")
        for (a in apps) {
            val type = if (a.isSystemApp) "System" else "User"
            val date = if (a.firstInstallTimeMillis > 0L) fmt.format(Date(a.firstInstallTimeMillis)) else ""
            sb.append(BackupPathHelper.escapeCsvField(a.appName)).append(',')
            sb.append(BackupPathHelper.escapeCsvField(a.packageName)).append(',')
            sb.append(BackupPathHelper.escapeCsvField(a.versionName)).append(',')
            sb.append(type).append(',')
            sb.append(date).append("\r\n")
        }
        return sb.toString()
    }
}
