package com.mmlab.mechasm.core.control.voice

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import androidx.core.content.ContextCompat
import com.mmlab.mechasm.core.domain.di.IoDispatcher
import com.mmlab.mechasm.core.domain.voice.Mfcc
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive

/** الميكروفون بإطارات 10 ملّي ثانية (16 كيلوهرتز أحادي). يعمل ما دام التدفق مجمَّعًا فقط، فمؤشر الميكروفون يظهر أثناء الاستماع وحده. */
@Singleton
class MicSource @Inject constructor(@ApplicationContext private val context: Context, @IoDispatcher private val io: CoroutineDispatcher) {
    @SuppressLint("MissingPermission")
    fun frames(): Flow<FloatArray> = flow {
        if (!granted(context)) return@flow
        val min = AudioRecord.getMinBufferSize(Mfcc.SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val record = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            Mfcc.SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            maxOf(min, Mfcc.HOP * BUFFER_FRAMES * 2),
        )
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return@flow
        }
        // يطرح صوت الفيديو الخارج من سماعة الهاتف قدر الإمكان كي يُسمع كلام المستخدم
        val echo = if (AcousticEchoCanceler.isAvailable()) AcousticEchoCanceler.create(record.audioSessionId)?.apply { enabled = true } else null
        val buf = ShortArray(Mfcc.HOP)
        try {
            record.startRecording()
            while (currentCoroutineContext().isActive) {
                val n = record.read(buf, 0, buf.size)
                if (n < 0) break
                if (n == buf.size) emit(FloatArray(n) { buf[it] / SCALE })
            }
        } finally {
            runCatching { record.stop() }
            echo?.release()
            record.release()
        }
    }.flowOn(io)

    companion object {
        private const val BUFFER_FRAMES = 20
        private const val SCALE = 32768f

        fun granted(context: Context): Boolean =
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }
}
