package com.mmlab.mechasm.core.domain

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.mmlab.mechasm.core.domain.control.BindingKey
import com.mmlab.mechasm.core.domain.control.Bindings
import com.mmlab.mechasm.core.domain.control.Command
import com.mmlab.mechasm.core.domain.control.ControlMethod
import com.mmlab.mechasm.core.domain.control.DefaultBindings
import com.mmlab.mechasm.core.domain.control.KeyCodes
import com.mmlab.mechasm.core.domain.control.PressType
import org.junit.Test

class BindingsTest {
    /** الربط الجاهز المتفق عليه: ضغطة التالي، ضغطتان إعجاب، ثلاث السابق، مطوّلة إيقاف. */
    @Test fun sameMappingOnVolumeAndHeadphoneButtons() {
        val expected = mapOf(
            PressType.SINGLE to Command.NEXT,
            PressType.DOUBLE to Command.LIKE,
            PressType.TRIPLE to Command.PREVIOUS,
            PressType.LONG to Command.PLAY_PAUSE,
        )
        val buttons = listOf(KeyCodes.VOLUME_DOWN, KeyCodes.VOLUME_UP).map { ControlMethod.VOLUME_BUTTONS to it } +
            listOf(KeyCodes.MEDIA_NEXT, KeyCodes.MEDIA_PLAY_PAUSE, KeyCodes.HEADSET_HOOK).map { ControlMethod.BLUETOOTH to it }
        buttons.forEach { (m, code) ->
            expected.forEach { (p, cmd) -> assertWithMessage("$m $code $p").that(DefaultBindings.all[BindingKey(m, code.toString(), p)]).isEqualTo(cmd) }
        }
        assertThat(DefaultBindings.all[BindingKey(ControlMethod.BLUETOOTH, KeyCodes.MEDIA_PREVIOUS.toString(), PressType.SINGLE)]).isEqualTo(Command.PREVIOUS)
    }

    @Test fun userChangesWinOverDefaults() {
        val k = BindingKey(ControlMethod.VOLUME_BUTTONS, "25", PressType.SINGLE)
        assertThat(Bindings.merge(DefaultBindings.all, mapOf(k to null))).doesNotContainKey(k)
        assertThat(Bindings.merge(DefaultBindings.all, mapOf(k to Command.SAVE))[k]).isEqualTo(Command.SAVE)
    }

    @Test fun encodeRoundTrip() {
        (Command.entries + null).forEach { assertThat(Bindings.decode(Bindings.encode(it))).isEqualTo(true to it) }
        DefaultBindings.all.keys.forEach { assertThat(Bindings.decodeKey(Bindings.encodeKey(it))).isEqualTo(it) }
    }

    @Test fun corruptValuesAreRejected() {
        listOf("NOPE", "", "control:LIKE").forEach { assertThat(Bindings.decode(it).first).isFalse() }
        listOf("X|1|SINGLE", "BLUETOOTH||SINGLE", "BLUETOOTH|1|NOPE", "a|b", "BLUETOOTH|${"9".repeat(65)}|SINGLE")
            .forEach { assertThat(Bindings.decodeKey(it)).isNull() }
    }
}
