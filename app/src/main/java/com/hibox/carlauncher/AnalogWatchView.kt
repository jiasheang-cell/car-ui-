package com.hibox.carlauncher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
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

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#AA000000")
        style = Paint.Style.FILL
    }
    private val outerBezelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val innerBezelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val dialFacePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val glassSheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val tickMajorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E5E7EB")
        strokeWidth = 3.5f
        strokeCap = Paint.Cap.ROUND
    }
    private val tickMinorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#6B7280")
        strokeWidth = 1.8f
        strokeCap = Paint.Cap.ROUND
    }
    private val romanPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#D1D5DB")
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val hourHandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F9FAFB")
        strokeWidth = 7f
        strokeCap = Paint.Cap.ROUND
    }
    private val minHandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#D1D5DB")
        strokeWidth = 4.5f
        strokeCap = Paint.Cap.ROUND
    }
    private val secHandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F59E0B")
        strokeWidth = 2.2f
        strokeCap = Paint.Cap.ROUND
    }
    private val centerCapPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E5E7EB")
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

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val cx = w / 2f
        val cy = h / 2f
        val r = min(cx, cy) - 6f
        if (r <= 10f) return

        // 3D Chrome outer bezel gradient (top-left bright silver to bottom-right dark steel)
        outerBezelPaint.shader = LinearGradient(
            cx - r, cy - r, cx + r, cy + r,
            intArrayOf(
                Color.parseColor("#E5E7EB"),
                Color.parseColor("#6B7280"),
                Color.parseColor("#1F2937"),
                Color.parseColor("#9CA3AF")
            ),
            floatArrayOf(0f, 0.35f, 0.72f, 1f),
            Shader.TileMode.CLAMP
        )

        // Recessed inner ring
        innerBezelPaint.shader = LinearGradient(
            cx - r, cy - r, cx + r, cy + r,
            Color.parseColor("#111318"),
            Color.parseColor("#4B5563"),
            Shader.TileMode.CLAMP
        )

        // Luxury sunburst dark metallic dial
        dialFacePaint.shader = RadialGradient(
            cx, cy - r * 0.15f, r * 0.9f,
            Color.parseColor("#2B303A"),
            Color.parseColor("#090A0D"),
            Shader.TileMode.CLAMP
        )

        // Curved glass dome highlight on upper half
        glassSheenPaint.shader = LinearGradient(
            cx, cy - r * 0.85f, cx, cy + r * 0.1f,
            Color.parseColor("#38FFFFFF"),
            Color.parseColor("#00FFFFFF"),
            Shader.TileMode.CLAMP
        )

        romanPaint.textSize = r * 0.20f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val r = min(cx, cy) - 6f
        if (r <= 10f) return

        // Drop shadow
        canvas.drawCircle(cx, cy + 4f, r, shadowPaint)
        // Outer chrome bezel
        canvas.drawCircle(cx, cy, r, outerBezelPaint)
        // Inner recessed bezel
        canvas.drawCircle(cx, cy, r * 0.89f, innerBezelPaint)
        // Dark metallic dial face
        canvas.drawCircle(cx, cy, r * 0.85f, dialFacePaint)

        // Tick marks
        for (i in 0 until 60) {
            val angle = Math.toRadians((i * 6 - 90).toDouble())
            val isMajor = i % 5 == 0
            val inner = if (isMajor) r * 0.73f else r * 0.78f
            val outer = r * 0.83f
            canvas.drawLine(
                cx + (inner * cos(angle)).toFloat(),
                cy + (inner * sin(angle)).toFloat(),
                cx + (outer * cos(angle)).toFloat(),
                cy + (outer * sin(angle)).toFloat(),
                if (isMajor) tickMajorPaint else tickMinorPaint
            )
        }

        // Roman numerals XII, III, VI, IX
        val textOffset = (romanPaint.descent() + romanPaint.ascent()) / 2f
        canvas.drawText("XII", cx, cy - r * 0.54f - textOffset, romanPaint)
        canvas.drawText("III", cx + r * 0.56f, cy - textOffset, romanPaint)
        canvas.drawText("VI", cx, cy + r * 0.58f - textOffset, romanPaint)
        canvas.drawText("IX", cx - r * 0.56f, cy - textOffset, romanPaint)

        val cal = Calendar.getInstance()
        val sec = cal.get(Calendar.SECOND)
        val minute = cal.get(Calendar.MINUTE) + sec / 60f
        val hour = (cal.get(Calendar.HOUR) % 12) + minute / 60f

        val hourAngle = Math.toRadians((hour * 30 - 90).toDouble())
        val minAngle = Math.toRadians((minute * 6 - 90).toDouble())
        val secAngle = Math.toRadians((sec * 6 - 90).toDouble())

        canvas.drawLine(
            cx, cy,
            cx + (r * 0.44f * cos(hourAngle)).toFloat(),
            cy + (r * 0.44f * sin(hourAngle)).toFloat(),
            hourHandPaint
        )
        canvas.drawLine(
            cx, cy,
            cx + (r * 0.65f * cos(minAngle)).toFloat(),
            cy + (r * 0.65f * sin(minAngle)).toFloat(),
            minHandPaint
        )
        canvas.drawLine(
            cx, cy,
            cx + (r * 0.72f * cos(secAngle)).toFloat(),
            cy + (r * 0.72f * sin(secAngle)).toFloat(),
            secHandPaint
        )

        canvas.drawCircle(cx, cy, 6f, centerCapPaint)
        // Upper glass reflection dome
        canvas.drawCircle(cx, cy - r * 0.12f, r * 0.74f, glassSheenPaint)
    }
}
