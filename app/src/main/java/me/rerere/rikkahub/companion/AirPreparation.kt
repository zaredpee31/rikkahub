// SPDX-License-Identifier: AGPL-3.0
// Scheduling based on wine-fall/murmur@22d1df7 src/director/director.ts (MIT).
// 2027-01-01 AC: cancellable single-consumer audio parts, not a completed-job flag.
package me.rerere.rikkahub.companion

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

internal class AirPreparation<T : Any>(scope: CoroutineScope, produce: suspend ((T) -> Unit) -> Unit) {
    private val parts = Channel<T>(Channel.UNLIMITED)
    @Volatile var ready = false
        private set
    private val task = scope.launch {
        try {
            produce { part ->
                ensureActive()
                if (parts.trySend(part).isSuccess) ready = true
            }
        } catch (_: Exception) {
            ensureActive() // Failed production ends the stream, never the radio session.
        } finally {
            parts.close()
        }
    }.also { it.invokeOnCompletion { parts.close() } }
    suspend fun next(): T? = parts.receiveCatching().getOrNull()
    fun cancel() {
        task.cancel()
        parts.cancel()
        ready = false
    }
}
