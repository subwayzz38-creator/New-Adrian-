package com.adrian.assistant.ui

import android.graphics.PointF
import com.adrian.assistant.core.GestureKind
import kotlin.math.sqrt

/** Turns 21 MediaPipe hand landmarks into one of the [GestureKind] signs (or null when unsure). */
object GestureClassifier {
    fun classify(p: List<PointF>, w: Float, h: Float): GestureKind? {
        if (p.size < 21) return null
        fun d(a: Int, b: Int): Float {
            val dx = (p[a].x - p[b].x) * w
            val dy = (p[a].y - p[b].y) * h
            return sqrt(dx * dx + dy * dy)
        }
        val palm = d(0, 9).coerceAtLeast(1f)
        fun up(tip: Int, pip: Int) = d(0, tip) > d(0, pip) * 1.15f

        val index = up(8, 6)
        val middle = up(12, 10)
        val ring = up(16, 14)
        val pinky = up(20, 18)
        val thumb = d(4, 5) > palm * 0.6f
        val pinch = d(4, 8) < palm * 0.28f

        if (pinch && middle && ring && pinky) return GestureKind.OK
        val fingers = listOf(index, middle, ring, pinky).count { it }
        return when {
            fingers == 4 -> if (thumb) GestureKind.OPEN_PALM else GestureKind.FOUR
            fingers == 0 -> when {
                thumb && p[4].y < p[2].y && p[4].y < p[5].y -> GestureKind.THUMBS_UP
                !thumb -> GestureKind.FIST
                else -> null
            }
            index && !middle && !ring && !pinky -> GestureKind.POINT
            index && middle && !ring && !pinky -> GestureKind.PEACE
            index && middle && ring && !pinky -> GestureKind.THREE
            index && pinky && !middle && !ring -> GestureKind.ROCK
            thumb && pinky && !index && !middle && !ring -> GestureKind.CALL_ME
            else -> null
        }
    }
}
