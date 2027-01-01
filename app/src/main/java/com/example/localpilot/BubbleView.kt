package com.example.localpilot

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.view.View
import androidx.core.content.ContextCompat

/** The floating icon shown over other apps. */
class BubbleView(context: Context) : View(context) {

    private val density = resources.displayMetrics.density
    private val avatar = ContextCompat.getDrawable(context, R.drawable.assistant_avatar)
    private val rings = WaveRings(Color.rgb(0x1F, 0xB6, 0xD6))
    private val badge = Paint(Paint.ANTI_ALIAS_FLAG)

    private var smoothLevel = 0f

    /** Latest microphone level, 0 to 1. */
    var level = 0f

    var listening = false
        set(value) {
            field = value
            if (!value) level = 0f
            contentDescription = if (value) {
                "LocalPilot is listening. Tap to pause."
            } else {
                "LocalPilot is paused. Tap to listen."
            }
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val outer = minOf(cx, cy)
        val inner = outer * 0.58f

        if (listening) {
            smoothLevel += (level - smoothLevel) * 0.3f
            val seconds = (SystemClock.uptimeMillis() % 3_600_000L) / 1000f
            rings.draw(canvas, cx, cy, inner, outer, seconds, smoothLevel)
        }

        avatar?.apply {
            alpha = if (listening) 255 else 150
            setBounds(
                (cx - inner).toInt(), (cy - inner).toInt(), (cx + inner).toInt(), (cy + inner).toInt()
            )
            draw(canvas)
        }

        if (listening) {
            postInvalidateDelayed(33) // about 30 frames a second, to save battery
        } else {
            drawPauseBadge(canvas, cx + inner * 0.7f, cy + inner * 0.7f)
        }
    }

    private fun drawPauseBadge(canvas: Canvas, x: Float, y: Float) {
        badge.color = Color.rgb(0x15, 0x1B, 0x26)
        canvas.drawCircle(x, y, 9 * density, badge)
        badge.color = Color.WHITE
        canvas.drawRect(x - 3.5f * density, y - 4 * density, x - 1 * density, y + 4 * density, badge)
        canvas.drawRect(x + 1 * density, y - 4 * density, x + 3.5f * density, y + 4 * density, badge)
    }
}
