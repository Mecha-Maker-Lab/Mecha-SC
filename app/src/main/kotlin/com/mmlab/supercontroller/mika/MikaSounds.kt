package com.mmlab.supercontroller.mika

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import com.mmlab.supercontroller.R

/** مؤثرات قصيرة تحترم الوضع الصامت: بدء الاستماع والمقدمة. كل تشغيل يحرر مشغّله بنفسه. */
class MikaSounds(private val context: Context) {
    private var player: MediaPlayer? = null

    fun listen() = play(R.raw.sfx_listen)

    fun intro() = play(R.raw.sfx_intro)

    private fun play(res: Int) {
        if (context.getSystemService(AudioManager::class.java).ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        release()
        val attrs = AudioAttributes.Builder().setUsage(
            AudioAttributes.USAGE_ASSISTANCE_SONIFICATION,
        ).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        player = MediaPlayer.create(context, res, attrs, AudioManager.AUDIO_SESSION_ID_GENERATE)?.apply {
            setOnCompletionListener { release() }
            start()
        }
    }

    fun release() {
        player?.release()
        player = null
    }
}
