package com.adrian.assistant.core

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import java.util.Locale

data class DeviceAnalysis(
    val batteryPct: Int,
    val charging: Boolean,
    val chargeSource: String,
    val batteryTempC: Float,
    val batteryHealth: String,
    val storageUsedGb: Double,
    val storageTotalGb: Double,
    val storageFreeGb: Double,
    val ramUsedGb: Double,
    val ramTotalGb: Double,
    val ramAvailGb: Double,
    val lowMemory: Boolean,
    val networkLabel: String,
    val downMbps: Int,
    val deviceModel: String,
    val androidVersion: String,
    val securityPatch: String,
    val uptimeLabel: String,
    val installedApps: Int,
    val openTasks: Int,
    val upcomingReminders: Int,
    val steps: StepSnapshot
)

/** Real on-device phone analyzer — reads actual battery, storage, RAM, network, OS, and step sensor data. */
object DeviceAnalyzer {
    fun analyze(context: Context): DeviceAnalysis {
        val app = context.applicationContext
        val batIntent = runCatching { app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }.getOrNull()
        val level = batIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) (level * 100 / scale) else -1
        val status = batIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val plugged = batIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1) ?: -1
        val source = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> "Wall charger"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
            else -> if (charging) "Charging" else "Battery"
        }
        val tempC = (batIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
        val healthCode = batIntent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN) ?: 0
        val health = when (healthCode) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheating"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Poor"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over voltage"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            else -> "Normal"
        }

        // Storage
        val stat = runCatching { StatFs(Environment.getDataDirectory().path) }.getOrNull()
        val totalBytes = stat?.totalBytes ?: 0L
        val freeBytes = stat?.availableBytes ?: 0L
        val usedBytes = (totalBytes - freeBytes).coerceAtLeast(0L)
        val gb = 1024.0 * 1024.0 * 1024.0

        // RAM
        val am = app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val ramTotalGb = memInfo.totalMem / gb
        val ramAvailGb = memInfo.availMem / gb
        val ramUsedGb = (ramTotalGb - ramAvailGb).coerceAtLeast(0.0)

        // Network
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = runCatching { cm.getNetworkCapabilities(cm.activeNetwork) }.getOrNull()
        val netLabel = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Connected"
        }
        val downMbps = ((caps?.linkDownstreamBandwidthKbps ?: 0) / 1000)

        // Uptime
        val upMs = SystemClock.elapsedRealtime()
        val upHours = upMs / 3_600_000L
        val upMins = (upMs % 3_600_000L) / 60_000L
        val uptimeLabel = if (upHours > 0) "${upHours}h ${upMins}m" else "${upMins}m"

        // Counts
        val installedApps = runCatching {
            app.packageManager.getInstalledApplications(0).size
        }.getOrDefault(0)
        val openTasks = AdrianWorkspaceStore.get(app).tasks().count { !it.done }
        val now = System.currentTimeMillis()
        val upcomingReminders = AdrianReminderStore.get(app).all().count { it.triggerAt > now }

        return DeviceAnalysis(
            batteryPct = batteryPct,
            charging = charging,
            chargeSource = source,
            batteryTempC = tempC,
            batteryHealth = health,
            storageUsedGb = usedBytes / gb,
            storageTotalGb = totalBytes / gb,
            storageFreeGb = freeBytes / gb,
            ramUsedGb = ramUsedGb,
            ramTotalGb = ramTotalGb,
            ramAvailGb = ramAvailGb,
            lowMemory = memInfo.lowMemory,
            networkLabel = netLabel,
            downMbps = downMbps,
            deviceModel = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}",
            androidVersion = "Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})",
            securityPatch = Build.VERSION.SECURITY_PATCH.ifBlank { "Unknown" },
            uptimeLabel = uptimeLabel,
            installedApps = installedApps,
            openTasks = openTasks,
            upcomingReminders = upcomingReminders,
            steps = StepTracker.get(app).snapshot()
        )
    }

    fun formatBriefSummary(d: DeviceAnalysis): String {
        val parts = mutableListOf<String>()
        if (d.batteryPct >= 0) parts += "Battery ${d.batteryPct}% (${d.batteryHealth}, ${"%.1f".format(Locale.US, d.batteryTempC)}°C)"
        if (d.storageTotalGb > 0) parts += "Storage ${"%.1f".format(Locale.US, d.storageFreeGb)} GB free of ${"%.1f".format(Locale.US, d.storageTotalGb)} GB"
        if (d.ramTotalGb > 0) parts += "RAM ${"%.1f".format(Locale.US, d.ramAvailGb)} GB free"
        parts += "Network: ${d.networkLabel}"
        if (d.steps.sensorAvailable && d.steps.permissionGranted) {
            parts += "Steps today: ${d.steps.todaySteps} (${"%.2f".format(Locale.US, d.steps.distanceKm)} km)"
        }
        return parts.joinToString(" · ") + "."
    }

    fun toAiPrompt(d: DeviceAnalysis): String = buildString {
        appendLine("Analyze this phone health and daily activity snapshot in 4 concise bullet points with practical tips:")
        appendLine("- Device: ${d.deviceModel}, ${d.androidVersion}")
        appendLine("- Battery: ${d.batteryPct}% (${if (d.charging) d.chargeSource else "discharging"}), health=${d.batteryHealth}, temp=${"%.1f".format(Locale.US, d.batteryTempC)}°C")
        appendLine("- Storage: ${"%.1f".format(Locale.US, d.storageUsedGb)} / ${"%.1f".format(Locale.US, d.storageTotalGb)} GB used (${"%.1f".format(Locale.US, d.storageFreeGb)} GB free)")
        appendLine("- RAM: ${"%.1f".format(Locale.US, d.ramUsedGb)} / ${"%.1f".format(Locale.US, d.ramTotalGb)} GB used, lowMemory=${d.lowMemory}")
        appendLine("- Network: ${d.networkLabel}, uptime=${d.uptimeLabel}, apps=${d.installedApps}")
        appendLine("- Open tasks: ${d.openTasks}, upcoming reminders: ${d.upcomingReminders}")
        if (d.steps.sensorAvailable && d.steps.permissionGranted) {
            appendLine("- Steps today: ${d.steps.todaySteps} / ${d.steps.goalSteps}, distance=${"%.2f".format(Locale.US, d.steps.distanceKm)} km, est calories=${d.steps.calories} kcal")
        } else {
            appendLine("- Step tracking: unavailable or permission not granted")
        }
    }
}
