package com.adrian.assistant.core

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class DaySteps(val dateKey: String, val label: String, val steps: Int)

data class StepSnapshot(
    val sensorAvailable: Boolean,
    val permissionGranted: Boolean,
    val todaySteps: Int,
    val goalSteps: Int,
    val distanceKm: Double,
    val calories: Int,
    val activeMinutes: Int,
    val history: List<DaySteps>
)

/**
 * Hardware-backed step counter & walking distance tracker using Sensor.TYPE_STEP_COUNTER
 * (fallback: Sensor.TYPE_STEP_DETECTOR). Uses zero simulated/mock data.
 */
class StepTracker private constructor(private val app: Context) : SensorEventListener {
    private val prefs = app.getSharedPreferences("adrian_steps", Context.MODE_PRIVATE)
    private val sm = app.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val counterSensor: Sensor? = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
    private val detectorSensor: Sensor? = sm.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
    private var listening = false
    private val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val dayLabelFmt = SimpleDateFormat("EEE", Locale.getDefault())

    companion object {
        @Volatile private var instance: StepTracker? = null
        fun get(context: Context): StepTracker = instance ?: synchronized(this) {
            instance ?: StepTracker(context.applicationContext).also { instance = it }
        }
        const val DEFAULT_GOAL = 8000
        const val DEFAULT_STRIDE_METERS = 0.762
    }

    fun hasSensor(): Boolean = counterSensor != null || detectorSensor != null

    fun hasPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(app, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED
        } else true
    }

    var goalSteps: Int
        get() = prefs.getInt("goal_steps", DEFAULT_GOAL).coerceIn(1000, 50_000)
        set(value) { prefs.edit().putInt("goal_steps", value.coerceIn(1000, 50_000)).apply() }

    var strideMeters: Float
        get() = prefs.getFloat("stride_m", DEFAULT_STRIDE_METERS.toFloat()).coerceIn(0.4f, 1.2f)
        set(value) { prefs.edit().putFloat("stride_m", value.coerceIn(0.4f, 1.2f)).apply() }

    fun start() {
        if (listening || !hasPermission() || !hasSensor()) return
        val sensor = counterSensor ?: detectorSensor ?: return
        listening = sm.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
    }

    fun stop() {
        if (!listening) return
        runCatching { sm.unregisterListener(this) }
        listening = false
    }

    private fun todayKey(): String = dateFmt.format(Date())

    fun snapshot(): StepSnapshot {
        val today = todayKey()
        val steps = loadHistoryMap()[today] ?: 0
        val distKm = steps * strideMeters / 1000.0
        val calories = (steps * 0.04).toInt()
        val activeMin = (steps / 100)
        return StepSnapshot(
            sensorAvailable = hasSensor(),
            permissionGranted = hasPermission(),
            todaySteps = steps,
            goalSteps = goalSteps,
            distanceKm = distKm,
            calories = calories,
            activeMinutes = activeMin,
            history = last7Days()
        )
    }

    private fun last7Days(): List<DaySteps> {
        val map = loadHistoryMap()
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -6)
        return (0..6).map {
            val key = dateFmt.format(cal.time)
            val label = dayLabelFmt.format(cal.time)
            cal.add(Calendar.DAY_OF_YEAR, 1)
            DaySteps(key, label, map[key] ?: 0)
        }
    }

    private fun loadHistoryMap(): MutableMap<String, Int> {
        val raw = prefs.getString("history", "{}") ?: "{}"
        val out = mutableMapOf<String, Int>()
        runCatching {
            val obj = JSONObject(raw)
            obj.keys().forEach { k -> out[k] = obj.optInt(k, 0) }
        }
        return out
    }

    private fun saveTodaySteps(steps: Int) {
        val map = loadHistoryMap()
        map[todayKey()] = steps.coerceAtLeast(0)
        // Keep last 30 days
        val trimmed = map.entries.sortedByDescending { it.key }.take(30)
        val obj = JSONObject()
        trimmed.forEach { (k, v) -> obj.put(k, v) }
        prefs.edit().putString("history", obj.toString()).apply()
    }

    override fun onSensorChanged(event: SensorEvent?) {
        event ?: return
        val today = todayKey()
        when (event.sensor.type) {
            Sensor.TYPE_STEP_COUNTER -> {
                val totalSinceBoot = event.values[0].toInt()
                val savedDay = prefs.getString("baseline_day", "")
                val savedBaseline = prefs.getInt("baseline_value", -1)
                if (savedDay != today || savedBaseline < 0 || totalSinceBoot < savedBaseline) {
                    // Preserve any steps already recorded earlier today on reboot
                    val existingToday = if (savedDay == today) (loadHistoryMap()[today] ?: 0) else 0
                    prefs.edit()
                        .putString("baseline_day", today)
                        .putInt("baseline_value", totalSinceBoot - existingToday)
                        .apply()
                    saveTodaySteps(existingToday)
                } else {
                    val delta = (totalSinceBoot - savedBaseline).coerceAtLeast(0)
                    saveTodaySteps(delta)
                }
            }
            Sensor.TYPE_STEP_DETECTOR -> {
                val map = loadHistoryMap()
                saveTodaySteps((map[today] ?: 0) + event.values[0].toInt().coerceAtLeast(1))
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
