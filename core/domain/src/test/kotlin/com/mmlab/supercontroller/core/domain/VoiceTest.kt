package com.mmlab.supercontroller.core.domain

import com.google.common.truth.Truth.assertThat
import com.mmlab.supercontroller.core.domain.voice.SpeechLocale
import com.mmlab.supercontroller.core.domain.voice.VoicePicker
import com.mmlab.supercontroller.core.domain.voice.WavVoice
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sin
import org.junit.Test

class VoiceTest {
    @Test fun picksMaleVoiceAndNeverMistakesFemale() {
        assertThat(VoicePicker.male(listOf("ar-SA-SMTf00", "ar-SA-SMTm00"))).isEqualTo("ar-SA-SMTm00")
        assertThat(VoicePicker.isMale("en-us-x-female_1-local")).isFalse()
        assertThat(VoicePicker.isMale("en-us-x-iom-local")).isTrue()
        assertThat(VoicePicker.male(listOf("ar-language"))).isNull()
    }

    @Test fun speechTagAlwaysCarriesACountry() {
        assertThat(SpeechLocale.tag("ar", listOf("en-US"))).isEqualTo("ar-SA")
        assertThat(SpeechLocale.tag("ar", listOf("en-US", "ar-KW"))).isEqualTo("ar-KW")
        assertThat(SpeechLocale.tag("in", listOf("ar-SA"))).isEqualTo("id-ID")
        assertThat(SpeechLocale.tag("fr-CA", emptyList())).isEqualTo("fr-CA")
    }

    private fun wav(samples: ShortArray, rate: Int = 16_000): ByteArray = ByteBuffer.allocate(44 + samples.size * 2).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("RIFF".toByteArray()).putInt(36 + samples.size * 2).put("WAVE".toByteArray())
        put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
        put("data".toByteArray()).putInt(samples.size * 2)
        samples.forEach { putShort(it) }
    }.array()

    @Test fun mouthFollowsTheVoice() {
        // نصف ثانية صمت ثم نصف ثانية صوت: الفم مغلق ثم مفتوح
        val x = ShortArray(16_000) { if (it < 8_000) 0 else (sin(it * 0.1) * 12_000).toInt().toShort() }
        val r = WavVoice.process(wav(x))!!
        assertThat(r.wav.size).isEqualTo(44 + 32_000)
        assertThat(r.envelope.size).isEqualTo(25)
        assertThat(r.envelope.first()).isEqualTo(0f)
        assertThat(r.envelope[20]).isGreaterThan(0.8f)
    }

    @Test fun unknownFormatIsLeftAlone() {
        assertThat(WavVoice.process(ByteArray(10))).isNull()
        assertThat(WavVoice.process(ByteArray(100))).isNull()
    }
}
