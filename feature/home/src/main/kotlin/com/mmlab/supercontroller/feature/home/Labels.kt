package com.mmlab.supercontroller.feature.home

import androidx.annotation.StringRes
import com.mmlab.supercontroller.core.domain.control.Assignment
import com.mmlab.supercontroller.core.domain.control.Command
import com.mmlab.supercontroller.core.domain.control.ControlMethod
import com.mmlab.supercontroller.core.domain.control.GlobalAction
import com.mmlab.supercontroller.core.domain.control.PressType
import com.mmlab.supercontroller.core.domain.repo.QuickMode

/** أسماء مقروءة لكل قيمة تُعرض (مفاتيح ثابتة، النص من الموارد بكل لغة). */
object Labels {
    @StringRes fun method(m: ControlMethod): Int = when (m) {
        ControlMethod.BLUETOOTH_MEDIA -> R.string.m_bt_media
        ControlMethod.BLUETOOTH_KEYS -> R.string.m_bt_keys
        ControlMethod.VOLUME_BUTTONS -> R.string.m_volume
        ControlMethod.VOICE -> R.string.m_voice
        ControlMethod.MOTION -> R.string.m_motion
        ControlMethod.HEAD_EYE -> R.string.m_head_eye
        ControlMethod.AUTO_SCROLL -> R.string.m_auto_scroll
    }

    @StringRes fun methodHelp(m: ControlMethod): Int = when (m) {
        ControlMethod.BLUETOOTH_MEDIA -> R.string.mh_bt_media
        ControlMethod.BLUETOOTH_KEYS -> R.string.mh_bt_keys
        ControlMethod.VOLUME_BUTTONS -> R.string.mh_volume
        ControlMethod.VOICE -> R.string.mh_voice
        ControlMethod.MOTION -> R.string.mh_motion
        ControlMethod.HEAD_EYE -> R.string.mh_head_eye
        ControlMethod.AUTO_SCROLL -> R.string.mh_auto_scroll
    }

    @StringRes fun command(c: Command): Int = when (c) {
        Command.NEXT -> R.string.c_next
        Command.PREVIOUS -> R.string.c_previous
        Command.LIKE -> R.string.c_like
        Command.SAVE -> R.string.c_save
        Command.COMMENTS -> R.string.c_comments
        Command.SHARE -> R.string.c_share
        Command.PLAY_PAUSE -> R.string.c_play_pause
        Command.SEEK_FORWARD -> R.string.c_seek_forward
        Command.SEEK_BACK -> R.string.c_seek_back
        Command.NEXT_IN_LIST -> R.string.c_next_in_list
        Command.PAGE_NEXT -> R.string.c_page_next
        Command.PAGE_PREVIOUS -> R.string.c_page_previous
        Command.SLIDE_NEXT -> R.string.c_slide_next
        Command.SLIDE_PREVIOUS -> R.string.c_slide_previous
        Command.SCROLL_DOWN -> R.string.c_scroll_down
        Command.SCROLL_UP -> R.string.c_scroll_up
    }

    @StringRes fun press(p: PressType): Int = when (p) {
        PressType.SINGLE -> R.string.p_single
        PressType.DOUBLE -> R.string.p_double
        PressType.TRIPLE -> R.string.p_triple
        PressType.LONG -> R.string.p_long
    }

    @StringRes fun global(g: GlobalAction): Int = when (g) {
        GlobalAction.BACK -> R.string.g_back
        GlobalAction.HOME -> R.string.g_home
        GlobalAction.RECENTS -> R.string.g_recents
    }

    @StringRes fun mode(m: QuickMode): Int = when (m) {
        QuickMode.CAR -> R.string.q_car
        QuickMode.HOME -> R.string.q_home
        QuickMode.SLEEP -> R.string.q_sleep
        QuickMode.READING -> R.string.q_reading
    }

    /** وصف قصير للربط (للتطبيق/الأتمتة يُعرض نوعه فقط؛ الاسم يُضاف في الواجهة). */
    @StringRes fun assignmentKind(a: Assignment?): Int = when (a) {
        null -> R.string.a_none
        is Assignment.Control -> command(a.command)
        is Assignment.OpenApp -> R.string.a_open_app
        Assignment.StartMika -> R.string.a_mika
        is Assignment.System -> global(a.action)
        is Assignment.QuickMessage -> R.string.a_message
        is Assignment.RunAutomation -> R.string.a_automation
    }
}
