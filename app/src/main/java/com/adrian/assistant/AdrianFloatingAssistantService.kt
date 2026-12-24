package com.adrian.assistant

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** Visible, user-enabled floating panel shown after the wake phrase is recognized. */
class AdrianFloatingAssistantService : Service() {
    private var windowManager: WindowManager? = null
    private var panel: LinearLayout? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return }
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(14))
            background = GradientDrawable().apply {
                setColor(Color.rgb(18, 24, 44))
                cornerRadius = dp(22).toFloat()
                setStroke(dp(1), Color.rgb(130, 105, 220))
            }
        }
        root.addView(TextView(this).apply {
            text = "ADRIAN  ·  ONLINE"
            setTextColor(Color.rgb(100, 220, 242))
            textSize = 12f
        })
        root.addView(TextView(this).apply {
            text = "Hello! I'm here. What would you like me to do?"
            setTextColor(Color.WHITE)
            textSize = 17f
            setPadding(0, dp(10), 0, dp(12))
        })
        root.addView(Button(this).apply {
            text = "TALK TO ADRIAN"
            setOnClickListener {
                val open = Intent(this@AdrianFloatingAssistantService, MainActivity::class.java).apply {
                    action = "com.adrian.assistant.WAKE"
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                startActivity(open)
                stopSelf()
            }
        })
        root.addView(Button(this).apply { text = "DISMISS"; setOnClickListener { stopSelf() } })
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE
        val params = WindowManager.LayoutParams(
            dp(300), WindowManager.LayoutParams.WRAP_CONTENT, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = dp(90) }
        panel = root
        runCatching { windowManager?.addView(root, params) }.onFailure { stopSelf() }
    }

    override fun onDestroy() {
        panel?.let { runCatching { windowManager?.removeView(it) } }
        panel = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
