package com.mmlab.mechasm.core.domain

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.mmlab.mechasm.core.domain.control.BindingSource
import com.mmlab.mechasm.core.domain.control.Command
import com.mmlab.mechasm.core.domain.control.ControlEngine
import com.mmlab.mechasm.core.domain.control.ControlInput
import com.mmlab.mechasm.core.domain.control.ControlMethod
import com.mmlab.mechasm.core.domain.control.Decision
import com.mmlab.mechasm.core.domain.control.DefaultBindings
import com.mmlab.mechasm.core.domain.control.ForegroundApp
import com.mmlab.mechasm.core.domain.control.Gesture
import com.mmlab.mechasm.core.domain.control.GestureSpec
import com.mmlab.mechasm.core.domain.control.KeyCodes
import com.mmlab.mechasm.core.domain.control.PressType
import com.mmlab.mechasm.core.domain.control.SocialApp
import com.mmlab.mechasm.core.domain.control.SupportedApps
import com.mmlab.mechasm.core.domain.edition.Edition
import com.mmlab.mechasm.core.domain.repo.Settings
import kotlinx.coroutines.test.runTest
import org.junit.Test

class ControlEngineTest {
    private val tiktok = ForegroundApp { SocialApp.TIKTOK.packages.first() }
    private val unknown = ForegroundApp { "com.example.other" }

    private fun engine(settings: Settings = Settings(), balance: FakeBalance = FakeBalance(), owner: Boolean = false) = ControlEngine(
        FakeSettings(settings),
        balance,
        object : Edition {
            override val ownerUnlocked = owner
        },
        BindingSource { DefaultBindings.all },
    )

    private fun volume(p: PressType = PressType.SINGLE) = ControlInput(ControlMethod.VOLUME_BUTTONS, KeyCodes.VOLUME_DOWN.toString(), p)

    @Test fun pressBecomesGesture() = runTest {
        val e = engine()
        assertThat(e.onInput(volume(), tiktok)).isEqualTo(Decision.Perform(Command.NEXT, GestureSpec.swipeUp))
        assertThat(e.onInput(volume(PressType.DOUBLE), tiktok)).isEqualTo(Decision.Perform(Command.LIKE, GestureSpec.doubleCenterTap))
        assertThat(e.onInput(volume(PressType.TRIPLE), tiktok)).isEqualTo(Decision.Perform(Command.PREVIOUS, GestureSpec.swipeDown))
        assertThat(e.onInput(volume(PressType.LONG), tiktok)).isEqualTo(Decision.Perform(Command.PLAY_PAUSE, GestureSpec.centerTap))
    }

    @Test fun gestureSwitchesByForegroundApp() = runTest {
        val x = ForegroundApp { SocialApp.X.packages.first() }
        assertThat(engine().onInput(volume(), x)).isEqualTo(Decision.Perform(Command.NEXT, GestureSpec.postUp))
        assertThat((engine().onCommand(Command.LIKE, x) as Decision.Perform).gesture).isInstanceOf(Gesture.Click::class.java)
    }

    @Test fun ignoredInputsCostNothing() = runTest {
        val b = FakeBalance()
        val e = engine(balance = b)
        assertThat(e.onInput(volume(), unknown)).isEqualTo(Decision.Ignore)
        assertThat(e.onInput(ControlInput(ControlMethod.BLUETOOTH, "999"), tiktok)).isEqualTo(Decision.Ignore)
        assertThat(e.onCommand(Command.SEEK_BACK, tiktok)).isEqualTo(Decision.Ignore)
        assertThat(engine(Settings(enabled = false), b).onInput(volume(), tiktok)).isEqualTo(Decision.Ignore)
        assertThat(b.balance.value).isEqualTo(25)
    }

    /** الرصيد واحد لكل الطرق: الأمر 25 يُنفَّذ، والذي بعده يفتح الاستراحة. */
    @Test fun adBreakAfter25CommandsAcrossMethods() = runTest {
        val b = FakeBalance()
        val e = engine(balance = b)
        repeat(24) { assertThat(e.onInput(volume(), tiktok)).isInstanceOf(Decision.Perform::class.java) }
        assertThat(e.onCommand(Command.NEXT, tiktok)).isInstanceOf(Decision.Perform::class.java)
        assertThat(e.onInput(volume(), tiktok)).isEqualTo(Decision.AdBreak)
        b.refill()
        assertThat(e.onInput(volume(), tiktok)).isInstanceOf(Decision.Perform::class.java)
        assertThat(b.balance.value).isEqualTo(24)
    }

    @Test fun ownerEditionNeverSpends() = runTest {
        val b = FakeBalance(0)
        assertThat(engine(balance = b, owner = true).onInput(volume(), tiktok)).isInstanceOf(Decision.Perform::class.java)
        assertThat(b.balance.value).isEqualTo(0)
    }

    @Test fun everyAppCanScrollAndLike() {
        assertThat(SocialApp.entries).hasSize(7)
        SupportedApps.profiles.forEach { (pkg, g) ->
            assertWithMessage(pkg).that(g.keys).containsAtLeast(Command.NEXT, Command.PREVIOUS, Command.LIKE)
        }
    }
}
