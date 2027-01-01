package com.example.localpilot

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.hypot

/** Puts the bubble and its small message card on top of other apps. */
class OverlayWindows(
    private val context: Context,
    private val onTap: () -> Unit,
    private val onLongPress: () -> Unit
) {
    private val windows = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val density = context.resources.displayMetrics.density
    private val bubbleSize = dp(88)

    val bubble = BubbleView(context)
    private val bubbleParams = params(bubbleSize, bubbleSize).apply {
        gravity = Gravity.TOP or Gravity.START
        x = context.resources.displayMetrics.widthPixels - bubbleSize
        y = context.resources.displayMetrics.heightPixels / 3
    }
    private var card: View? = null
    private var shown = false

    init {
        handleTouches()
    }

    fun show() {
        if (shown) return
        shown = true
        windows.addView(bubble, bubbleParams)
    }

    fun hide() {
        hideCard()
        if (!shown) return
        shown = false
        windows.removeViewImmediate(bubble)
    }

    /** A short message near the bottom of the screen, with optional buttons. */
    fun showCard(text: String, buttons: List<Pair<String, () -> Unit>> = emptyList()) {
        hideCard()
        if (!shown) return

        val view = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(14))
            background = rounded(SURFACE, 22)
            addView(label(text, Color.WHITE, 16f))
            if (buttons.isNotEmpty()) addView(buttonRow(buttons))
        }
        val widest = context.resources.displayMetrics.widthPixels - dp(32)
        windows.addView(
            view,
            params(minOf(widest, dp(400)), WindowManager.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                y = dp(56)
            }
        )
        card = view
    }

    fun hideCard() {
        card?.let { windows.removeViewImmediate(it) }
        card = null
    }

    private fun buttonRow(buttons: List<Pair<String, () -> Unit>>) = LinearLayout(context).apply {
        setPadding(0, dp(14), 0, 0)
        buttons.forEachIndexed { index, (name, onClick) ->
            val isMain = index == 0
            val button = label(name, if (isMain) ON_ACCENT else Color.WHITE, 15f).apply {
                gravity = Gravity.CENTER
                minHeight = dp(48)
                background = rounded(if (isMain) ACCENT else SURFACE_HIGH, 24)
                setOnClickListener { onClick() }
            }
            addView(
                button,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (index > 0) marginStart = dp(10)
                }
            )
        }
    }

    private fun label(value: String, color: Int, size: Float) = TextView(context).apply {
        text = value
        textSize = size
        setTextColor(color)
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    @SuppressLint("ClickableViewAccessibility") // performClick is called from onSingleTapUp
    private fun handleTouches() {
        bubble.setOnClickListener { onTap() }

        val gestures = GestureDetector(
            context,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onSingleTapUp(e: MotionEvent): Boolean = bubble.performClick()
                override fun onLongPress(e: MotionEvent) = onLongPress.invoke()
            }
        )
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var dragging = false

        bubble.setOnTouchListener { _, event ->
            gestures.onTouchEvent(event)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = bubbleParams.x
                    startY = bubbleParams.y
                    dragging = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (hypot(dx, dy) > dp(8)) dragging = true
                    if (dragging) moveTo(startX + dx.toInt(), startY + dy.toInt())
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (dragging) snapToEdge()
            }
            true
        }
    }

    private fun snapToEdge() {
        val right = context.resources.displayMetrics.widthPixels - bubbleSize
        val nearLeft = abs(bubbleParams.x) < abs(right - bubbleParams.x)
        moveTo(if (nearLeft) 0 else right, bubbleParams.y)
    }

    private fun moveTo(x: Int, y: Int) {
        if (!shown) return
        val screen = context.resources.displayMetrics
        bubbleParams.x = x.coerceIn(0, maxOf(0, screen.widthPixels - bubbleSize))
        bubbleParams.y = y.coerceIn(0, maxOf(0, screen.heightPixels - bubbleSize))
        windows.updateViewLayout(bubble, bubbleParams)
    }

    @Suppress("DEPRECATION") // TYPE_PHONE is the overlay type before Android 8
    private fun params(width: Int, height: Int) = WindowManager.LayoutParams(
        width,
        height,
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_PHONE
        },
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
        PixelFormat.TRANSLUCENT
    )

    private fun dp(value: Int) = (value * density).toInt()

    private companion object {
        val SURFACE = Color.rgb(0x15, 0x1B, 0x26)
        val SURFACE_HIGH = Color.rgb(0x2A, 0x35, 0x46)
        val ACCENT = Color.rgb(0x6F, 0xE0, 0xF5)
        val ON_ACCENT = Color.rgb(0x04, 0x22, 0x2A)
    }
}
