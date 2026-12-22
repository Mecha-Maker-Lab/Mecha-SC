@file:Suppress("MagicNumber")

package com.mmlab.supercontroller.mika

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import com.mmlab.supercontroller.designsystem.R as DsR
import com.mmlab.supercontroller.designsystem.theme.reducedMotion
import kotlin.math.sin

/** وجه ميكا وحده كهولوغرام في الفقاعة: شفافية وطبقة زرقاء وخطوط مسح، بلا إطار ولا خلفية. */
@SuppressLint("ViewConstructor")
class HoloFaceView(context: Context) : View(context) {
    private val face = BitmapFactory.decodeResource(resources, DsR.drawable.mika_face, BitmapFactory.Options().apply { inSampleSize = 2 })
    private val still = reducedMotion(context)
    private val plain = Paint(Paint.FILTER_BITMAP_FLAG)
    private val layer = Paint()
    private val tint = Paint().apply {
        color = HOLO
        alpha = 46
        blendMode = BlendMode.SRC_ATOP
    }
    private val line = Paint().apply {
        color = Color.BLACK
        alpha = 40
        blendMode = BlendMode.SRC_ATOP
    }
    private val band = Paint().apply { blendMode = BlendMode.SRC_ATOP }
    private val box = Rect()

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        box.set(0, 0, w, h)
        val clear = HOLO and 0x00FFFFFF
        band.shader = LinearGradient(0f, 0f, 0f, h * BAND, intArrayOf(clear, clear or (0x66 shl 24), clear), null, Shader.TileMode.CLAMP)
    }

    override fun onDraw(canvas: Canvas) {
        val t = if (still) 0f else (SystemClock.uptimeMillis() % CYCLE_MS) / CYCLE_MS.toFloat()
        // خفوت بسيط متموّج، وارتعاشة نادرة قصيرة
        layer.alpha = if (still) 235 else (228 + 20 * sin(t * 4 * Math.PI)).toInt() - if (t in 0.61f..0.625f) 70 else 0
        val save = canvas.saveLayer(null, layer)
        canvas.drawBitmap(face, null, box, plain)
        canvas.drawRect(box, tint)
        val gap = LINE_DP * resources.displayMetrics.density
        var y = 0f
        while (y < height) {
            canvas.drawRect(0f, y, width.toFloat(), y + gap * 0.35f, line)
            y += gap
        }
        if (!still) {
            val top = height - t * height * (1 + BAND * 2) + height * BAND
            canvas.save()
            canvas.translate(0f, top - height * BAND)
            canvas.drawRect(0f, 0f, width.toFloat(), height * BAND, band)
            canvas.restore()
        }
        canvas.restoreToCount(save)
        // 12 إطارًا في الثانية تكفي للهولوغرام وتوفر البطارية، ومتى أُخفيت توقفت
        if (!still && isShown) postInvalidateDelayed(FRAME_MS)
    }

    private companion object {
        val HOLO = Color.rgb(95, 211, 255)
        const val BAND = 0.2f
        const val LINE_DP = 3f
        const val CYCLE_MS = 5_000L
        const val FRAME_MS = 80L
    }
}
