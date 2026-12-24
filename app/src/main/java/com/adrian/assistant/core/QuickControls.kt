package com.adrian.assistant.core

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import kotlin.math.roundToInt

/** Flashlight, Do Not Disturb, volume and the Study / Sleep / Work profiles. */
object QuickControls {
    data class ModeProfile(val dnd: String, val volume: Int)

    val modes = listOf("Normal", "Study", "Sleep", "Work")
    val dndLevels = listOf("off", "priority", "alarms", "silence")

    @Volatile private var torchOn = false
    private var torchRegistered = false

    private fun prefs(c: Context) = c.getSharedPreferences("adrian_preferences", Context.MODE_PRIVATE)

    // ── flashlight ──
    private fun ensureTorchCallback(app: Context) {
        if (torchRegistered) return
        val cm = app.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        cm.registerTorchCallback(object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) { torchOn = enabled }
        }, Handler(Looper.getMainLooper()))
        torchRegistered = true
    }

    fun isTorchOn(context: Context): Boolean { ensureTorchCallback(context.applicationContext); return torchOn }

    fun setTorch(context: Context, on: Boolean?): String {
        val app = context.applicationContext
        val cm = app.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        ensureTorchCallback(app)
        val id = runCatching {
            cm.cameraIdList.firstOrNull { camId ->
                val ch = cm.getCameraCharacteristics(camId)
                ch.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    ch.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            }
        }.getOrNull() ?: return "This phone has no flashlight I can reach."
        val target = on ?: !torchOn
        return try {
            cm.setTorchMode(id, target)
            torchOn = target
            if (target) "Flashlight on." else "Flashlight off."
        } catch (e: Exception) {
            "I couldn't switch the flashlight. Another app may be using the camera."
        }
    }

    // ── Wi-Fi (Android no longer lets apps flip it, so open the system panel) ──
    fun wifiIntent(): Intent =
        (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
        else Intent(Settings.ACTION_WIFI_SETTINGS)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    // ── Do Not Disturb ──
    private fun nm(c: Context) = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun hasDndAccess(c: Context): Boolean = nm(c).isNotificationPolicyAccessGranted

    fun dndAccessIntent(): Intent =
        Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun isDndOn(c: Context): Boolean = nm(c).currentInterruptionFilter.let {
        it != NotificationManager.INTERRUPTION_FILTER_ALL && it != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
    }

    fun setDnd(c: Context, level: String): Boolean {
        val manager = nm(c)
        if (!manager.isNotificationPolicyAccessGranted) return false
        val filter = when (level) {
            "priority" -> NotificationManager.INTERRUPTION_FILTER_PRIORITY
            "alarms" -> NotificationManager.INTERRUPTION_FILTER_ALARMS
            "silence" -> NotificationManager.INTERRUPTION_FILTER_NONE
            else -> NotificationManager.INTERRUPTION_FILTER_ALL
        }
        manager.setInterruptionFilter(filter)
        return true
    }

    // ── volume (media stream) ──
    fun volume(c: Context, action: String, percent: Int?): String {
        val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val stream = AudioManager.STREAM_MUSIC
        val max = am.getStreamMaxVolume(stream)
        return runCatching {
            when (action) {
                "up" -> { am.adjustStreamVolume(stream, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI); "Volume up." }
                "down" -> { am.adjustStreamVolume(stream, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI); "Volume down." }
                "mute" -> { am.adjustStreamVolume(stream, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI); "Muted." }
                "unmute" -> { am.adjustStreamVolume(stream, AudioManager.ADJUST_UNMUTE, AudioManager.FLAG_SHOW_UI); "Sound back on." }
                "max" -> { am.setStreamVolume(stream, max, AudioManager.FLAG_SHOW_UI); "Volume at maximum." }
                else -> {
                    val p = (percent ?: 50).coerceIn(0, 100)
                    am.setStreamVolume(stream, (max * p / 100f).roundToInt().coerceIn(0, max), AudioManager.FLAG_SHOW_UI)
                    "Volume set to $p percent."
                }
            }
        }.getOrDefault("I couldn't change the volume.")
    }

    fun volumePercent(c: Context): Int {
        val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return (am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100f / max).roundToInt()
    }

    // ── modes ──
    private fun defaultProfile(mode: String) = when (mode) {
        "Study" -> ModeProfile("priority", 30)
        "Sleep" -> ModeProfile("alarms", 10)
        "Work" -> ModeProfile("priority", 50)
        else -> ModeProfile("off", -1)
    }

    fun profile(c: Context, mode: String): ModeProfile {
        val d = defaultProfile(mode)
        val p = prefs(c)
        return ModeProfile(p.getString("mode_${mode}_dnd", d.dnd) ?: d.dnd, p.getInt("mode_${mode}_vol", d.volume))
    }

    fun saveProfile(c: Context, mode: String, profile: ModeProfile) {
        prefs(c).edit().putString("mode_${mode}_dnd", profile.dnd).putInt("mode_${mode}_vol", profile.volume).apply()
    }

    fun applyMode(c: Context, mode: String): String {
        val p = profile(c, mode)
        val parts = mutableListOf<String>()
        if (hasDndAccess(c)) {
            setDnd(c, p.dnd)
            parts += when (p.dnd) {
                "priority" -> "Do Not Disturb: priority only"
                "alarms" -> "Do Not Disturb: alarms only"
                "silence" -> "Do Not Disturb: total silence"
                else -> "Do Not Disturb off"
            }
        } else if (p.dnd != "off") {
            parts += "Do Not Disturb needs access in More, Assistant Modes"
        }
        if (p.volume >= 0) {
            volume(c, "set", p.volume)
            parts += "volume ${p.volume} percent"
        }
        return "$mode mode on" + if (parts.isEmpty()) "." else ". " + parts.joinToString(", ") + "."
    }
}
