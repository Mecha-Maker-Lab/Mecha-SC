package com.mmlab.supercontroller.core.control

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack

/**
 * مسار صوت صامت (أصفار) يجعل جلسة Super Controller "تشغّل وسائط" فيوجّه النظام أزرار الوسائط إليها
 * حتى لو كان Spotify يعمل. لا نطلب Audio Focus أبدًا، فلا يتوقف صوت TikTok ولا ينخفض.
 */
class SilentAudio {
    private var track: AudioTrack? = null

    fun start() {
        if (track != null) return
        val frames = SAMPLE_RATE / 2
        val t = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(frames * 2)
            .build()
        // نصف ثانية من الصمت تتكرر بلا نهاية: لا عمل على المعالج بعد البدء
        t.write(ShortArray(frames), 0, frames)
        t.setLoopPoints(0, frames, -1)
        t.play()
        track = t
    }

    fun stop() {
        track?.let {
            runCatching { it.stop() }
            it.release()
        }
        track = null
    }

    private companion object {
        const val SAMPLE_RATE = 8000
    }
}
