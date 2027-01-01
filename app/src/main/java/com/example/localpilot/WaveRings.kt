package com.example.localpilot

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Rings around the icon that ripple with your voice. Used in the app and in the floating bubble. */
class WaveRings(color: Int) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        this.color = color
    }
    private val path = Path()

    /**
     * @param inner radius of the icon, @param outer furthest the rings may reach
     * @param level how loud the voice is, from 0 to 1
     */
    fun draw(canvas: Canvas, cx: Float, cy: Float, inner: Float, outer: Float, seconds: Float, level: Float) {
        val room = outer - inner
        paint.strokeWidth = inner * 0.06f

        for (ring in 0 until RINGS) {
            val spread = (ring + 1f) / RINGS
            val breathing = 0.04f * sin(seconds * 2f - ring)
            val radius = inner + room * (spread * (0.45f + 0.35f * level) + breathing)
            val ripple = room * (0.02f + 0.14f * level) * spread
            val lobes = 5 + ring
            val turn = seconds * (1.4f + 0.5f * ring) * if (ring % 2 == 0) 1 else -1

            path.rewind()
            for (step in 0..STEPS) {
                val angle = (2 * PI * step / STEPS).toFloat()
                val r = radius + ripple * sin(lobes * angle + turn)
                val x = cx + r * cos(angle)
                val y = cy + r * sin(angle)
                if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()

            paint.alpha = (255 * (0.9f - 0.28f * ring) * (0.55f + 0.45f * level)).toInt()
            canvas.drawPath(path, paint)
        }
    }

    private companion object {
        const val RINGS = 3
        const val STEPS = 90
    }
}
