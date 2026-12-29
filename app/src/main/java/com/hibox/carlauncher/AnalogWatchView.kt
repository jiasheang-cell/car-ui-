package com.hibox.carlauncher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class AnalogWatchView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val bezelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#64748B")
        style = Paint.Style.STROKE
        strokeWidth = 6f
    }
    private val dialBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#111622")
        style = Paint.Style.FILL
    }
    private val tickMajorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E2E8F0")
        strokeWidth = 4f
        strokeCap = Paint.Cap.ROUND
    }
    private val tickMinorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#64748B")
        strokeWidth = 2f
        strokeCap = Paint.Cap.ROUND
    }
    private val hourHandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        strokeWidth = 7f
        strokeCap = Paint.Cap.ROUND
    }
    private val minHandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CBD5E1")
        strokeWidth = 5f
        strokeCap = Paint.Cap.ROUND
    }
    private val secHandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#38BDF8")
        strokeWidth = 2.5f
        strokeCap = Paint.Cap.ROUND
    }
    private val centerDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F59E0B")
        style = Paint.Style.FILL
    }

    private val ticker = object : Runnable {
        override fun run() {
            invalidate()
            postDelayed(this, 1000L)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        post(ticker)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        removeCallbacks(ticker)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val r = min(cx, cy) - 8f
        if (r <= 10f) return

        canvas.drawCircle(cx, cy, r, dialBgPaint)
        canvas.drawCircle(cx, cy, r, bezelPaint)

        for (i in 0 until 60) {
            val angle = Math.toRadians((i * 6 - 90).toDouble())
            val isMajor = i % 5 == 0
            val inner = if (isMajor) r * 0.80f else r * 0.88f
            val outer = r * 0.94f
            canvas.drawLine(
                cx + (inner * cos(angle)).toFloat(),
                cy + (inner * sin(angle)).toFloat(),
                cx + (outer * cos(angle)).toFloat(),
                cy + (outer * sin(angle)).toFloat(),
                if (isMajor) tickMajorPaint else tickMinorPaint
            )
        }

        val cal = Calendar.getInstance()
        val sec = cal.get(Calendar.SECOND)
        val minute = cal.get(Calendar.MINUTE) + sec / 60f
        val hour = (cal.get(Calendar.HOUR) % 12) + minute / 60f

        val hourAngle = Math.toRadians((hour * 30 - 90).toDouble())
        val minAngle = Math.toRadians((minute * 6 - 90).toDouble())
        val secAngle = Math.toRadians((sec * 6 - 90).toDouble())

        canvas.drawLine(
            cx, cy,
            cx + (r * 0.50f * cos(hourAngle)).toFloat(),
            cy + (r * 0.50f * sin(hourAngle)).toFloat(),
            hourHandPaint
        )
        canvas.drawLine(
            cx, cy,
            cx + (r * 0.72f * cos(minAngle)).toFloat(),
            cy + (r * 0.72f * sin(minAngle)).toFloat(),
            minHandPaint
        )
        canvas.drawLine(
            cx, cy,
            cx + (r * 0.80f * cos(secAngle)).toFloat(),
            cy + (r * 0.80f * sin(secAngle)).toFloat(),
            secHandPaint
        )
        canvas.drawCircle(cx, cy, 6f, centerDotPaint)
    }
}
