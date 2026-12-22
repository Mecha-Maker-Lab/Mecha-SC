package com.mmlab.supercontroller.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mmlab.supercontroller.designsystem.R
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.Palette
import kotlin.math.hypot
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** شظية من الجدار: مثلث بنقاط نسبية، وتأخير سقوط حسب بعدها عن المركز. */
private class Shard(val a: Offset, val b: Offset, val c: Offset, val delay: Float, val spin: Float, val drift: Float)

/** شبكة مثلثات مهتزّة تغطي الشاشة (ثابتة البذرة: نفس الشكل كل مرة). */
private fun buildShards(cols: Int = 6, rows: Int = 10): List<Shard> {
    val rnd = Random(SEED)
    val pts = Array(rows + 1) { r ->
        Array(cols + 1) { col ->
            val edgeX = col == 0 || col == cols
            val edgeY = r == 0 || r == rows
            val jx = if (edgeX) 0f else (rnd.nextFloat() - 0.5f) * 0.6f / cols
            val jy = if (edgeY) 0f else (rnd.nextFloat() - 0.5f) * 0.6f / rows
            Offset(col.toFloat() / cols + jx, r.toFloat() / rows + jy)
        }
    }
    return buildList {
        for (r in 0 until rows) {
            for (col in 0 until cols) {
                val p00 = pts[r][col]
                val p10 = pts[r][col + 1]
                val p01 = pts[r + 1][col]
                val p11 = pts[r + 1][col + 1]
                listOf(Triple(p00, p10, p11), Triple(p00, p11, p01)).forEach { (a, b, c) ->
                    val cx = (a.x + b.x + c.x) / 3 - 0.5f
                    val cy = (a.y + b.y + c.y) / 3 - 0.5f
                    add(
                        Shard(
                            a,
                            b,
                            c,
                            (hypot(cx, cy) / 0.71f).coerceIn(0f, 1f) * 0.55f + rnd.nextFloat() * 0.1f,
                            (rnd.nextFloat() - 0.5f) * 90f,
                            (rnd.nextFloat() - 0.5f) * 0.3f,
                        ),
                    )
                }
            }
        }
    }
}

/**
 * مقدمة كل تشغيل بعد شاشة النظام السوداء: جدار أسود يتشقق، ثم يتكسّر شظايا هندسية مسطّحة تسقط،
 * فينكشف وجه ميكا، تضيء العين اليسرى بالأصفر وتومض المكسورة بالأحمر مع الشرر، ثم ترتفع علامة MMLAB تحته.
 * بعدها (5 ثوانٍ للمرحلتين): يختفي الوجه والعلامة تدريجيًا، ثم يظهر اسم التطبيق المرسوم ([title] لقارئ الشاشة)
 * فوق المنتصف قليلًا ويعبره ضوء أزرق، وتحته [subtitle] ثم [tagline]. النقر يتخطى بعد ظهور العلامة.
 * [onStart] يُستدعى مرة عند البداية (لتشغيل المؤثر الصوتي).
 * مع إيقاف الحركة: وجه ثابت، ثم عنوان ثابت بلا بريق.
 */
@Composable
fun WallBreakIntro(description: String, title: String, subtitle: String, tagline: String, onStart: () -> Unit = {}, onFinished: () -> Unit) {
    val reduced = Oz.reducedMotion
    val finished by rememberUpdatedState(onFinished)
    val shards = remember { buildShards() }
    val crack = remember { Animatable(if (reduced) 1f else 0f) }
    val fall = remember { Animatable(if (reduced) 1f else 0f) }
    val eyes = remember { Animatable(if (reduced) 1f else 0f) }
    val mark = remember { Animatable(if (reduced) 1f else 0f) }
    val faceOut = remember { Animatable(1f) }
    val titleIn = remember { Animatable(0f) }
    val shine = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        onStart()
        if (reduced) {
            delay(REDUCED_HOLD_MS)
            faceOut.snapTo(0f)
            titleIn.snapTo(1f)
            delay(REDUCED_TITLE_MS)
        } else {
            crack.animateTo(1f, tween(CRACK_MS, easing = LinearEasing))
            fall.animateTo(1f, tween(FALL_MS, easing = LinearEasing))
            launch { eyes.animateTo(1f, tween(EYES_MS)) }
            delay(EYES_MS / 2L)
            mark.animateTo(1f, tween(MARK_MS))
            delay(HOLD_MS)
            // المرحلة الأخيرة (5 ثوانٍ): اختفاء الوجه والعلامة، ثم العنوان البراق
            faceOut.animateTo(0f, tween(FADE_OUT_MS))
            launch { titleIn.animateTo(1f, tween(TITLE_IN_MS)) }
            repeat(SHINE_SWEEPS) {
                shine.snapTo(0f)
                shine.animateTo(1f, tween(SHINE_MS, easing = LinearEasing))
            }
            delay(TITLE_HOLD_MS)
        }
        finished()
    }
    val skip = remember { MutableInteractionSource() }
    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .semantics { contentDescription = description }
            .clickable(interactionSource = skip, indication = null, enabled = mark.value >= 1f) { finished() },
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.alpha(faceOut.value), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Box(Modifier.widthIn(max = 320.dp).fillMaxWidth(0.7f)) {
                Image(painterResource(R.drawable.mika_face), contentDescription = null, modifier = Modifier.fillMaxWidth().alpha(fall.value.coerceIn(0f, 1f)))
                Canvas(Modifier.matchParentSize()) {
                    if (eyes.value > 0f) {
                        drawEyeGlow(MikaEyes.left, Palette.MikaYellow, eyes.value * 0.9f)
                        val flicker = if (reduced) 1f else ((eyes.value * 10).toInt() % 2).toFloat()
                        drawCrackle(MikaEyes.right, (eyes.value * 12).toInt(), eyes.value * (0.4f + 0.6f * flicker))
                    }
                }
            }
            Image(
                painterResource(R.drawable.mmlab_logo_dark),
                contentDescription = null,
                modifier = Modifier.widthIn(max = 220.dp).fillMaxWidth(0.5f).offset(y = (24 * (1 - mark.value)).dp).alpha(mark.value),
            )
        }
        if (titleIn.value > 0f) ShiningTitle(title, subtitle, tagline, titleIn.value, if (reduced) -1f else shine.value)
        // الجدار فوق كل شيء حتى يتكسّر
        if (fall.value < 1f) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                shards.forEach { s ->
                    val local = ((fall.value - s.delay) / (1f - s.delay)).coerceIn(0f, 1f)
                    if (local >= 1f) return@forEach
                    val path = Path().apply {
                        moveTo(s.a.x * w, s.a.y * h)
                        lineTo(s.b.x * w, s.b.y * h)
                        lineTo(s.c.x * w, s.c.y * h)
                        close()
                    }
                    val cx = (s.a.x + s.b.x + s.c.x) / 3 * w
                    val cy = (s.a.y + s.b.y + s.c.y) / 3 * h
                    translate(s.drift * w * local, h * 1.2f * local * local) {
                        rotate(s.spin * local, Offset(cx, cy)) {
                            drawPath(path, WALL.copy(alpha = 1f - local * 0.3f))
                            // الشقوق: حواف الشظايا تظهر تدريجيًا من المركز
                            val reveal = (crack.value * 1.4f - s.delay).coerceIn(0f, 1f)
                            if (reveal > 0f) drawPath(path, CRACK.copy(alpha = reveal), style = Stroke(1.5f))
                        }
                    }
                }
            }
        }
    }
}

/** اسم التطبيق بحروف الشعار يعبره ضوء أزرق، وتحته الاسم بلغة المستخدم ثم سطر التعريف. */
@Composable
private fun ShiningTitle(title: String, subtitle: String, tagline: String, alpha: Float, shine: Float) {
    Box(Modifier.fillMaxSize().alpha(alpha).padding(horizontal = 24.dp), contentAlignment = BiasAlignment(0f, TITLE_BIAS)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Wordmark(title, Modifier.widthIn(max = 420.dp).fillMaxWidth(0.86f), shine)
            if (subtitle.isNotBlank() && subtitle != title) {
                Text(
                    subtitle,
                    Modifier.padding(top = 20.dp),
                    style = MaterialTheme.typography.headlineMedium.copy(color = Palette.PaperText, textAlign = TextAlign.Center),
                )
            }
            Text(
                tagline,
                Modifier.padding(top = 12.dp),
                style = MaterialTheme.typography.bodyLarge.copy(color = Palette.MutedNavy, textAlign = TextAlign.Center),
            )
        }
    }
}

/** اسم Mecha 0 المرسوم. [shine] من 0 إلى 1 موضع شريط الضوء، وسالب ⇒ بلا بريق. */
@Composable
fun Wordmark(description: String, modifier: Modifier = Modifier, shine: Float = -1f) {
    Image(
        painterResource(R.drawable.mecha0_wordmark),
        description,
        modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
            drawContent()
            if (shine >= 0f) {
                // الضوء يعبر الحروف فقط (SrcAtop) من البداية إلى النهاية
                val band = size.width * 0.28f
                val x = -band + shine * (size.width + band * 2)
                val light = Brush.linearGradient(
                    0f to Color.Transparent,
                    0.4f to Palette.Holo.copy(alpha = 0.55f),
                    0.5f to Color.White.copy(alpha = 0.95f),
                    0.6f to Palette.Holo.copy(alpha = 0.55f),
                    1f to Color.Transparent,
                    start = Offset(x - band, 0f),
                    end = Offset(x + band, band * 0.35f),
                )
                drawRect(light, blendMode = BlendMode.SrcAtop)
            }
        },
        contentScale = ContentScale.FillWidth,
    )
}

private const val TITLE_BIAS = -0.22f
private val WALL = Color(0xFF050608)
private val CRACK = Color(0xFF5A5F6B)
private const val SEED = 25
private const val CRACK_MS = 700
private const val FALL_MS = 1000
private const val EYES_MS = 700
private const val MARK_MS = 500
private const val HOLD_MS = 450L
private const val REDUCED_HOLD_MS = 1200L
private const val REDUCED_TITLE_MS = 3000L
private const val FADE_OUT_MS = 900
private const val TITLE_IN_MS = 700
private const val SHINE_MS = 1300
private const val SHINE_SWEEPS = 2
private const val TITLE_HOLD_MS = 1500L
