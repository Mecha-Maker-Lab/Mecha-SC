package com.mmlab.supercontroller.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.OzColors

/** تعابير Oz كما في ورقة النموذج: تلويح، بحث، حيرة، فرح، إشارة، شرح. */
enum class OzMood { WAVING, SEARCHING, CONFUSED, HAPPY, POINTING, EXPLAINING }

/** إطار رسم Oz الثابت (200×240) حتى تبقى نسبه واحدة في كل وضعية. */
object OzFrame {
    const val WIDTH = 200f
    const val HEIGHT = 240f

    /** مركزا العينين داخل الإطار (لخطوط الليزر في شاشة البداية). */
    val leftEye = Offset(82f, 66f)
    val rightEye = Offset(118f, 66f)
}

/**
 * Oz، روبوت MMLab: صغير، رأس على شكل لوحة مبرشمة بخطوط ألواح، مفاصل ظاهرة في الكتفين والمرفقين والركبتين،
 * وجه ميكانيكي بشاشة عينين. مسطّح هندسي بلا تدرجات ولا ظلال ولا تروس.
 * في Super Controller يحمل جهاز تحكم صغيرًا بزرّي التالي والسابق (أداة عالم التطبيق: أزرار الوسائط في السيارة).
 * @param wave زاوية إضافية لذراع التلويح/الإشارة (للحركة).
 */
@Composable
fun OzRobot(mood: OzMood, modifier: Modifier = Modifier, description: String? = null, mirror: Boolean = false, wave: Float = 0f) {
    val c = Oz.colors
    Canvas(modifier.semantics { if (description != null) contentDescription = description }) {
        val k = minOf(size.width / OzFrame.WIDTH, size.height / OzFrame.HEIGHT)
        withTransform({
            translate((size.width - OzFrame.WIDTH * k) / 2, (size.height - OzFrame.HEIGHT * k) / 2)
            scale(k, k, Offset.Zero)
            if (mirror) scale(-1f, 1f, Offset(OzFrame.WIDTH / 2, OzFrame.HEIGHT / 2))
        }) { drawOz(mood, c, wave) }
    }
}

/** يرسم Oz داخل إطاره (200×240). */
fun DrawScope.drawOz(mood: OzMood, c: OzColors, wave: Float = 0f) {
    val ink = c.ink
    val body = c.surface
    val acc = c.accent
    val st = Stroke(3f, cap = StrokeCap.Round)

    // الساقان بمفصلي الركبتين والقدمان
    listOf(80f, 106f).forEach { x ->
        drawRect(body, Offset(x, 186f), Size(14f, 30f))
        drawRect(ink, Offset(x, 186f), Size(14f, 30f), style = st)
        drawCircle(ink, 3f, Offset(x + 7f, 200f))
        drawRoundRect(ink, Offset(x - 5f, 214f), Size(24f, 10f), CornerRadius(4f))
    }

    // الذراع المتحركة حسب التعبير، بمفصل مرفق في المنتصف
    val shoulder = Offset(142f, 124f)
    val hand = when (mood) {
        OzMood.WAVING -> Offset(176f, 80f - wave)
        OzMood.POINTING -> Offset(194f, 108f - wave * 0.3f)
        OzMood.HAPPY -> Offset(172f, 72f)
        OzMood.CONFUSED -> Offset(152f, 48f)
        OzMood.SEARCHING -> Offset(150f, 60f)
        OzMood.EXPLAINING -> Offset(178f, 120f)
    }
    val elbow = Offset((shoulder.x + hand.x) / 2 + 6f, (shoulder.y + hand.y) / 2 + 6f)
    drawArm(shoulder, elbow, hand, c)
    if (mood == OzMood.POINTING) drawLine(ink, hand, hand + Offset(11f, -2f), 4f, StrokeCap.Round)
    if (mood == OzMood.EXPLAINING) {
        drawRoundRect(acc, Offset(168f, 92f), Size(26f, 18f), CornerRadius(4f))
        drawRoundRect(ink, Offset(168f, 92f), Size(26f, 18f), CornerRadius(4f), style = Stroke(2f))
        drawLine(ink, Offset(173f, 99f), Offset(189f, 99f), 2f)
        drawLine(ink, Offset(173f, 104f), Offset(184f, 104f), 2f)
    }

    // الجسم: لوح بخطوط ألواح وبرغيين ونافذة لونية صغيرة (بلا ترس)
    drawRoundRect(body, Offset(60f, 110f), Size(80f, 78f), CornerRadius(10f))
    drawRoundRect(ink, Offset(60f, 110f), Size(80f, 78f), CornerRadius(10f), style = st)
    drawLine(ink, Offset(60f, 140f), Offset(140f, 140f), 2f)
    drawLine(ink, Offset(100f, 140f), Offset(100f, 188f), 2f)
    drawRoundRect(acc, Offset(76f, 118f), Size(48f, 14f), CornerRadius(3f))
    drawRoundRect(ink, Offset(76f, 118f), Size(48f, 14f), CornerRadius(3f), style = Stroke(2f))
    drawCircle(ink, 2.4f, Offset(68f, 150f))
    drawCircle(ink, 2.4f, Offset(132f, 150f))

    // الرقبة بمفصل
    drawRect(ink, Offset(92f, 100f), Size(16f, 10f))

    // الرأس: لوح مبرشم بزاوية مقطوعة (قطع لوح) وهوائي بمفصل
    val head = Path().apply {
        moveTo(56f, 38f)
        lineTo(134f, 38f)
        lineTo(146f, 50f)
        lineTo(146f, 100f)
        lineTo(54f, 100f)
        lineTo(54f, 40f)
        close()
    }
    drawPath(head, body)
    drawPath(head, ink, style = st)
    drawCircle(ink, 2.4f, Offset(64f, 46f))
    drawCircle(ink, 2.4f, Offset(136f, 92f))
    drawLine(ink, Offset(100f, 38f), Offset(100f, 22f), 3f)
    drawCircle(ink, 3f, Offset(100f, 30f))
    drawRoundRect(acc, Offset(94f, 10f), Size(12f, 10f), CornerRadius(2f))
    drawRoundRect(ink, Offset(94f, 10f), Size(12f, 10f), CornerRadius(2f), style = Stroke(2f))

    // شاشة الوجه
    drawRoundRect(ink, Offset(66f, 52f), Size(68f, 40f), CornerRadius(8f))
    drawEyes(mood, c)

    if (mood == OzMood.CONFUSED) {
        drawArc(acc, 180f, 270f, false, Offset(160f, 14f), Size(18f, 18f), style = Stroke(4f, cap = StrokeCap.Round))
        drawLine(acc, Offset(169f, 32f), Offset(169f, 38f), 4f, StrokeCap.Round)
        drawCircle(acc, 2.5f, Offset(169f, 46f))
    }

    // الذراع الأخرى تحمل جهاز التحكم بالوسائط (أداة Super Controller)
    val shoulderL = Offset(58f, 124f)
    val handL = Offset(40f, 160f)
    drawArm(shoulderL, Offset(44f, 140f), handL, c)
    drawMediaRemote(Offset(18f, 160f), c)
    drawCircle(acc, 7f, handL)
    drawCircle(ink, 7f, handL, style = st)
}

/** ذراع بمفصلين ظاهرين (كتف ومرفق) ويد. */
private fun DrawScope.drawArm(shoulder: Offset, elbow: Offset, hand: Offset, c: OzColors) {
    drawLine(c.ink, shoulder, elbow, 9f, StrokeCap.Round)
    drawLine(c.surface, shoulder, elbow, 4f, StrokeCap.Round)
    drawLine(c.ink, elbow, hand, 9f, StrokeCap.Round)
    drawLine(c.surface, elbow, hand, 4f, StrokeCap.Round)
    drawCircle(c.ink, 4f, shoulder)
    drawCircle(c.ink, 3.5f, elbow)
    drawCircle(c.accent, 7f, hand)
    drawCircle(c.ink, 7f, hand, style = Stroke(3f))
}

/** العينان على شاشة الوجه حسب التعبير. */
private fun DrawScope.drawEyes(mood: OzMood, c: OzColors) {
    val eye = c.accent
    val look = if (mood == OzMood.SEARCHING) 5f else 0f
    when (mood) {
        OzMood.HAPPY -> listOf(OzFrame.leftEye, OzFrame.rightEye).forEach {
            drawArc(eye, 180f, 180f, false, Offset(it.x - 8f, it.y - 4f), Size(16f, 14f), style = Stroke(4f, cap = StrokeCap.Round))
        }

        OzMood.CONFUSED -> {
            drawRect(eye, Offset(OzFrame.leftEye.x - 7f, OzFrame.leftEye.y - 5f), Size(14f, 10f))
            drawRect(eye, Offset(OzFrame.rightEye.x - 5f, OzFrame.rightEye.y - 2f), Size(10f, 5f))
        }

        else -> listOf(OzFrame.leftEye, OzFrame.rightEye).forEach {
            drawRect(eye, Offset(it.x - 7f + look, it.y - 5f), Size(14f, 10f))
        }
    }
    // الفم: خط بسيط على الشاشة
    val mouthY = 82f
    when (mood) {
        OzMood.HAPPY -> drawArc(eye, 0f, 180f, false, Offset(88f, 74f), Size(24f, 12f), style = Stroke(3f, cap = StrokeCap.Round))
        OzMood.CONFUSED -> drawLine(eye, Offset(90f, mouthY + 2f), Offset(110f, mouthY - 2f), 3f, StrokeCap.Round)
        else -> drawLine(eye, Offset(90f, mouthY), Offset(110f, mouthY), 3f, StrokeCap.Round)
    }
}

/** جهاز تحكم بالوسائط مسطح: لوح مبرشم بزرّين (أعلى = التالي، أسفل = السابق) وخط لوح بينهما. */
private fun DrawScope.drawMediaRemote(at: Offset, c: OzColors) {
    val st = Stroke(2.5f)
    val body = at + Offset(-14f, -14f)
    drawRoundRect(c.accent, body, Size(26f, 46f), CornerRadius(7f))
    drawRoundRect(c.ink, body, Size(26f, 46f), CornerRadius(7f), style = st)
    drawCircle(c.ink, 1.8f, body + Offset(5f, 5f))
    drawLine(c.ink, body + Offset(0f, 23f), body + Offset(26f, 23f), 2f)
    // زر التالي (سهم للأعلى) وزر السابق (سهم للأسفل)
    listOf(12f to true, 34f to false).forEach { (y, up) ->
        drawCircle(c.surface, 6f, body + Offset(13f, y))
        drawCircle(c.ink, 6f, body + Offset(13f, y), style = Stroke(2f))
        val d = if (up) 1.6f else -1.6f
        val p = Path().apply {
            moveTo(body.x + 10f, body.y + y + d)
            lineTo(body.x + 13f, body.y + y - d)
            lineTo(body.x + 16f, body.y + y + d)
        }
        drawPath(p, c.ink, style = Stroke(1.8f, cap = StrokeCap.Round))
    }
}
