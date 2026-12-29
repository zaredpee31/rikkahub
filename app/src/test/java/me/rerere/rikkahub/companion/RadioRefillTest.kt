package me.rerere.rikkahub.companion

import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RadioRefillTest {
    @Test fun slowOutlineAndScriptShareOneJob() = runTest {
        var calls = 0
        val stages = mutableListOf<String>()
        val fill = RadioRefill { _, stage ->
            calls++
            stage(RadioStage.OUTLINE)
            delay(75_000)
            stage(RadioStage.SCRIPT)
            delay(38_000)
        }
        fill.start(this)
        runCurrent()
        fill.start(this)
        fill.await(this, { stages.add(it) }, null)
        assertEquals(113_000L, currentTime)
        assertEquals(1, calls)
        assertEquals(listOf(RadioStage.OUTLINE.waiting, RadioStage.SCRIPT.waiting), stages)
    }

    @Test fun bridgeDoesNotCancelOrCoverLiveStatus() = runTest {
        val events = mutableListOf<String>()
        val fill = RadioRefill { _, stage -> delay(4_000); stage(RadioStage.SCRIPT); delay(40_000) }
        fill.await(this, { events.add(it) }) {
            assertEquals(3500L, currentTime)
            events.add("start"); delay(8_000); events.add("end")
        }
        assertEquals(listOf(RadioStage.OUTLINE.waiting, "start", "end", RadioStage.SCRIPT.waiting), events)
        assertEquals(44_000L, currentTime)
    }

    @Test fun fastDraftDoesNotUseStock() = runTest {
        val fill = RadioRefill { _, _ -> delay(700) }
        fill.await(this, {}) { fail("稿已就绪") }
        assertEquals(700L, currentTime)
    }

    @Test fun completedFailureIsReportedOnceAndManualRetryWorks() = runTest {
        var attempts = 0
        val fill = RadioRefill { _, stage ->
            stage(RadioStage.SCRIPT)
            if (++attempts == 1) error("private detail")
        }
        fill.start(this); runCurrent()
        val failure = runCatching { fill.await(this, {}, null) }.exceptionOrNull()
        assertTrue(failure is RadioProblem)
        assertEquals("口播稿请求失败，点播放重试", failure?.message)
        assertEquals(1, attempts)
        fill.await(this, {}, null)
        assertEquals(2, attempts)
    }

    @Test fun interruptDiscardsStaleWorkAndHostStopAllowsResume() = runTest {
        var calls = 0
        var published = 0
        val fill = RadioRefill { _, _ -> calls++; delay(75_000); published++ }
        fill.start(this); runCurrent(); fill.cancel()
        val host = launch { fill.await(this, {}, null) }
        runCurrent(); host.cancelAndJoin()
        assertFalse(fill.busy)
        fill.await(this, {}, null)
        assertEquals(3, calls)
        assertEquals(1, published)
    }

    @Test fun invalidOutlineIsNotReportedAsNetworkError() = runTest {
        val fill = RadioRefill { _, _ -> throw RadioProblem("节目提纲不可用，点播放重试") }
        val failure = runCatching { fill.await(this, {}, null) }.exceptionOrNull()
        assertEquals("节目提纲不可用，点播放重试", failure?.message)
    }
}
