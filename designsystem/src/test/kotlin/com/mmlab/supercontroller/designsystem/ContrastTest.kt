package com.mmlab.supercontroller.designsystem

import androidx.compose.ui.graphics.Color
import com.google.common.truth.Truth.assertWithMessage
import com.mmlab.supercontroller.designsystem.theme.LightOzColors
import com.mmlab.supercontroller.designsystem.theme.NavyNightOzColors
import com.mmlab.supercontroller.designsystem.theme.OzColors
import com.mmlab.supercontroller.designsystem.theme.PureBlackOzColors
import com.mmlab.supercontroller.designsystem.theme.highContrast
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import org.junit.Test

/**
 * كل زوج نص/خلفية مستخدم يحقق WCAG AA (4.5:1 للنص، 3:1 للحدود والأيقونات)،
 * وألوان الحالات تبقى مميزة لمن لديهم عمى ألوان (أحمر/أخضر).
 */
class ContrastTest {
    private val base = mapOf("light" to LightOzColors, "pureBlack" to PureBlackOzColors, "navyNight" to NavyNightOzColors)
    private val themes = base + base.map { (k, v) -> "$k+hc" to v.highContrast() }

    private fun lin(c: Float) = if (c <= 0.03928f) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    private fun lum(c: Color) = 0.2126 * lin(c.red) + 0.7152 * lin(c.green) + 0.0722 * lin(c.blue)
    private fun ratio(a: Color, b: Color): Double {
        val l1 = lum(a)
        val l2 = lum(b)
        return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
    }

    private fun textPairs(c: OzColors) = listOf(
        "ink/background" to (c.ink to c.background), "ink/surface" to (c.ink to c.surface),
        "inkMuted/background" to (c.inkMuted to c.background), "inkMuted/surface" to (c.inkMuted to c.surface),
        "ink/surfaceMuted" to (c.ink to c.surfaceMuted), "onAccent/accent" to (c.onAccent to c.accent),
        "success/background" to (c.success to c.background), "warning/background" to (c.warning to c.background),
        "error/background" to (c.error to c.background), "error/surface" to (c.error to c.surface),
        "info/background" to (c.info to c.background), "ink/hovered" to (c.ink to c.hovered), "ink/selected" to (c.ink to c.selected),
        "onBar/bar" to (c.onBar to c.bar),
    )

    @Test fun `text pairs pass AA in every theme`() {
        themes.forEach { (name, c) ->
            textPairs(c).forEach { (pair, colors) ->
                assertWithMessage("$name $pair").that(ratio(colors.first, colors.second)).isAtLeast(4.5)
            }
        }
    }

    @Test fun `high contrast text reaches 7 to 1`() {
        base.forEach { (name, c0) ->
            val c = c0.highContrast()
            listOf(c.ink to c.background, c.inkMuted to c.surface, c.ink to c.surfaceMuted).forEach { (a, b) ->
                assertWithMessage("$name hc").that(ratio(a, b)).isAtLeast(7.0)
            }
        }
    }

    @Test fun `borders, accent and focus pass 3 to 1`() {
        themes.forEach { (name, c) ->
            listOf("border" to c.border, "accent" to c.accent, "focus" to c.focus).forEach { (n, col) ->
                assertWithMessage("$name $n").that(ratio(col, c.background)).isAtLeast(3.0)
            }
        }
    }

    // محاكاة عمى الألوان بمصفوفات Machado 2009 (شدة كاملة): الأحمر، الأخضر، الأزرق
    private val simulations = mapOf(
        "protanopia" to arrayOf(doubleArrayOf(0.152, 1.053, -0.205), doubleArrayOf(0.115, 0.786, 0.099), doubleArrayOf(-0.004, -0.048, 1.052)),
        "deuteranopia" to arrayOf(doubleArrayOf(0.367, 0.861, -0.228), doubleArrayOf(0.280, 0.673, 0.047), doubleArrayOf(-0.012, 0.043, 0.969)),
        "tritanopia" to arrayOf(doubleArrayOf(1.256, -0.077, -0.179), doubleArrayOf(-0.078, 0.931, 0.148), doubleArrayOf(0.005, 0.691, 0.304)),
    )

    private fun simulate(c: Color, m: Array<DoubleArray>): Color {
        val v = doubleArrayOf(lin(c.red), lin(c.green), lin(c.blue))
        fun ch(row: DoubleArray) = (row[0] * v[0] + row[1] * v[1] + row[2] * v[2]).coerceIn(0.0, 1.0)
        fun enc(x: Double) = (if (x <= 0.0031308) 12.92 * x else 1.055 * x.pow(1 / 2.4) - 0.055).toFloat().coerceIn(0f, 1f)
        return Color(enc(ch(m[0])), enc(ch(m[1])), enc(ch(m[2])))
    }

    private fun distance(a: Color, b: Color) = abs(a.red - b.red) + abs(a.green - b.green) + abs(a.blue - b.blue)

    @Test fun `text pairs keep AA under every color blindness simulation`() {
        themes.forEach { (name, c) ->
            simulations.forEach { (sim, m) ->
                textPairs(c).forEach { (pair, colors) ->
                    assertWithMessage("$name $sim $pair").that(ratio(simulate(colors.first, m), simulate(colors.second, m))).isAtLeast(4.5)
                }
            }
        }
    }

    @Test fun `status colors stay distinguishable for color blind users`() {
        themes.forEach { (name, c) ->
            simulations.forEach { (sim, m) ->
                val statuses = listOf("success" to c.success, "error" to c.error, "warning" to c.warning, "info" to c.info)
                statuses.forEachIndexed { i, a ->
                    statuses.drop(i + 1).forEach { b ->
                        assertWithMessage("$name $sim ${a.first} vs ${b.first}").that(distance(simulate(a.second, m), simulate(b.second, m)).toDouble())
                            .isAtLeast(0.12)
                    }
                }
            }
        }
    }
}
