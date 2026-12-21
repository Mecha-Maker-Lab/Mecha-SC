@file:Suppress("MagicNumber")

package com.mmlab.supercontroller.core.domain.wake

import kotlin.math.max
import kotlin.math.sqrt

/**
 * يقطّع الصوت المتدفق إلى مقاطع كلام قصيرة بالطاقة مقارنةً بضجيج الخلفية المتكيّف.
 * المقطع المقبول بين 0.3 و1.6 ثانية (طول كلمة واحدة)، فالكلام الطويل لا يُقارن أصلًا ويوفّر البطارية.
 */
class SpeechSegmenter {
    private var floor = 0.003f
    private val frames = ArrayList<FloatArray>()
    private val preRoll = ArrayDeque<FloatArray>()
    private var silent = 0
    private var inSpeech = false
    private var tooLong = false

    /** إطار 10 ملّي ثانية (160 عينة)؛ يعيد مقطعًا كاملًا حين ينتهي كلام بطول كلمة. */
    fun onFrame(frame: FloatArray): FloatArray? {
        val rms = sqrt(frame.fold(0f) { s, v -> s + v * v } / frame.size)
        val speech = rms > max(floor * RATIO, MIN_RMS)
        if (!inSpeech) {
            // الضجيج يتكيّف فقط خارج الكلام
            floor = floor * 0.95f + rms * 0.05f
            preRoll.addLast(frame)
            if (preRoll.size > PRE_ROLL) preRoll.removeFirst()
            if (!speech) return null
            inSpeech = true
            frames.addAll(preRoll)
            preRoll.clear()
            silent = 0
            return null
        }
        frames.add(frame)
        silent = if (speech) 0 else silent + 1
        if (frames.size > MAX_FRAMES + END_SILENCE) {
            // كلام طويل: ليس كلمة التنبيه، ننتظر الصمت ثم نبدأ من جديد
            frames.clear()
            tooLong = true
        }
        if (silent < END_SILENCE) return null
        inSpeech = false
        val voiced = frames.size - END_SILENCE
        val out = if (!tooLong && voiced in MIN_FRAMES..MAX_FRAMES) frames.subList(0, frames.size - END_SILENCE / 2).flatten() else null
        frames.clear()
        tooLong = false
        return out
    }

    fun reset() {
        frames.clear()
        preRoll.clear()
        inSpeech = false
        tooLong = false
        silent = 0
    }

    private fun List<FloatArray>.flatten(): FloatArray {
        val out = FloatArray(sumOf { it.size })
        var i = 0
        for (f in this) {
            f.copyInto(out, i)
            i += f.size
        }
        return out
    }

    private companion object {
        const val RATIO = 3f
        const val MIN_RMS = 0.01f
        const val PRE_ROLL = 15
        const val END_SILENCE = 25
        const val MIN_FRAMES = 30
        const val MAX_FRAMES = 160
    }
}
