package com.adrian.assistant.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.View

/** The hooded ADRIAN figure with glowing eyes, drawn in a 100x100 unit space (used in the app and the floating bubble). */
class AdrianAvatarView(context: Context) : View(context) {
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            50f, 50f, 50f,
            intArrayOf(0x887C4DFF.toInt(), 0x334F6BFF.toInt(), 0x00000000),
            floatArrayOf(0.35f, 0.7f, 1f), Shader.TileMode.CLAMP
        )
    }
    private val hoodPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(0f, 0f, 0f, 100f, 0xFF1F2766.toInt(), 0xFF05071A.toInt(), Shader.TileMode.CLAMP)
    }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f
        shader = LinearGradient(0f, 0f, 100f, 100f, 0xFF63DDF2.toInt(), 0xFF8B5CF6.toInt(), Shader.TileMode.CLAMP)
    }
    private val voidPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF02030A.toInt() }
    private val eyeGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.4f
        color = 0x5538D9F5
    }
    private val eyeFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF7BF3FF.toInt() }

    private val hood = Path().apply {
        moveTo(8f, 100f)
        cubicTo(8f, 78f, 22f, 66f, 30f, 60f)
        cubicTo(20f, 40f, 28f, 10f, 50f, 8f)
        cubicTo(72f, 10f, 80f, 40f, 70f, 60f)
        cubicTo(78f, 66f, 92f, 78f, 92f, 100f)
        close()
    }
    private val face = RectF(33f, 27f, 67f, 63f)
    private val eyeL = Path().apply {
        moveTo(35.5f, 43f); quadTo(40.5f, 39f, 46.5f, 44.5f); quadTo(41f, 48.5f, 35.5f, 43f); close()
    }
    private val eyeR = Path().apply {
        moveTo(64.5f, 43f); quadTo(59.5f, 39f, 53.5f, 44.5f); quadTo(59f, 48.5f, 64.5f, 43f); close()
    }

    override fun onDraw(canvas: Canvas) {
        val s = minOf(width, height).toFloat()
        if (s <= 0f) return
        canvas.save()
        canvas.translate((width - s) / 2f, (height - s) / 2f)
        canvas.scale(s / 100f, s / 100f)
        canvas.drawCircle(50f, 50f, 50f, glowPaint)
        canvas.drawPath(hood, hoodPaint)
        canvas.drawPath(hood, rimPaint)
        canvas.drawOval(face, voidPaint)
        canvas.drawPath(eyeL, eyeGlow)
        canvas.drawPath(eyeR, eyeGlow)
        canvas.drawPath(eyeL, eyeFill)
        canvas.drawPath(eyeR, eyeFill)
        canvas.restore()
    }
}
