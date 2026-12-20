package com.mmlab.supercontroller.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.OzColors
import com.mmlab.supercontroller.designsystem.theme.PlexArabic

/**
 * رمز Super Controller: بطاقة فيديو عمودية بإطار حبري، نصفها العلوي باللون المميّز وفيه سهم للأعلى (التالي)
 * والسفلي فيه سهم للأسفل (السابق)، يفصلهما خط لوح، ومفصل محوري ظاهر على الحافة (اللمسة الميكانيكية)،
 * وبرغيان في الزاويتين العلويتين. [progress] < 1 يرسم الإطار تدريجيًا (تتبع الليزر في شاشة البداية).
 */
fun DrawScope.drawAppSymbol(c: OzColors, progress: Float = 1f, panelFill: Color = c.accent) {
    val s = size.minDimension
    val ox = (size.width - s) / 2
    val oy = (size.height - s) / 2
    val stroke = s * 0.06f
    val left = ox + s * 0.26f
    val right = ox + s * 0.74f
    val top = oy + s * 0.08f
    val bottom = oy + s * 0.92f
    val panelY = oy + s * 0.5f
    val frame = Path().apply {
        addRoundRect(androidx.compose.ui.geometry.RoundRect(left, top, right, bottom, CornerRadius(s * 0.07f)))
    }
    if (progress < 1f) {
        val measure = PathMeasure().apply { setPath(frame, false) }
        val partial = Path()
        measure.getSegment(0f, measure.length * progress.coerceIn(0f, 1f), partial, true)
        drawPath(partial, c.ink, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        return
    }
    // الخلفية، ثم اللوح العلوي باللون المميّز
    drawPath(frame, c.surface)
    val upper = Path().apply {
        addRoundRect(
            androidx.compose.ui.geometry.RoundRect(
                left,
                top,
                right,
                panelY,
                topLeftCornerRadius = CornerRadius(s * 0.07f),
                topRightCornerRadius = CornerRadius(s * 0.07f),
            ),
        )
    }
    drawPath(upper, panelFill)
    // السهمان: للأعلى (التالي) وللأسفل (السابق)
    val cx = ox + s * 0.5f
    val arm = s * 0.11f
    drawChevron(c.ink, Offset(cx, oy + s * 0.25f), arm, up = true, width = stroke)
    drawChevron(c.ink, Offset(cx, oy + s * 0.73f), arm, up = false, width = stroke)
    // خط اللوح والإطار
    drawLine(c.ink, Offset(left, panelY), Offset(right, panelY), stroke * 0.7f)
    drawPath(frame, c.ink, style = Stroke(stroke, join = StrokeJoin.Round))
    // المفصل المحوري على الحافة عند خط اللوح
    drawCircle(c.ink, s * 0.06f, Offset(right, panelY))
    drawCircle(c.surface, s * 0.024f, Offset(right, panelY))
    // البرغيان العلويان
    drawCircle(c.ink, s * 0.022f, Offset(left + s * 0.07f, top + s * 0.07f))
    drawCircle(c.ink, s * 0.022f, Offset(right - s * 0.07f, top + s * 0.07f))
}

/** سهم بزاوية قائمة لرمز التطبيق. */
private fun DrawScope.drawChevron(color: Color, center: Offset, arm: Float, up: Boolean, width: Float) {
    val dy = if (up) arm * 0.5f else -arm * 0.5f
    val path = Path().apply {
        moveTo(center.x - arm, center.y + dy)
        lineTo(center.x, center.y - dy)
        lineTo(center.x + arm, center.y + dy)
    }
    drawPath(path, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** رمز التطبيق كمكوّن. */
@Composable
fun AppSymbol(modifier: Modifier = Modifier, progress: Float = 1f) {
    val c = Oz.colors
    Canvas(modifier) { drawAppSymbol(c, progress) }
}

/**
 * توقيع "by MMLab": كلمة by ثم الشعار النصي الصغير، بالإنجليزية في كل اللغات.
 * الشعار النصي مرسوم بحروف Plex عريضة مع برغي يحل محل النقطة ومفصل صغير بين MM و Lab.
 * (مستودع الهوية المركزي ما زال فارغًا؛ هذا التطبيق المؤقت نفسه المستخدم في OzCar.)
 */
@Composable
fun ByMmLab(modifier: Modifier = Modifier) {
    val c = Oz.colors
    Row(
        modifier.clearAndSetSemantics { contentDescription = "by MMLab" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("by ", color = c.inkMuted, fontFamily = PlexArabic, fontSize = 14.sp)
        Text("MM", color = c.ink, fontFamily = PlexArabic, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Canvas(Modifier.padding(horizontal = 1.dp).size(8.dp)) {
            drawCircle(c.ink, size.minDimension / 2)
            drawCircle(c.background, size.minDimension / 5)
        }
        Text("Lab", color = c.ink, fontFamily = PlexArabic, fontWeight = FontWeight.Bold, fontSize = 18.sp)
    }
}
