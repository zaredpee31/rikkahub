package me.rerere.rikkahub.companion

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime

class RadioPolicyTest {
    @Test fun timeAnchors() {
        val date = LocalDateTime.of(2026, 12, 24, 0, 0)
        fun key(h: Int, m: Int) = OnAirPolicy.anchor(date.withHour(h).withMinute(m))
        assertNull(key(5,59)); assertNotNull(key(6,0)); assertNull(key(10,0))
        assertNull(key(11,29)); assertNotNull(key(11,30)); assertNull(key(14,0))
        assertNull(key(21,59)); assertNotNull(key(22,0)); assertNull(key(1,0))
        assertEquals(key(23,59), OnAirPolicy.anchor(date.plusDays(1)))
    }
    @Test fun schedule() {
        assertFalse(OnAirPolicy.music(0)); assertFalse(OnAirPolicy.music(1)); assertTrue(OnAirPolicy.music(2))
        assertEquals("上午", OnAirPolicy.scene(5)); assertEquals("下午", OnAirPolicy.scene(12))
        assertEquals("晚上", OnAirPolicy.scene(18)); assertEquals("深夜", OnAirPolicy.scene(23))
    }
}
