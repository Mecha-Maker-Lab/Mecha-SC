package com.mmlab.supercontroller.designsystem.component

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.mmlab.supercontroller.designsystem.theme.OzColors

/**
 * مبنى مختبر Mecha Maker Lab: كتلة هندسية بسقف مائل مقطوع، خطوط ألواح، براغي، ومدخنة.
 * [origin] أسفل يسار المبنى، و[w] عرضه. الدخان يُرسم منفصلًا ليتحرك.
 */
fun DrawScope.drawLab(c: OzColors, origin: Offset, w: Float) {
    val h = w * 0.55f
    val st = Stroke(w * 0.018f)
    val x = origin.x
    val y = origin.y
    drawRect(c.surface, Offset(x, y - h), Size(w, h))
    drawRect(c.ink, Offset(x, y - h), Size(w, h), style = st)
    val roof = Path().apply {
        moveTo(x - w * 0.04f, y - h)
        lineTo(x + w * 0.7f, y - h)
        lineTo(x + w * 0.6f, y - h - w * 0.16f)
        lineTo(x + w * 0.06f, y - h - w * 0.16f)
        close()
    }
    drawPath(roof, c.accent)
    drawPath(roof, c.ink, style = st)
    // المدخنة
    drawRect(c.surface, Offset(x + w * 0.76f, y - h - w * 0.3f), Size(w * 0.1f, w * 0.3f))
    drawRect(c.ink, Offset(x + w * 0.76f, y - h - w * 0.3f), Size(w * 0.1f, w * 0.3f), style = st)
    // خط لوح أفقي وبراغيه
    drawLine(c.ink, Offset(x, y - h * 0.55f), Offset(x + w, y - h * 0.55f), w * 0.01f)
    listOf(0.06f, 0.94f).forEach { fx -> drawCircle(c.ink, w * 0.012f, Offset(x + w * fx, y - h * 0.9f)) }
    // الباب الواسع (ورشة) ونوافذ
    drawRect(c.accent, Offset(x + w * 0.38f, y - h * 0.45f), Size(w * 0.24f, h * 0.45f))
    drawRect(c.ink, Offset(x + w * 0.38f, y - h * 0.45f), Size(w * 0.24f, h * 0.45f), style = st)
    listOf(0.1f, 0.72f).forEach { fx ->
        drawRect(c.accentSoft, Offset(x + w * fx, y - h * 0.85f), Size(w * 0.18f, h * 0.22f))
        drawRect(c.ink, Offset(x + w * fx, y - h * 0.85f), Size(w * 0.18f, h * 0.22f), style = st)
    }
}

/** نقطة خروج الدخان من أعلى المدخنة. */
fun labChimneyTop(origin: Offset, w: Float) = Offset(origin.x + w * 0.81f, origin.y - w * 0.55f - w * 0.3f)
