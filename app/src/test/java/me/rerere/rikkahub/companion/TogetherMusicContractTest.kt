package me.rerere.rikkahub.companion

import org.junit.Assert.*
import org.junit.Test

class TogetherMusicContractTest {
    @Test fun idleNeverSharesMusicOrPlays() {
        val state = TogetherState()
        assertFalse(state.enabled)
        assertFalse(state.playing)
        assertNull(state.song)
    }
    @Test fun missingSelectionIsSafe() {
        assertNull(TogetherState(index = 4).song)
        assertNull(TogetherState(index = -1).song)
    }
}
