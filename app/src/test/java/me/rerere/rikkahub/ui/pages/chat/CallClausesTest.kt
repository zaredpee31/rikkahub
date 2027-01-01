package me.rerere.rikkahub.ui.pages.chat

import org.junit.Assert.*
import org.junit.Test

class CallClausesTest {
    @Test fun firstClauseBeforeFinish() {
        val c = CallClauses()
        assertEquals(listOf("嗯，我在听呢，"), c.drain("嗯，我在听呢，你"))
        assertEquals(listOf("你说。"), c.drain("嗯，我在听呢，你说。"))
        assertTrue(c.drain("嗯，我在听呢，你说。", true).isEmpty())
    }
    @Test fun noTagsOrPartialThought() {
        val c = CallClauses()
        for (s in listOf("<", "<thi", "<think>不读。", "<think>不读。</think>[表情:抱抱]好")) assertTrue(c.drain(s).isEmpty())
        assertEquals(listOf("好。"), c.drain("<think>不读。</think>[表情:抱抱]好。<trace lock>不读。"))
        assertTrue(c.drain("好。<tool_call>不读。", true).isEmpty())
    }
    @Test fun noReplayOnRetry() {
        val c = CallClauses()
        assertEquals(listOf("好。"), c.drain("好。"))
        assertTrue(c.drain("另外一句。", true).isEmpty())
        assertEquals(listOf("接着说"),c.drain("好。接着说", true))
    }
    @Test fun truncationIsLocal() {
        val all = listOf("system") + (1..15).flatMap { listOf("u$it", "a$it") }
        val small = callWindow(all, { it == "system" }, { it.startsWith("u") })
        assertEquals(31, all.size); assertEquals(25, small.size); assertEquals("u4", small[1]); assertEquals("system", small.first())
    }
    @Test fun unsafeSpeakerCannotInterrupt() {
        assertFalse(liveDuplex(false,false)); assertTrue(liveDuplex(true,false)); assertTrue(liveDuplex(false,true))
    }
}
