package com.mmlab.mechasm.links

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.mmlab.mechasm.R

/** صوت كسر الجدار في المقدمة. من فئة النظام فيتبع الوضع الصامت، ولا يوقف ما يسمعه المستخدم. */
class IntroSound(context: Context) {
    private val pool = SoundPool.Builder().setMaxStreams(1).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
    ).build()
    private var loaded = false
    private var wanted = false
    private val id: Int

    init {
        // التحميل غير متزامن: إن طُلب الصوت قبله يُشغَّل فور جاهزيته
        pool.setOnLoadCompleteListener { _, _, _ ->
            loaded = true
            if (wanted) play()
        }
        id = pool.load(context, R.raw.sfx_intro, 1)
    }

    fun intro() {
        wanted = true
        if (loaded) play()
    }

    fun release() = pool.release()

    private fun play() {
        pool.play(id, VOLUME, VOLUME, 1, 0, 1f)
    }

    private companion object {
        const val VOLUME = 0.7f
    }
}
