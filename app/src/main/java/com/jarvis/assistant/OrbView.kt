package com.jarvis.assistant

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.view.View
import kotlin.math.sin

/** Floating reactor. mode: 0 ready, 1 listening, 2 speaking, 3 thinking. */
class OrbView(context: Context) : View(context) {
    var mode = 0
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val oval = RectF()
    private var glow: Shader? = null
    private var r = 1f

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        r = minOf(w, h) * 0.3f
        glow = RadialGradient(0f, 0f, r * 1.5f, intArrayOf(Color.WHITE, Color.parseColor("#CC35C8FF"), Color.parseColor("#330A6FB0"), Color.TRANSPARENT),
            floatArrayOf(0f, 0.25f, 0.6f, 1f), Shader.TileMode.CLAMP)
    }

    override fun onDraw(canvas: Canvas) {
        val s = SystemClock.uptimeMillis() / 1000f
        val speed = if (mode == 0) 1f else if (mode == 3) 4f else 2.2f
        val beat = if (mode == 0) 0.03f * sin(s * 1.6f) else 0.09f * sin(s * if (mode == 2) 11f else 6f)
        canvas.translate(width / 2f + r * 0.05f * sin(s * 0.7f), height * 0.46f + r * 0.12f * sin(s * 1.1f))
        canvas.scale(1f + beat, 1f + beat)
        paint.style = Paint.Style.FILL
        paint.shader = glow
        canvas.drawCircle(0f, 0f, r * 1.5f, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.color = Color.parseColor(if (mode == 1) "#F5C76A" else "#7FE3FF")
        for (i in 0..3) {
            val size = r * (0.42f + i * 0.2f)
            oval.set(-size, -size, size, size)
            paint.strokeWidth = r * if (i % 2 == 0) 0.035f else 0.012f
            val turn = s * speed * (if (i % 2 == 0) 40f else -25f) + i * 70f
            for (arc in 0..2) canvas.drawArc(oval, turn + arc * 120f, 70f + i * 8f, false, paint)
        }
        postInvalidateOnAnimation()
    }
}
