package com.mmlab.mechasm.core.control

import android.view.KeyEvent
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.mmlab.mechasm.core.domain.control.Command
import com.mmlab.mechasm.core.domain.control.ControlMethod
import com.mmlab.mechasm.core.domain.control.PressType

/** الأسماء المقروءة المشتركة بين الشاشات: الطرق والأوامر والضغطات والأزرار. */
object Labels {
    @StringRes fun method(m: ControlMethod): Int = when (m) {
        ControlMethod.VOLUME_BUTTONS -> R.string.m_volume
        ControlMethod.BLUETOOTH -> R.string.m_bluetooth
        ControlMethod.AUTO_SCROLL -> R.string.m_auto_scroll
        ControlMethod.VOICE -> R.string.m_voice
    }

    @StringRes fun methodHelp(m: ControlMethod): Int = when (m) {
        ControlMethod.VOLUME_BUTTONS -> R.string.mh_volume
        ControlMethod.BLUETOOTH -> R.string.mh_bluetooth
        ControlMethod.AUTO_SCROLL -> R.string.mh_auto_scroll
        ControlMethod.VOICE -> R.string.mh_voice
    }

    @StringRes fun command(c: Command?): Int = when (c) {
        null -> R.string.c_none
        Command.NEXT -> R.string.c_next
        Command.PREVIOUS -> R.string.c_previous
        Command.LIKE -> R.string.c_like
        Command.SAVE -> R.string.c_save
        Command.COMMENTS -> R.string.c_comments
        Command.SHARE -> R.string.c_share
        Command.PLAY_PAUSE -> R.string.c_play_pause
        Command.SEEK_FORWARD -> R.string.c_seek_forward
        Command.SEEK_BACK -> R.string.c_seek_back
    }

    @StringRes fun press(p: PressType): Int = when (p) {
        PressType.SINGLE -> R.string.p_single
        PressType.DOUBLE -> R.string.p_double
        PressType.TRIPLE -> R.string.p_triple
        PressType.LONG -> R.string.p_long
    }

    /** اسم الزر إن كان معروفًا؛ وإلا null فيُعرض [rawKey]. */
    @StringRes fun key(key: String): Int? = when (key.toIntOrNull()) {
        KeyEvent.KEYCODE_VOLUME_UP -> R.string.k_volume_up
        KeyEvent.KEYCODE_VOLUME_DOWN -> R.string.k_volume_down
        KeyEvent.KEYCODE_MEDIA_NEXT -> R.string.k_next
        KeyEvent.KEYCODE_MEDIA_PREVIOUS -> R.string.k_previous
        KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK -> R.string.k_play
        else -> null
    }

    fun rawKey(key: String): String = key.toIntOrNull()?.let { KeyEvent.keyCodeToString(it).removePrefix("KEYCODE_") } ?: key

    @DrawableRes fun methodIcon(m: ControlMethod): Int = when (m) {
        ControlMethod.VOLUME_BUTTONS -> R.drawable.ic_volume
        ControlMethod.BLUETOOTH -> R.drawable.ic_headphones
        ControlMethod.AUTO_SCROLL -> R.drawable.ic_auto_scroll
        ControlMethod.VOICE -> R.drawable.ic_mic
    }
}
