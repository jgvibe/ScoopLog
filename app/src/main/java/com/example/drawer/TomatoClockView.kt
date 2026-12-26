package com.example.drawer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import kotlin.math.min

class TomatoClockView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {
    private val tomatoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFE35D4A")
        style = Paint.Style.FILL
    }
    private val tomatoShade = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#33FFFFFF")
        style = Paint.Style.FILL
    }
    private val stemPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF3F7A45")
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val leafPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF4C8C52")
        style = Paint.Style.FILL
    }
    private val ringTrack = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#33FFFFFF")
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFFFF4E8")
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFFFF8F2")
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    }
    private val phasePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E6FFF8F2")
        textAlign = Paint.Align.CENTER
    }
    private val tomatoBounds = RectF()
    private val ringBounds = RectF()
    private val leaf = Path()

    var clockText: String = "25:00"
        set(value) {
            field = value
            invalidate()
        }

    var phaseText: String = "Focus"
        set(value) {
            field = value
            invalidate()
        }

    var progress: Float = 1f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }

    var ended: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        val size = min(width, height).toFloat()
        val cx = width / 2f
        val cy = height / 2f + size * 0.03f
        val radius = size * 0.34f
        stemPaint.strokeWidth = size * 0.018f
        ringTrack.strokeWidth = size * 0.018f
        ringPaint.strokeWidth = size * 0.018f
        timePaint.textSize = size * 0.13f
        phasePaint.textSize = size * 0.045f

        tomatoPaint.color = if (ended) Color.parseColor("#FFE0A24A") else Color.parseColor("#FFE35D4A")
        tomatoBounds.set(cx - radius, cy - radius * 0.92f, cx + radius, cy + radius * 1.02f)
        canvas.drawOval(tomatoBounds, tomatoPaint)
        canvas.drawOval(
            cx - radius * 0.42f,
            cy - radius * 0.55f,
            cx - radius * 0.08f,
            cy - radius * 0.18f,
            tomatoShade
        )

        val stemTop = tomatoBounds.top - size * 0.07f
        canvas.drawLine(cx, tomatoBounds.top + size * 0.01f, cx, stemTop, stemPaint)
        leaf.reset()
        leaf.moveTo(cx, stemTop + size * 0.03f)
        leaf.cubicTo(
            cx + size * 0.08f,
            stemTop - size * 0.01f,
            cx + size * 0.13f,
            stemTop + size * 0.04f,
            cx + size * 0.07f,
            stemTop + size * 0.08f
        )
        leaf.cubicTo(
            cx + size * 0.04f,
            stemTop + size * 0.05f,
            cx + size * 0.02f,
            stemTop + size * 0.04f,
            cx,
            stemTop + size * 0.03f
        )
        canvas.drawPath(leaf, leafPaint)

        ringBounds.set(
            cx - radius * 1.18f,
            cy - radius * 1.18f,
            cx + radius * 1.18f,
            cy + radius * 1.18f
        )
        canvas.drawArc(ringBounds, -90f, 360f, false, ringTrack)
        canvas.drawArc(ringBounds, -90f, 360f * progress, false, ringPaint)

        val timeY = cy - (timePaint.descent() + timePaint.ascent()) / 2f
        canvas.drawText(clockText, cx, timeY, timePaint)
        canvas.drawText(phaseText, cx, timeY + size * 0.09f, phasePaint)
    }
}
