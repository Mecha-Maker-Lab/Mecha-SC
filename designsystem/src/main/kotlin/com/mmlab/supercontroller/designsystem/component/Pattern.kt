package com.mmlab.supercontroller.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import com.mmlab.supercontroller.designsystem.theme.Oz

/**
 * خلفية النمط الثابتة: خطوط ألواح ميكانيكية ومفاصل وبراغي ممزوجة برمز التطبيق، بشفافية 6%.
 * تُستخدم فقط في: شاشة البداية المتحركة، شاشة ترحيب Oz، الشاشة الرئيسية، وإطارات المتجر.
 * لا شبكات ولا ورق رسم بياني: الوحدات موزعة بإزاحات غير منتظمة.
 */
@Composable
fun PatternBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val c = Oz.colors
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val unit = 120.dp.toPx()
            val color = c.ink.copy(alpha = PATTERN_ALPHA)
            val line = 1.5.dp.toPx()
            var row = 0
            var y = -unit / 3
            while (y < size.height + unit) {
                var x = if (row % 2 == 0) -unit / 4 else unit / 5
                var i = row
                while (x < size.width + unit) {
                    translate(x, y) {
                        when (i % 3) {
                            0 -> {
                                drawLine(color, Offset(0f, unit * 0.2f), Offset(unit * 0.55f, unit * 0.2f), line)
                                drawLine(color, Offset(unit * 0.55f, unit * 0.2f), Offset(unit * 0.7f, unit * 0.35f), line)
                                drawCircle(color, line * 1.6f, Offset(unit * 0.08f, unit * 0.32f))
                                drawCircle(color, line * 1.6f, Offset(unit * 0.47f, unit * 0.32f))
                            }

                            1 -> {
                                drawCircle(color, unit * 0.09f, Offset(unit * 0.3f, unit * 0.5f), style = Stroke(line))
                                drawCircle(color, unit * 0.03f, Offset(unit * 0.3f, unit * 0.5f))
                                drawLine(color, Offset(unit * 0.3f, unit * 0.5f), Offset(unit * 0.62f, unit * 0.36f), line * 2)
                                drawCircle(color, unit * 0.05f, Offset(unit * 0.62f, unit * 0.36f), style = Stroke(line))
                            }

                            else -> translate(unit * 0.25f, unit * 0.25f) {
                                drawAppSymbolOutline(color, unit * 0.4f, line)
                            }
                        }
                    }
                    x += unit
                    i++
                }
                y += unit * 0.8f
                row++
            }
        }
        content()
    }
}

/** رمز التطبيق مبسّطًا كخطوط فقط للنمط: بطاقة عمودية وسهم وخط لوح. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawAppSymbolOutline(color: androidx.compose.ui.graphics.Color, s: Float, line: Float) {
    val w = s * 0.56f
    drawRoundRect(color, Offset.Zero, androidx.compose.ui.geometry.Size(w, s), androidx.compose.ui.geometry.CornerRadius(s * 0.08f), style = Stroke(line))
    drawLine(color, Offset(0f, s * 0.5f), Offset(w, s * 0.5f), line)
    drawLine(color, Offset(w * 0.3f, s * 0.3f), Offset(w * 0.5f, s * 0.2f), line)
    drawLine(color, Offset(w * 0.5f, s * 0.2f), Offset(w * 0.7f, s * 0.3f), line)
    drawCircle(color, line * 2, Offset(w, s * 0.5f))
}

private const val PATTERN_ALPHA = 0.06f
