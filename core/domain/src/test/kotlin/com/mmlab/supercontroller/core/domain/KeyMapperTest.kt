package com.mmlab.supercontroller.core.domain

import com.google.common.truth.Truth.assertThat
import com.mmlab.supercontroller.core.domain.control.ControlAction
import com.mmlab.supercontroller.core.domain.control.KeyMapper
import com.mmlab.supercontroller.core.domain.control.MediaKeyCodes
import org.junit.Test

class KeyMapperTest {
    @Test fun nextMapsToNextVideo() = assertThat(KeyMapper.map(MediaKeyCodes.NEXT, reversed = false)).isEqualTo(ControlAction.NEXT_VIDEO)

    @Test fun previousMapsToPreviousVideo() = assertThat(KeyMapper.map(MediaKeyCodes.PREVIOUS, reversed = false)).isEqualTo(ControlAction.PREVIOUS_VIDEO)

    @Test fun playPauseKeysAllToggle() {
        listOf(MediaKeyCodes.PLAY_PAUSE, MediaKeyCodes.PLAY, MediaKeyCodes.PAUSE).forEach {
            assertThat(KeyMapper.map(it, reversed = false)).isEqualTo(ControlAction.TOGGLE_PLAY)
            assertThat(KeyMapper.map(it, reversed = true)).isEqualTo(ControlAction.TOGGLE_PLAY)
        }
    }

    @Test fun reverseSwapsNextAndPrevious() {
        assertThat(KeyMapper.map(MediaKeyCodes.NEXT, reversed = true)).isEqualTo(ControlAction.PREVIOUS_VIDEO)
        assertThat(KeyMapper.map(MediaKeyCodes.PREVIOUS, reversed = true)).isEqualTo(ControlAction.NEXT_VIDEO)
    }

    @Test fun unknownKeyIsIgnored() = assertThat(KeyMapper.map(24, reversed = false)).isNull()

    @Test fun longPressCountsOnce() {
        assertThat(KeyMapper.isPress(isActionDown = true, repeatCount = 0)).isTrue()
        assertThat(KeyMapper.isPress(isActionDown = true, repeatCount = 3)).isFalse()
        assertThat(KeyMapper.isPress(isActionDown = false, repeatCount = 0)).isFalse()
    }

    @Test fun onlySwipesConsumeBalance() {
        assertThat(ControlAction.NEXT_VIDEO.isScroll).isTrue()
        assertThat(ControlAction.PREVIOUS_VIDEO.isScroll).isTrue()
        assertThat(ControlAction.TOGGLE_PLAY.isScroll).isFalse()
    }
}
