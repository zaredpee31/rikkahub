package me.rerere.rikkahub.companion

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioContinuityTest {
    @Test fun shortOpenerCannotTriggerASong() {
        val clock = HostClock()
        clock.add(8_000)
        assertFalse(clock.due("more_music"))
        clock.add(172_000)
        assertTrue(clock.due("more_music"))
        assertFalse(clock.due("balanced"))
        clock.add(60_000)
        assertTrue(clock.due("balanced"))
        assertFalse(clock.due("more_talk"))
        clock.add(60_000)
        assertTrue(clock.due("more_talk"))
        clock.reset()
        assertFalse(clock.due("balanced"))
    }

    @Test fun musicAndBedRemainIndependentAcrossSessions() {
        var encoded = ""
        val memory = RadioMemory(null) { encoded = it }
        assertFalse(memory.settings.bed)
        memory.configure(StationPatch(bed = true))
        memory.configure(StationPatch(music = false))
        val restored = RadioMemory(encoded)
        assertTrue(restored.settings.bed)
        assertFalse(restored.settings.music)
        restored.configure(StationPatch(bed = false))
        assertFalse(restored.settings.bed)
        assertFalse(restored.settings.music)
    }
}
