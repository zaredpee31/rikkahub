package me.rerere.rikkahub.companion

import kotlinx.coroutines.*
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class AirPreparationTest {
    @Test fun firstPartNeedNotWaitForSecond() = runTest {
        val release = CompletableDeferred<Unit>()
        val job = AirPreparation<Int>(this) { send -> send(1); release.await(); send(2) }
        assertEquals(1, job.next()); assertTrue(job.ready); release.complete(Unit)
        assertEquals(2, job.next()); assertNull(job.next())
    }
    @Test fun failedIsNotReady() = runTest {
        val job = AirPreparation<Int>(this) { error("synthetic failure") }
        assertNull(job.next()); assertFalse(job.ready)
    }
    @Test fun cancelledDoesNotPlay() = runTest {
        val job = AirPreparation<Int>(this) { send -> send(1); delay(500); send(2) }
        yield(); job.cancel(); assertNull(job.next()); assertFalse(job.ready)
    }
    @Test fun laterFailureEndsStream() = runTest {
        val job = AirPreparation<Int>(this) { send -> send(1); error("second") }
        assertEquals(1, job.next()); assertNull(job.next())
    }
}
