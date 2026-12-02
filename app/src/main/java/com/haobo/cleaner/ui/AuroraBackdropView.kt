package com.haobo.cleaner.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View

/** 极光背景：给液态玻璃提供可折射的丰富底色。 */
class AuroraBackdropView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val blobPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var dark = false
    private val blobs = ArrayList<Blob>()

    private data class Blob(val cx: Float, val cy: Float, val radius: Float, val color: Int)

    fun setDarkMode(value: Boolean) {
        if (dark == value) return
        dark = value
        rebuild(width, height)
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuild(w, h)
    }

    private fun rebuild(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        val top = if (dark) Color.parseColor("#0A1020") else Color.parseColor("#F3F7FF")
        val bottom = if (dark) Color.parseColor("#141B2C") else Color.parseColor("#E4EBF8")
        basePaint.shader = LinearGradient(
            0f, 0f, w * 0.35f, h.toFloat(),
            top, bottom, Shader.TileMode.CLAMP,
        )
        blobs.clear()
        val unit = w.coerceAtLeast(h).toFloat()
        if (dark) {
            blobs += Blob(w * 0.08f, h * 0.08f, unit * 0.72f, Color.parseColor("#661E4FBF"))
            blobs += Blob(w * 1.02f, h * 0.24f, unit * 0.66f, Color.parseColor("#5C4B3A9E"))
            blobs += Blob(w * 0.92f, h * 0.88f, unit * 0.70f, Color.parseColor("#4D0E6E8C"))
            blobs += Blob(w * -0.02f, h * 0.78f, unit * 0.62f, Color.parseColor("#477A2E5A"))
        } else {
            blobs += Blob(w * 0.02f, h * 0.03f, unit * 0.78f, Color.parseColor("#8C4C8DFF"))
            blobs += Blob(w * 1.04f, h * 0.20f, unit * 0.70f, Color.parseColor("#758B7CFF"))
            blobs += Blob(w * 0.98f, h * 0.92f, unit * 0.72f, Color.parseColor("#665BE0FF"))
            blobs += Blob(w * -0.04f, h * 0.72f, unit * 0.66f, Color.parseColor("#5CFF9BD2"))
            blobs += Blob(w * 0.26f, h * 0.16f, unit * 0.15f, Color.parseColor("#704C8DFF"))
            blobs += Blob(w * 0.80f, h * 0.40f, unit * 0.12f, Color.parseColor("#66FF9BD2"))
            blobs += Blob(w * 0.36f, h * 0.63f, unit * 0.17f, Color.parseColor("#555BE0FF"))
            blobs += Blob(w * 0.66f, h * 0.82f, unit * 0.13f, Color.parseColor("#668B7CFF"))
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), basePaint)
        for (b in blobs) {
            blobPaint.shader = RadialGradient(
                b.cx, b.cy, b.radius,
                intArrayOf(b.color, b.color and 0x00FFFFFF),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(b.cx, b.cy, b.radius, blobPaint)
        }
        blobPaint.shader = null
    }
}
