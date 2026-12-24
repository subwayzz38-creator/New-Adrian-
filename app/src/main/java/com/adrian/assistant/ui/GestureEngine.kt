package com.adrian.assistant.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
import android.view.View
import com.adrian.assistant.core.GestureKind
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facedetector.FaceDetector
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

/**
 * Overlay drawn on top of the camera: hand skeletons, air-writing strokes, the face filter and a small HUD
 * (modelled on the "AI Face Filter + Air Writing Studio" demo: left pinch = change filter, right index = write).
 */
class AirCanvasView(context: Context) : View(context) {
    companion object {
        val FILTERS = listOf("None", "Frog", "Crown", "Cat ears", "Glasses")
        private val CONNECTIONS = listOf(
            0 to 1, 1 to 2, 2 to 3, 3 to 4, 0 to 5, 5 to 6, 6 to 7, 7 to 8, 5 to 9, 9 to 10, 10 to 11, 11 to 12,
            9 to 13, 13 to 14, 14 to 15, 15 to 16, 13 to 17, 17 to 18, 18 to 19, 19 to 20, 0 to 17
        )
    }

    private val lock = Any()
    private var hands: List<List<PointF>> = emptyList()
    private var face: RectF? = null
    private val strokes = mutableListOf<MutableList<PointF>>()
    private var current: MutableList<PointF>? = null
    @Volatile var filterIndex = 1
        private set
    /** Command mode hides the studio HUD/filter; signs trigger the user's mapped commands instead. */
    @Volatile var commandMode = false
    @Volatile var hudLine = ""

    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xE6FFFFFF.toInt(); style = Paint.Style.STROKE }
    private val joint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFE066.toInt() }
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFB026FF.toInt(); style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val hud = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.MONOSPACE; isFakeBoldText = true }

    fun update(newHands: List<List<PointF>>, newFace: RectF?, tip: PointF?) {
        synchronized(lock) {
            hands = newHands
            face = newFace
            if (tip != null) {
                val stroke = current ?: mutableListOf<PointF>().also { current = it; strokes.add(it) }
                val last = stroke.lastOrNull()
                // light smoothing so the ink isn't jittery
                stroke.add(if (last == null) PointF(tip.x, tip.y) else PointF(last.x * 0.4f + tip.x * 0.6f, last.y * 0.4f + tip.y * 0.6f))
            } else current = null
        }
        postInvalidate()
    }

    fun clear() { synchronized(lock) { strokes.clear(); current = null }; postInvalidate() }

    fun nextFilter() { filterIndex = (filterIndex + 1) % FILTERS.size; postInvalidate() }

    override fun onDraw(canvas: Canvas) { render(canvas, width.toFloat(), height.toFloat()) }

    fun render(c: Canvas, w: Float, h: Float) {
        synchronized(lock) {
            val f = face
            if (f != null && filterIndex > 0 && !commandMode) drawFilter(c, RectF(f.left * w, f.top * h, f.right * w, f.bottom * h))

            ink.strokeWidth = w * 0.016f
            strokes.forEach { s ->
                if (s.size == 1) { fill.color = ink.color; c.drawCircle(s[0].x * w, s[0].y * h, w * 0.008f, fill) }
                else if (s.size > 1) {
                    val p = Path()
                    p.moveTo(s[0].x * w, s[0].y * h)
                    for (i in 1 until s.size) p.lineTo(s[i].x * w, s[i].y * h)
                    c.drawPath(p, ink)
                }
            }

            line.strokeWidth = w * 0.005f
            hands.forEach { pts ->
                if (pts.size >= 21) {
                    CONNECTIONS.forEach { (a, b) -> c.drawLine(pts[a].x * w, pts[a].y * h, pts[b].x * w, pts[b].y * h, line) }
                    pts.forEach { c.drawCircle(it.x * w, it.y * h, w * 0.009f, joint) }
                }
            }

            if (commandMode) {
                hud.textSize = w * 0.034f
                hud.textAlign = Paint.Align.LEFT
                hud.color = 0xFF39FF14.toInt()
                c.drawText("COMMAND MODE", w * 0.03f, h * 0.05f, hud)
                hud.color = 0xFFFFFFFF.toInt()
                hud.textSize = w * 0.03f
                c.drawText(hudLine.ifBlank { "HOLD A SIGN TO RUN ITS COMMAND" }, w * 0.03f, h * 0.95f, hud)
                return
            }
            hud.textSize = w * 0.032f
            hud.textAlign = Paint.Align.LEFT
            hud.color = 0xFFFFE600.toInt()
            c.drawText("FILTER: " + FILTERS[filterIndex].uppercase(), w * 0.03f, h * 0.045f, hud)
            if (f != null) { hud.color = 0xFF39FF14.toInt(); c.drawText("FACE DETECTED", w * 0.03f, h * 0.085f, hud) }
            hud.textAlign = Paint.Align.RIGHT
            hud.color = 0xFFFFFFFF.toInt()
            c.drawText("LEFT: PINCH TO CHANGE", w * 0.97f, h * 0.045f, hud)
            hud.color = 0xFFFF40FF.toInt()
            c.drawText("RIGHT: INDEX TO WRITE", w * 0.97f, h * 0.085f, hud)
            hud.textAlign = Paint.Align.LEFT
            hud.textSize = w * 0.028f
            hud.color = 0xFFFFE600.toInt()
            c.drawText("LEFT HAND: FILTER", w * 0.03f, h * 0.95f, hud)
            hud.color = 0xFFFF40FF.toInt()
            c.drawText("RIGHT HAND: WRITING", w * 0.03f, h * 0.985f, hud)
        }
    }

    private fun drawFilter(c: Canvas, r: RectF) {
        val cx = r.centerX()
        val fw = r.width()
        val fh = r.height()
        when (FILTERS[filterIndex]) {
            "Frog" -> {
                fill.color = 0xFF2ECC40.toInt()
                c.drawOval(RectF(cx - fw * 0.6f, r.top - fh * 0.14f, cx + fw * 0.6f, r.top + fh * 0.1f), fill)
                for (side in listOf(-1f, 1f)) {
                    val ex = cx + side * fw * 0.3f
                    val ey = r.top - fh * 0.12f
                    fill.color = 0xFFFFFFFF.toInt(); c.drawCircle(ex, ey, fw * 0.14f, fill)
                    fill.color = 0xFF111111.toInt(); c.drawCircle(ex, ey, fw * 0.06f, fill)
                }
            }
            "Crown" -> {
                val left = cx - fw * 0.5f
                val right = cx + fw * 0.5f
                val base = r.top + fh * 0.02f
                val top = r.top - fh * 0.3f
                val p = Path()
                p.moveTo(left, base); p.lineTo(left, top); p.lineTo(left + fw * 0.25f, base - fh * 0.12f)
                p.lineTo(cx, top - fh * 0.05f); p.lineTo(right - fw * 0.25f, base - fh * 0.12f)
                p.lineTo(right, top); p.lineTo(right, base); p.close()
                fill.color = 0xFFFFC400.toInt(); c.drawPath(p, fill)
            }
            "Cat ears" -> {
                for (side in listOf(-1f, 1f)) {
                    val p = Path()
                    p.moveTo(cx + side * fw * 0.5f, r.top + fh * 0.1f)
                    p.lineTo(cx + side * fw * 0.42f, r.top - fh * 0.3f)
                    p.lineTo(cx + side * fw * 0.12f, r.top - fh * 0.02f)
                    p.close()
                    fill.color = 0xFFFF9F43.toInt(); c.drawPath(p, fill)
                }
            }
            else -> {
                val y = r.top + fh * 0.38f
                ink.color = 0xFF111111.toInt()
                val old = ink.strokeWidth
                ink.strokeWidth = fw * 0.05f
                c.drawCircle(cx - fw * 0.22f, y, fw * 0.17f, ink)
                c.drawCircle(cx + fw * 0.22f, y, fw * 0.17f, ink)
                c.drawLine(cx - fw * 0.05f, y, cx + fw * 0.05f, y, ink)
                ink.strokeWidth = old
                ink.color = 0xFFB026FF.toInt()
            }
        }
    }
}

/** Runs MediaPipe hand + face models on every camera frame and turns gestures into overlay actions. */
/** Command-mode hooks supplied by the Gesture screen. */
class GestureCallbacks(
    val commandMode: () -> Boolean,
    val holdMs: () -> Long,
    val onFire: (right: Boolean, kind: GestureKind) -> Unit
)

class GestureAnalyzer(
    context: Context,
    private val overlay: AirCanvasView,
    private val callbacks: GestureCallbacks? = null,
    private val onStatus: (String) -> Unit
) : ImageAnalysis.Analyzer {
    private val busy = AtomicBoolean(false)
    private val hands: HandLandmarker? = runCatching {
        val base = BaseOptions.builder().setModelAssetPath("hand_landmarker.task").build()
        HandLandmarker.createFromOptions(
            context,
            HandLandmarker.HandLandmarkerOptions.builder().setBaseOptions(base).setRunningMode(RunningMode.IMAGE).setNumHands(2).build()
        )
    }.getOrNull()
    private val faces: FaceDetector? = runCatching {
        val base = BaseOptions.builder().setModelAssetPath("face_detector.tflite").build()
        FaceDetector.createFromOptions(
            context,
            FaceDetector.FaceDetectorOptions.builder().setBaseOptions(base).setRunningMode(RunningMode.IMAGE).setMinDetectionConfidence(0.5f).build()
        )
    }.getOrNull()

    private var wasPinch = false
    private var lastFilterChange = 0L
    private var palmSince = 0L
    private var lastStatus = ""
    private var heldKey = ""
    private var heldSince = 0L
    private var armed = true
    private var lastFire = 0L

    private fun say(s: String) { if (s != lastStatus) { lastStatus = s; onStatus(s) } }

    private fun dist(a: PointF, b: PointF, w: Float, h: Float): Float {
        val dx = (a.x - b.x) * w
        val dy = (a.y - b.y) * h
        return sqrt(dx * dx + dy * dy)
    }

    private fun extended(p: List<PointF>, tip: Int, pip: Int, w: Float, h: Float) =
        dist(p[0], p[tip], w, h) > dist(p[0], p[pip], w, h) * 1.15f

    override fun analyze(image: ImageProxy) {
        if (!busy.compareAndSet(false, true)) { image.close(); return }
        var src: Bitmap? = null
        var frame: Bitmap? = null
        try {
            val engine = hands
            if (engine == null) { say("Hand model missing — rebuild with the GitHub workflow."); return }
            src = image.toBitmap()
            val m = Matrix()
            m.postRotate(image.imageInfo.rotationDegrees.toFloat())
            m.postScale(-1f, 1f) // mirror like a selfie so "left" and "right" hands match the user's
            frame = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
            val fw = frame.width.toFloat()
            val fh = frame.height.toFloat()
            val mp = BitmapImageBuilder(frame).build()

            val result = engine.detect(mp)
            val landmarks = result.landmarks()
            val handedness = result.handedness()
            val drawn = ArrayList<List<PointF>>()
            var tip: PointF? = null
            var pinch = false
            var palm = false
            for (i in landmarks.indices) {
                val pts = landmarks[i].map { PointF(it.x(), it.y()) }
                if (pts.size < 21) continue
                drawn.add(pts)
                val label = handedness.getOrNull(i)?.firstOrNull()?.categoryName().orEmpty()
                if (label.equals("Right", true)) {
                    val index = extended(pts, 8, 6, fw, fh)
                    val middle = extended(pts, 12, 10, fw, fh)
                    val ring = extended(pts, 16, 14, fw, fh)
                    val pinky = extended(pts, 20, 18, fw, fh)
                    if (index && !middle && !ring && !pinky) tip = pts[8]
                    if (index && middle && ring && pinky) palm = true
                } else if (label.equals("Left", true)) {
                    pinch = dist(pts[4], pts[8], fw, fh) < 0.28f * dist(pts[0], pts[9], fw, fh)
                }
            }

            val cb = callbacks
            if (cb != null && cb.commandMode()) {
                overlay.commandMode = true
                var seen: GestureKind? = null
                var seenRight = true
                for (i in landmarks.indices) {
                    val pts = landmarks[i].map { PointF(it.x(), it.y()) }
                    val kind = GestureClassifier.classify(pts, fw, fh) ?: continue
                    seen = kind
                    seenRight = handedness.getOrNull(i)?.firstOrNull()?.categoryName().orEmpty().equals("Right", true)
                    break
                }
                val now = SystemClock.elapsedRealtime()
                val k = seen
                if (k == null) {
                    heldKey = ""; armed = true
                    overlay.hudLine = ""
                    overlay.update(drawn, null, null)
                    say(if (drawn.isEmpty()) "Show a hand sign to run a command" else "Hand seen — make a sign")
                } else {
                    val key = (if (seenRight) "R" else "L") + k.key
                    if (key != heldKey) { heldKey = key; heldSince = now; armed = true }
                    val progress = ((now - heldSince).toFloat() / cb.holdMs().toFloat()).coerceIn(0f, 1f)
                    val hand = if (seenRight) "right" else "left"
                    if (armed && progress >= 1f && now - lastFire > 3000) {
                        armed = false
                        lastFire = now
                        cb.onFire(seenRight, k)
                        overlay.hudLine = k.emoji + " " + k.title.uppercase() + " ($hand) FIRED"
                        overlay.update(drawn, null, null)
                        say(k.emoji + " " + k.title + " (" + hand + ") — sent")
                    } else {
                        val label = if (armed) "Hold " + k.emoji + " " + k.title + " (" + hand + ") " + (progress * 100).toInt() + "%" else "Lower your hand to arm again"
                        overlay.hudLine = label.uppercase()
                        overlay.update(drawn, null, null)
                        say(label)
                    }
                }
                return
            }
            overlay.commandMode = false

            var faceRect: RectF? = null
            faces?.let { f ->
                val b = f.detect(mp).detections().firstOrNull()?.boundingBox()
                if (b != null) faceRect = RectF(b.left / fw, b.top / fh, b.right / fw, b.bottom / fh)
            }

            val now = SystemClock.elapsedRealtime()
            if (pinch && !wasPinch && now - lastFilterChange > 700) {
                overlay.nextFilter()
                lastFilterChange = now
            }
            wasPinch = pinch
            if (palm) {
                if (palmSince == 0L) palmSince = now
                else if (now - palmSince > 800) { overlay.clear(); palmSince = 0L }
            } else palmSince = 0L

            overlay.update(drawn, faceRect, tip)
            say(
                when {
                    tip != null -> "Writing in the air ✍️"
                    pinch -> "Pinch → filter: " + AirCanvasView.FILTERS[overlay.filterIndex]
                    palm -> "Hold your open right palm to clear"
                    drawn.isEmpty() -> "Show your hand to control ADRIAN"
                    else -> "Hand detected"
                }
            )
        } catch (e: Exception) {
            say("Tracking error: " + (e.message ?: "unknown"))
        } finally {
            image.close()
            if (frame != null && frame !== src) frame.recycle()
            src?.recycle()
            busy.set(false)
        }
    }

    fun close() {
        runCatching { hands?.close() }
        runCatching { faces?.close() }
    }
}
