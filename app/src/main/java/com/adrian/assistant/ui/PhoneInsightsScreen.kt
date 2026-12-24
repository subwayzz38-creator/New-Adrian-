package com.adrian.assistant.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adrian.assistant.core.AdrianHub
import com.adrian.assistant.core.DaySteps
import com.adrian.assistant.core.DeviceAnalysis
import com.adrian.assistant.core.DeviceAnalyzer
import com.adrian.assistant.core.GeminiAiEngine
import com.adrian.assistant.core.StepSnapshot
import com.adrian.assistant.core.StepTracker
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun PhoneInsightsScreen() {
    val ctx = LocalContext.current
    val tracker = remember { StepTracker.get(ctx) }
    val resume = rememberResumeTick()
    var refreshTick by remember { mutableIntStateOf(0) }
    var aiSummary by remember { mutableStateOf("") }
    var aiError by remember { mutableStateOf("") }
    var aiLoading by remember { mutableStateOf(false) }

    val activityPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) tracker.start()
        refreshTick++
    }

    LaunchedEffect(Unit) {
        if (tracker.hasPermission()) tracker.start()
        while (true) {
            delay(5_000L)
            refreshTick++
        }
    }

    val data = remember(resume, refreshTick) { DeviceAnalyzer.analyze(ctx) }
    val steps = data.steps

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenHeader("Phone Insights", onBack = { AdrianHub.screen = "home" }) {
            IconButton(
                onClick = { refreshTick++ },
                modifier = Modifier.testTag("insights_refresh_button")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh metrics", tint = AdColors.Teal)
            }
        }

        // ── Steps & Walking Distance Card ──
        StepsActivityCard(
            steps = steps,
            currentStride = tracker.strideMeters,
            onRequestPermission = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    activityPermLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                }
            },
            onSelectGoal = { goal ->
                tracker.goalSteps = goal
                refreshTick++
            },
            onSelectStride = { stride ->
                tracker.strideMeters = stride
                refreshTick++
            }
        )

        // ── One-Tap AI Phone Analysis ──
        AiPhoneAnalysisCard(
            data = data,
            summary = aiSummary,
            error = aiError,
            loading = aiLoading,
            onAnalyze = {
                if (!aiLoading) {
                    aiLoading = true
                    aiError = ""
                    aiSummary = ""
                    val prompt = DeviceAnalyzer.toAiPrompt(data)
                    GeminiAiEngine.streamChat(
                        context = ctx,
                        prompt = prompt,
                        history = emptyList(),
                        onDelta = { partial -> aiSummary = partial },
                        onComplete = { full ->
                            aiSummary = full
                            aiLoading = false
                        },
                        onError = { err ->
                            aiError = err
                            aiLoading = false
                        }
                    )
                }
            }
        )

        // ── Battery Card ──
        SectionLabel("Battery & Power")
        BatteryCard(data)

        // ── Storage & RAM ──
        SectionLabel("Storage & Memory")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            UsageCard(
                icon = Icons.Rounded.Storage,
                title = "Storage",
                usedGb = data.storageUsedGb,
                totalGb = data.storageTotalGb,
                detail = "${"%.1f".format(Locale.US, data.storageFreeGb)} GB free",
                tint = AdColors.Teal,
                warning = data.storageTotalGb > 0 && (data.storageFreeGb / data.storageTotalGb) < 0.12,
                modifier = Modifier.weight(1f)
            )
            UsageCard(
                icon = Icons.Rounded.Memory,
                title = "RAM",
                usedGb = data.ramUsedGb,
                totalGb = data.ramTotalGb,
                detail = "${"%.1f".format(Locale.US, data.ramAvailGb)} GB free",
                tint = if (data.lowMemory) AdColors.Danger else AdColors.Violet,
                warning = data.lowMemory,
                modifier = Modifier.weight(1f)
            )
        }

        // ── Connectivity & Device Info ──
        SectionLabel("Device & Connectivity")
        Column(
            Modifier
                .fillMaxWidth()
                .obsidianSurface(20.dp)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            InfoRow(
                Icons.Rounded.Wifi,
                "Network",
                if (data.downMbps > 0 && data.networkLabel != "Offline") "${data.networkLabel} · ${data.downMbps} Mbps link" else data.networkLabel,
                if (data.networkLabel == "Offline") AdColors.Amber else AdColors.Mint
            )
            InfoRow(Icons.Rounded.PhoneAndroid, "Device", data.deviceModel, AdColors.Teal)
            InfoRow(null, "OS Version", data.androidVersion, AdColors.Muted)
            InfoRow(null, "Security patch", data.securityPatch, AdColors.Muted)
            InfoRow(null, "Uptime", data.uptimeLabel, AdColors.Muted)
            InfoRow(null, "Installed apps", "${data.installedApps}", AdColors.Muted)
            InfoRow(null, "Workspace", "${data.openTasks} open tasks · ${data.upcomingReminders} alarms", AdColors.Muted)
        }

        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun StepsActivityCard(
    steps: StepSnapshot,
    currentStride: Float,
    onRequestPermission: () -> Unit,
    onSelectGoal: (Int) -> Unit,
    onSelectStride: (Float) -> Unit
) {
    val progress = if (steps.goalSteps > 0) (steps.todaySteps.toFloat() / steps.goalSteps).coerceIn(0f, 1f) else 0f
    val pct = (progress * 100).toInt()
    val accent = AdColors.Teal
    val track = AdColors.PanelHigh

    Column(
        Modifier
            .fillMaxWidth()
            .obsidianSurface(24.dp, highlighted = steps.sensorAvailable && steps.permissionGranted)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.AutoMirrored.Rounded.DirectionsWalk, null, tint = accent, modifier = Modifier.size(21.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Steps & Walking Distance", style = MaterialTheme.typography.titleLarge, color = AdColors.TextPrimary)
                Text(
                    when {
                        !steps.sensorAvailable -> "Hardware step sensor not available on this device"
                        !steps.permissionGranted -> "Permission required to read real steps"
                        else -> "Live hardware step counter · $pct% of daily goal"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (!steps.sensorAvailable || !steps.permissionGranted) AdColors.Amber else AdColors.Muted
                )
            }
        }

        when {
            !steps.sensorAvailable -> {
                Text(
                    "This device or emulator doesn't expose an Android step counter sensor, so ADRIAN won't display fake step counts.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AdColors.Muted
                )
            }
            !steps.permissionGranted -> {
                GradientButton(
                    text = "Allow Activity Recognition",
                    onClick = onRequestPermission,
                    modifier = Modifier.fillMaxWidth().testTag("insights_allow_steps_button"),
                    icon = Icons.AutoMirrored.Rounded.DirectionsWalk
                )
            }
            else -> {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(Modifier.size(124.dp), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.fillMaxSize()) {
                            val strokeW = 11.dp.toPx()
                            val inset = strokeW / 2f
                            val arcSize = Size(size.width - strokeW, size.height - strokeW)
                            drawArc(
                                color = track,
                                startAngle = -90f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(strokeW, cap = StrokeCap.Round)
                            )
                            if (progress > 0f) {
                                drawArc(
                                    color = accent,
                                    startAngle = -90f,
                                    sweepAngle = progress * 360f,
                                    useCenter = false,
                                    topLeft = Offset(inset, inset),
                                    size = arcSize,
                                    style = Stroke(strokeW, cap = StrokeCap.Round)
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                String.format(Locale.US, "%,d", steps.todaySteps),
                                fontFamily = DisplayFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 22.sp,
                                color = AdColors.TextPrimary
                            )
                            Text(
                                "of ${steps.goalSteps / 1000}k",
                                style = MaterialTheme.typography.labelSmall,
                                color = AdColors.Muted
                            )
                        }
                    }

                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        StepMetricLine("Distance", "${"%.2f".format(Locale.US, steps.distanceKm)} km", AdColors.Teal)
                        StepMetricLine("Est. calories", "${steps.calories} kcal", AdColors.Amber)
                        StepMetricLine("Active time", "${steps.activeMinutes} min", AdColors.Mint)
                    }
                }

                // 7-day bar chart
                if (steps.history.isNotEmpty()) {
                    SevenDayBarChart(steps.history, steps.goalSteps)
                }

                // Daily goal selector
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("DAILY GOAL", style = MaterialTheme.typography.labelSmall, color = AdColors.Subtle)
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(5000, 8000, 10000, 12000).forEach { goal ->
                            Chip("${goal / 1000}k steps", steps.goalSteps == goal) { onSelectGoal(goal) }
                        }
                    }
                }

                // Stride selector
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("STRIDE LENGTH", style = MaterialTheme.typography.labelSmall, color = AdColors.Subtle)
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "Short (0.68m)" to 0.68f,
                            "Average (0.76m)" to 0.762f,
                            "Long (0.85m)" to 0.85f
                        ).forEach { (label, value) ->
                            val selected = kotlin.math.abs(currentStride - value) < 0.03f
                            Chip(label, selected) { onSelectStride(value) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepMetricLine(label: String, value: String, color: Color) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(AdColors.PanelElevated)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StatusDot(color, 7.dp)
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = AdColors.Muted, modifier = Modifier.weight(1f))
        Text(value, fontFamily = MonoFont, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = AdColors.TextPrimary)
    }
}

@Composable
private fun SevenDayBarChart(history: List<DaySteps>, goal: Int) {
    val maxVal = maxOf(goal, history.maxOfOrNull { it.steps } ?: 1, 1).toFloat()
    val accent = AdColors.Teal
    val barBg = AdColors.PanelHigh
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("LAST 7 DAYS", style = MaterialTheme.typography.labelSmall, color = AdColors.Subtle)
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(78.dp)
        ) {
            val count = history.size.coerceAtLeast(1)
            val gap = 10.dp.toPx()
            val barW = ((size.width - gap * (count - 1)) / count).coerceAtLeast(8.dp.toPx())
            history.forEachIndexed { i, day ->
                val x = i * (barW + gap)
                drawRoundRect(
                    color = barBg,
                    topLeft = Offset(x, 0f),
                    size = Size(barW, size.height),
                    cornerRadius = CornerRadius(6.dp.toPx())
                )
                val frac = (day.steps / maxVal).coerceIn(0f, 1f)
                val h = (size.height * frac).coerceAtLeast(if (day.steps > 0) 4.dp.toPx() else 0f)
                if (h > 0f) {
                    drawRoundRect(
                        color = if (day.steps >= goal) AdColors.Mint else accent,
                        topLeft = Offset(x, size.height - h),
                        size = Size(barW, h),
                        cornerRadius = CornerRadius(6.dp.toPx())
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            history.forEach { day ->
                Text(
                    day.label.take(3),
                    style = MaterialTheme.typography.labelSmall,
                    color = AdColors.Subtle,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun AiPhoneAnalysisCard(
    data: DeviceAnalysis,
    summary: String,
    error: String,
    loading: Boolean,
    onAnalyze: () -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .obsidianSurface(22.dp, highlighted = summary.isNotBlank())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.AutoAwesome, null, tint = AdColors.Teal, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Smart Phone Analysis", style = MaterialTheme.typography.titleMedium, color = AdColors.TextPrimary, modifier = Modifier.weight(1f))
        }
        Text(
            DeviceAnalyzer.formatBriefSummary(data),
            style = MaterialTheme.typography.bodySmall,
            color = AdColors.Muted
        )
        GradientButton(
            text = if (loading) "Analyzing…" else "Ask ${AdrianHub.assistantName} to analyze my phone",
            onClick = onAnalyze,
            modifier = Modifier.fillMaxWidth().testTag("insights_ai_analyze_button"),
            icon = Icons.Rounded.AutoAwesome
        )
        if (loading && summary.isBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = AdColors.Teal)
                Spacer(Modifier.width(8.dp))
                Text("Reading battery, storage, RAM & steps…", style = MaterialTheme.typography.bodySmall, color = AdColors.Muted)
            }
        }
        if (summary.isNotBlank()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(AdColors.PanelElevated)
                    .border(1.dp, AdColors.Hairline, RoundedCornerShape(14.dp))
                    .padding(12.dp)
            ) {
                Text(summary, style = MaterialTheme.typography.bodyMedium, color = AdColors.TextPrimary)
            }
        }
        if (error.isNotBlank()) {
            Text(error, style = MaterialTheme.typography.bodySmall, color = AdColors.Danger)
        }
    }
}

@Composable
private fun BatteryCard(d: DeviceAnalysis) {
    val pct = d.batteryPct.coerceAtLeast(0)
    val frac = (pct / 100f).coerceIn(0f, 1f)
    val tint = when {
        d.batteryPct < 0 -> AdColors.Muted
        d.batteryHealth == "Overheating" || pct <= 20 -> AdColors.Danger
        d.charging -> AdColors.Mint
        else -> AdColors.Teal
    }
    Column(
        Modifier
            .fillMaxWidth()
            .obsidianSurface(20.dp)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (d.charging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                    null,
                    tint = tint,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (d.batteryPct >= 0) "$pct%" else "Unavailable",
                    fontFamily = DisplayFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                    color = AdColors.TextPrimary
                )
                Text("${d.chargeSource} · ${"%.1f".format(Locale.US, d.batteryTempC)}°C", style = MaterialTheme.typography.bodySmall, color = AdColors.Muted)
            }
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.16f))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(d.batteryHealth, style = MaterialTheme.typography.labelSmall, color = tint, fontWeight = FontWeight.Bold)
            }
        }
        LinearProgressIndicator(
            progress = { frac },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
            color = tint,
            trackColor = AdColors.PanelHigh
        )
    }
}

@Composable
private fun UsageCard(
    icon: ImageVector,
    title: String,
    usedGb: Double,
    totalGb: Double,
    detail: String,
    tint: Color,
    warning: Boolean,
    modifier: Modifier = Modifier
) {
    val frac = if (totalGb > 0) (usedGb / totalGb).toFloat().coerceIn(0f, 1f) else 0f
    Column(
        modifier
            .obsidianSurface(20.dp, highlighted = warning)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(7.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = AdColors.TextPrimary)
        }
        Text(
            if (totalGb > 0) "${"%.1f".format(Locale.US, usedGb)} / ${"%.1f".format(Locale.US, totalGb)} GB" else "—",
            fontFamily = MonoFont,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = AdColors.TextPrimary
        )
        LinearProgressIndicator(
            progress = { frac },
            modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape),
            color = tint,
            trackColor = AdColors.PanelHigh
        )
        Text(
            if (warning) "Low · $detail" else detail,
            style = MaterialTheme.typography.bodySmall,
            color = if (warning) AdColors.Danger else AdColors.Muted
        )
    }
}

@Composable
private fun InfoRow(icon: ImageVector?, label: String, value: String, tint: Color) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(label, style = MaterialTheme.typography.bodySmall, color = AdColors.Muted, modifier = Modifier.weight(0.45f))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = AdColors.TextPrimary, modifier = Modifier.weight(0.55f), textAlign = TextAlign.End)
    }
}
