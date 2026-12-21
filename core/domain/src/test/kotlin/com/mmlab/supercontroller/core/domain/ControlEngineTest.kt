package com.mmlab.supercontroller.core.domain

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.mmlab.supercontroller.core.domain.control.Assignment
import com.mmlab.supercontroller.core.domain.control.BindingSource
import com.mmlab.supercontroller.core.domain.control.Command
import com.mmlab.supercontroller.core.domain.control.ControlEngine
import com.mmlab.supercontroller.core.domain.control.ControlInput
import com.mmlab.supercontroller.core.domain.control.ControlMethod
import com.mmlab.supercontroller.core.domain.control.Decision
import com.mmlab.supercontroller.core.domain.control.DefaultBindings
import com.mmlab.supercontroller.core.domain.control.ForegroundApp
import com.mmlab.supercontroller.core.domain.control.GestureSpec
import com.mmlab.supercontroller.core.domain.control.KeyCodes
import com.mmlab.supercontroller.core.domain.control.MotionKeys
import com.mmlab.supercontroller.core.domain.control.PressType
import com.mmlab.supercontroller.core.domain.control.SupportedApps
import com.mmlab.supercontroller.core.domain.monetization.AdsPolicy
import com.mmlab.supercontroller.core.domain.monetization.AdsRules
import com.mmlab.supercontroller.core.domain.repo.Settings
import kotlinx.coroutines.test.runTest
import org.junit.Test

class ControlEngineTest {
    private val tiktok = ForegroundApp { "com.zhiliaoapp.musically" }
    private val reader = ForegroundApp { "com.amazon.kindle" }
    private val unknown = ForegroundApp { "com.example.other" }
    private val defaults = BindingSource { DefaultBindings.all }

    private fun engine(settings: FakeSettings = FakeSettings(), breaks: FakeAdBreaks = FakeAdBreaks(), ads: AdsPolicy = AdsPolicy { true }) =
        ControlEngine(settings, breaks, ads, defaults)

    private fun media(code: Int, p: PressType = PressType.SINGLE) = ControlInput(ControlMethod.BLUETOOTH_MEDIA, code.toString(), p)

    @Test fun mediaNextSwipesUpInTikTok() = runTest {
        val d = engine().onInput(media(KeyCodes.MEDIA_NEXT), tiktok)
        assertThat(d).isEqualTo(Decision.Perform(Command.NEXT, GestureSpec.swipeUp, untilBreak = 24))
    }

    @Test fun gestureSwitchesByForegroundApp() = runTest {
        val d = engine().onInput(media(KeyCodes.MEDIA_NEXT), reader) as Decision.Perform
        assertThat(d.gesture).isEqualTo(GestureSpec.tapEnd)
    }

    @Test fun unsupportedAppOrUnboundKeyIgnoredAndNotCounted() = runTest {
        val b = FakeAdBreaks()
        val e = engine(breaks = b)
        assertThat(e.onInput(media(KeyCodes.MEDIA_NEXT), unknown)).isEqualTo(Decision.Ignore)
        assertThat(e.onInput(media(999), tiktok)).isEqualTo(Decision.Ignore)
        assertThat(b.state.commandsSinceBreak).isEqualTo(0)
    }

    @Test fun disabledIgnoresEverything() = runTest {
        val e = engine(settings = FakeSettings(Settings(enabled = false, sessionCount = 5)))
        assertThat(e.onInput(media(KeyCodes.MEDIA_NEXT), tiktok)).isEqualTo(Decision.Ignore)
        assertThat(e.onCommand(Command.NEXT, tiktok)).isEqualTo(Decision.Ignore)
    }

    /** §3.20: الاستراحة تحدث عند الأمر 25 عبر طرق مختلطة، ولا تحدث في الجلسة 1. */
    @Test fun breakFiresAfterCommand25AcrossMixedMethods() = runTest {
        val b = FakeAdBreaks()
        val e = engine(breaks = b)
        val inputs = listOf(
            media(KeyCodes.MEDIA_NEXT),
            ControlInput(ControlMethod.VOLUME_BUTTONS, KeyCodes.VOLUME_DOWN.toString()),
            ControlInput(ControlMethod.MOTION, MotionKeys.TILT_FORWARD),
            ControlInput(ControlMethod.HEAD_EYE, MotionKeys.NOD_DOWN),
            ControlInput(ControlMethod.BLUETOOTH_KEYS, KeyCodes.DPAD_DOWN.toString()),
        )
        repeat(24) { assertThat(e.onInput(inputs[it % inputs.size], tiktok)).isInstanceOf(Decision.Perform::class.java) }
        // الأمر 25 من التمرير التلقائي/الصوت (أمر مباشر) يُنفَّذ أيضًا ويُحتسب
        assertThat(e.onCommand(Command.NEXT, tiktok)).isEqualTo(Decision.Perform(Command.NEXT, GestureSpec.swipeUp, 0))
        assertThat(e.onInput(inputs[0], tiktok)).isEqualTo(Decision.AdBreak)
        b.complete()
        assertThat(e.onInput(inputs[1], tiktok)).isEqualTo(Decision.Perform(Command.NEXT, GestureSpec.swipeUp, 24))
    }

    @Test fun noCountingInFirstSession() = runTest {
        val settings = FakeSettings(Settings(enabled = true, sessionCount = 1))
        val b = FakeAdBreaks()
        val e = engine(settings, b, AdsPolicy { AdsRules.active(settings.current().sessionCount, false, false, false) })
        repeat(40) { assertThat(e.onInput(media(KeyCodes.MEDIA_NEXT), tiktok)).isInstanceOf(Decision.Perform::class.java) }
        assertThat(b.state.commandsSinceBreak).isEqualTo(0)
        assertThat((e.onInput(media(KeyCodes.MEDIA_NEXT), tiktok) as Decision.Perform).untilBreak).isNull()
    }

    @Test fun extraAssignmentsAreNotCounted() = runTest {
        val b = FakeAdBreaks()
        val d = engine(breaks = b).onInput(media(KeyCodes.MEDIA_PLAY_PAUSE, PressType.LONG), tiktok)
        assertThat(d).isEqualTo(Decision.Assigned(Assignment.StartMika))
        assertThat(b.state.commandsSinceBreak).isEqualTo(0)
    }

    @Test fun commandNotSupportedByAppIsIgnored() = runTest {
        assertThat(engine().onCommand(Command.SLIDE_NEXT, tiktok)).isEqualTo(Decision.Ignore)
    }

    @Test fun everyProfileSupportsNextAndPrevious() {
        SupportedApps.profiles.forEach { (pkg, p) ->
            assertWithMessage(pkg).that(p.gestures.keys).containsAtLeast(Command.NEXT, Command.PREVIOUS)
        }
    }

    @Test fun quickMessageHasLengthLimit() {
        val long = "x".repeat(Assignment.QuickMessage.MAX_TEXT + 1)
        val r = runCatching { Assignment.QuickMessage("pkg", long) }
        assertThat(r.isFailure).isTrue()
    }
}
