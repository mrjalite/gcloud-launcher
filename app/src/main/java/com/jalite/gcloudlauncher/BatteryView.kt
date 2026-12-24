package com.jalite.gcloudlauncher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View

// v1.6 header battery: horizontal (landscape) battery outline with the cap
// on the right, drawn programmatically. Fill is proportional to charge —
// it fills as the device charges and depletes as it drains — colored
// green (>50%), yellow (20–50%), red (<20%). A bolt + gentle pulsing fill
// shows while charging.
class BatteryView(context: Context) : View(context) {

    private var level: Int = -1 // 0..100, -1 = unknown
    private var charging: Boolean = false
    private var pulseOn: Boolean = true
    private var pulsing: Boolean = false

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun setLevel(pct: Int, isCharging: Boolean) {
        level = pct.coerceIn(-1, 100)
        charging = isCharging
        if (charging && !pulsing) {
            pulsing = true
            postPulse()
        } else if (!charging) {
            pulsing = false
        }
        invalidate()
    }

    private fun postPulse() {
        postDelayed({
            if (!charging || !isAttachedToWindow) { pulsing = false; return@postDelayed }
            pulseOn = !pulseOn
            invalidate()
            postPulse()
        }, 650)
    }

    override fun onDetachedFromWindow() {
        pulsing = false
        super.onDetachedFromWindow()
    }

    private fun fillColor(): Int = when {
        level < 0 -> 0xFF9E9E9E.toInt()
        level > 50 -> 0xFF52B043.toInt()   // green
        level >= 20 -> 0xFFFFC400.toInt()  // yellow
        else -> 0xFFE81123.toInt()         // red
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0 || h <= 0) return
        val capW = w * 0.09f
        val bodyW = w - capW - 1f
        val radius = h * 0.28f
        val stroke = (h * 0.11f).coerceAtLeast(1.5f)

        // Cap (nub) on the right
        paint.style = Paint.Style.FILL
        paint.color = 0xFFCCCCCC.toInt()
        canvas.drawRoundRect(
            RectF(bodyW + 1f, h * 0.30f, w, h * 0.70f),
            radius * 0.5f, radius * 0.5f, paint)

        // Outline
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = stroke
        paint.color = 0xFFCCCCCC.toInt()
        canvas.drawRoundRect(
            RectF(stroke / 2, stroke / 2, bodyW - stroke / 2, h - stroke / 2),
            radius, radius, paint)

        // Fill proportional to charge
        if (level > 0) {
            val inset = stroke + h * 0.07f
            val innerW = bodyW - inset * 2
            val fillW = (innerW * level / 100f).coerceAtLeast(h * 0.18f)
            paint.style = Paint.Style.FILL
            paint.color = fillColor()
            // Gentle pulse while charging
            paint.alpha = if (charging && !pulseOn) 140 else 255
            canvas.drawRoundRect(
                RectF(inset, inset, inset + fillW, h - inset),
                radius * 0.6f, radius * 0.6f, paint)
            paint.alpha = 255
        }

        // Charging bolt centered on the battery body
        if (charging) {
            val cx = bodyW / 2f
            val bolt = Path().apply {
                moveTo(cx + w * 0.05f, h * 0.08f)
                lineTo(cx - w * 0.09f, h * 0.56f)
                lineTo(cx - w * 0.005f, h * 0.56f)
                lineTo(cx - w * 0.05f, h * 0.92f)
                lineTo(cx + w * 0.09f, h * 0.44f)
                lineTo(cx + w * 0.005f, h * 0.44f)
                close()
            }
            paint.style = Paint.Style.FILL
            paint.color = Color.WHITE
            canvas.drawPath(bolt, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = (h * 0.05f).coerceAtLeast(1f)
            paint.color = 0xFF333333.toInt()
            canvas.drawPath(bolt, paint)
        }
    }
}
