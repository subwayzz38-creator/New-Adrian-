package com.adrian.assistant

import android.content.Context
import android.graphics.Bitmap
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import java.util.concurrent.atomic.AtomicBoolean

/** On-device MediaPipe hand landmark inference. Model is supplied by the Phase 5 CI workflow. */
class HandTrackingAnalyzer(
    context: Context,
    private val onResult: (List<Pair<Float, Float>>, String?) -> Unit
) : ImageAnalysis.Analyzer {
    private val busy = AtomicBoolean(false)
    private val landmarker: HandLandmarker? = runCatching {
        val base = BaseOptions.builder().setModelAssetPath("hand_landmarker.task").build()
        val options = HandLandmarker.HandLandmarkerOptions.builder()
            .setBaseOptions(base)
            .setRunningMode(RunningMode.IMAGE)
            .setNumHands(2)
            .build()
        HandLandmarker.createFromOptions(context, options)
    }.getOrNull()

    override fun analyze(image: ImageProxy) {
        if (!busy.compareAndSet(false, true)) { image.close(); return }
        try {
            val engine = landmarker
            if (engine == null) {
                onResult(emptyList(), "Hand model unavailable. Rebuild using the Phase 5 GitHub Actions workflow.")
                image.close()
                return
            }
            val bitmap: Bitmap = image.toBitmap()
            val rotated = if (image.imageInfo.rotationDegrees != 0) {
                val matrix = android.graphics.Matrix().apply { postRotate(image.imageInfo.rotationDegrees.toFloat()) }
                Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            } else bitmap
            val result = engine.detect(BitmapImageBuilder(rotated).build())
            val points = result.landmarks().flatten().map { it.x() to it.y() }
            val gesture = when {
                points.isEmpty() -> "No hand detected"
                points.size >= 21 -> "Hand detected · ${points.size / 21} hand(s)"
                else -> "Hand landmarks detected"
            }
            onResult(points, gesture)
            if (rotated !== bitmap) rotated.recycle()
            bitmap.recycle()
        } catch (e: Exception) {
            onResult(emptyList(), "Tracking error: ${e.message ?: "unknown"}")
        } finally {
            image.close()
            busy.set(false)
        }
    }

    fun close() { runCatching { landmarker?.close() } }
}
