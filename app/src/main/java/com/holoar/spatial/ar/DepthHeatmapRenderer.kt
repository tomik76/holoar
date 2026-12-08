package com.holoar.spatial.ar

import android.graphics.Bitmap
import android.graphics.Color
import com.google.ar.core.Frame
import com.google.ar.core.exceptions.NotYetAvailableException
import com.holoar.spatial.model.OcclusionMode
import java.nio.ByteOrder

/**
 * Generates a lightweight holographic depth heatmap Bitmap from ARCore 16-bit depth frames
 * for the AR Pro Telemetry Visualizer. Always closes the acquired Image immediately.
 */
class DepthHeatmapRenderer {

    private var lastUpdateMs = 0L

    fun tryRenderHeatmap(frame: Frame, mode: OcclusionMode): Bitmap? {
        if (mode == OcclusionMode.OFF) return null
        val now = System.currentTimeMillis()
        if (now - lastUpdateMs < UPDATE_INTERVAL_MS) return null

        val image = try {
            if (mode == OcclusionMode.RAW) {
                try {
                    frame.acquireRawDepthImage16Bits()
                } catch (_: NotYetAvailableException) {
                    frame.acquireDepthImage16Bits()
                }
            } else {
                frame.acquireDepthImage16Bits()
            }
        } catch (_: Throwable) {
            return null
        }

        return try {
            lastUpdateMs = now
            val width = image.width
            val height = image.height
            if (width <= 0 || height <= 0) return null

            val plane = image.planes[0]
            val buffer = plane.buffer.order(ByteOrder.LITTLE_ENDIAN)
            val rowStride = plane.rowStride
            val pixelStride = plane.pixelStride

            val targetW = minOf(96, width)
            val targetH = minOf(72, height)
            val pixels = IntArray(targetW * targetH)

            for (ty in 0 until targetH) {
                val sy = (ty * height) / targetH
                for (tx in 0 until targetW) {
                    val sx = (tx * width) / targetW
                    val offset = sy * rowStride + sx * pixelStride
                    val depthMm = if (offset + 1 < buffer.limit()) {
                        buffer.getShort(offset).toInt() and 0xFFFF
                    } else {
                        0
                    }
                    pixels[ty * targetW + tx] = depthMmToColor(depthMm)
                }
            }

            Bitmap.createBitmap(pixels, targetW, targetH, Bitmap.Config.ARGB_8888)
        } finally {
            image.close()
        }
    }

    private fun depthMmToColor(depthMm: Int): Int {
        if (depthMm <= 0) return Color.argb(40, 12, 16, 28)
        val norm = (depthMm.coerceIn(250, 4500) - 250) / 4250f
        // Near = warm amber/magenta -> Mid = electric cyan -> Far = deep indigo
        return when {
            norm < 0.35f -> {
                val t = norm / 0.35f
                val r = (255 * (1f - 0.15f * t)).toInt()
                val g = (80 + 140 * t).toInt()
                val b = (180 + 75 * t).toInt()
                Color.argb(175, r, g, b)
            }
            norm < 0.7f -> {
                val t = (norm - 0.35f) / 0.35f
                val r = (216 * (1f - t)).toInt()
                val g = (220 - 40 * t).toInt()
                val b = 255
                Color.argb(160, r, g, b)
            }
            else -> {
                val t = (norm - 0.7f) / 0.3f
                val r = (20 + 30 * t).toInt()
                val g = (180 * (1f - t)).toInt()
                val b = (255 - 120 * t).toInt()
                Color.argb(135, r, g, b)
            }
        }
    }

    companion object {
        private const val UPDATE_INTERVAL_MS = 100L
    }
}
