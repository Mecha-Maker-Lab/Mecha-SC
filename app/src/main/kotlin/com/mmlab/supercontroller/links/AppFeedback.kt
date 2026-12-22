package com.mmlab.supercontroller.links

import android.media.AudioAttributes
import android.media.SoundPool
import android.view.HapticFeedbackConstants
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import com.mmlab.supercontroller.R
import com.mmlab.supercontroller.designsystem.theme.MechaFeedback

/** نقرة الأزرار: اهتزاز ميكانيكي خفيف، وصوت معدني قصير إن فعّله المستخدم. الصوت من فئة النظام فيتبع الوضع الصامت. */
@Composable
fun rememberAppFeedback(haptics: Boolean, sounds: Boolean): MechaFeedback {
    val view = LocalView.current
    val context = LocalContext.current
    val pool = remember(sounds) {
        if (!sounds) return@remember null
        val attrs = AudioAttributes.Builder().setUsage(
            AudioAttributes.USAGE_ASSISTANCE_SONIFICATION,
        ).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        SoundPool.Builder().setMaxStreams(2).setAudioAttributes(attrs).build().let { it to it.load(context, R.raw.sfx_click, 1) }
    }
    DisposableEffect(pool) { onDispose { pool?.first?.release() } }
    return remember(view, haptics, pool) {
        MechaFeedback {
            if (haptics) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            pool?.let { (p, id) -> p.play(id, VOLUME, VOLUME, 0, 0, 1f) }
        }
    }
}

private const val VOLUME = 0.6f
