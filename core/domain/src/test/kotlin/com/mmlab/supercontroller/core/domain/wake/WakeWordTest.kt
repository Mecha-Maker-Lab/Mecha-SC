package com.mmlab.supercontroller.core.domain.wake

import com.google.common.truth.Truth.assertThat
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Test

class WakeWordTest {
    private val rnd = Random(7)

    // «كلمة» صناعية: مقاطع نغمية بتوافقيات، تُمطّ زمنيًا ويضاف لها ضجيج كما يختلف النطق بين مرة وأخرى
    private fun word(tones: List<Double>, stretch: Double = 1.0, noise: Float = 0.01f): FloatArray {
        val segment = (0.15 * stretch * Mfcc.SAMPLE_RATE).toInt()
        val out = FloatArray(segment * tones.size)
        tones.forEachIndexed { s, f ->
            for (i in 0 until segment) {
                val t = i.toDouble() / Mfcc.SAMPLE_RATE
                val v = 0.5 * sin(2 * PI * f * t) + 0.25 * sin(2 * PI * 2 * f * t) + 0.12 * sin(2 * PI * 3.1 * f * t)
                out[s * segment + i] = (v * 0.6).toFloat() + (rnd.nextFloat() - 0.5f) * noise
            }
        }
        return out
    }

    private val mika = listOf(320.0, 1100.0, 1100.0, 700.0)
    private val other = listOf(900.0, 450.0, 1600.0, 300.0)

    private fun matcher() = WakeWordMatcher(listOf(0.95, 1.0, 1.08).map { Mfcc.of(word(mika, it)) })

    @Test
    fun `same word spoken a bit faster or slower is detected`() {
        val m = matcher()
        assertThat(m.matches(Mfcc.of(word(mika, 1.03, noise = 0.02f)))).isTrue()
        assertThat(m.matches(Mfcc.of(word(mika, 0.97, noise = 0.02f)))).isTrue()
    }

    @Test
    fun `different word is rejected`() {
        assertThat(matcher().matches(Mfcc.of(word(other)))).isFalse()
    }

    @Test
    fun `fewer than three recordings never match`() {
        val m = WakeWordMatcher(listOf(Mfcc.of(word(mika))))
        assertThat(m.matches(Mfcc.of(word(mika)))).isFalse()
    }

    @Test
    fun `inconsistent recordings are flagged`() {
        val good = listOf(1.0, 1.04, 0.97).map { Mfcc.of(word(mika, it)) }
        assertThat(WakeWordMatcher.consistent(good)).isTrue()
        assertThat(WakeWordMatcher.consistent(good.take(2) + listOf(Mfcc.of(word(other))))).isFalse()
    }

    private fun SpeechSegmenter.feed(audio: FloatArray): List<FloatArray> =
        (0 until audio.size / Mfcc.HOP).mapNotNull { onFrame(audio.copyOfRange(it * Mfcc.HOP, (it + 1) * Mfcc.HOP)) }

    private fun quiet(seconds: Double) = FloatArray((seconds * Mfcc.SAMPLE_RATE).toInt()) { (rnd.nextFloat() - 0.5f) * 0.004f }

    @Test
    fun `segmenter cuts one word out of silence`() {
        val out = SpeechSegmenter().feed(quiet(1.0) + word(mika) + quiet(0.6))
        assertThat(out).hasSize(1)
        assertThat(out[0].size).isAtLeast(word(mika).size)
    }

    @Test
    fun `long speech is not a wake word`() {
        val sentence = (1..6).map { word(if (it % 2 == 0) mika else other) }.reduce { a, b -> a + b }
        assertThat(SpeechSegmenter().feed(quiet(1.0) + sentence + quiet(0.6))).isEmpty()
    }
}
