package me.rerere.rikkahub.companion

import kotlinx.coroutines.*

internal class RadioProblem(reason: String) : Exception(reason)

internal enum class RadioStage(val waiting: String, val failure: String) {
    OUTLINE("正在准备节目提纲…", "节目提纲请求失败"),
    SCRIPT("正在写口播稿…", "口播稿请求失败")
}

// Confined to the director thread. The host owns the producer, not the UI waiter.
// A successful fill publishes directly into RadioProgram's buffer. Keep a failed
// result until the foreground has seen it instead of silently buying another fill.
internal class RadioRefill(
    private val fill: suspend (CoroutineScope, (RadioStage) -> Unit) -> Unit
) {
    private class Ticket {
        lateinit var job: Deferred<RadioProblem?>
        var stage = RadioStage.OUTLINE
        var report: ((String) -> Unit)? = null
        fun update(value: RadioStage) {
            stage = value
            report?.invoke(value.waiting)
        }
    }
    private var pending: Ticket? = null
    val busy get() = pending?.job?.isActive == true

    private fun ticket(host: CoroutineScope): Ticket {
        pending?.takeUnless { it.job.isCancelled }?.let { return it }
        val t = Ticket()
        t.job = host.async(start = CoroutineStart.LAZY) {
            try {
                fill(host, t::update)
                ensureActive()
                if (pending === t) pending = null
                null
            } catch (e: RadioProblem) {
                e
            } catch (_: Exception) {
                // Propagate host cancellation; an upstream timeout alone is a request failure.
                ensureActive()
                RadioProblem("${t.stage.failure}，点播放重试")
            }
        }
        pending = t
        t.job.start()
        return t
    }

    fun start(host: CoroutineScope) { ticket(host) }

    suspend fun await(host: CoroutineScope, state: (String) -> Unit, bridge: (suspend () -> Unit)?) {
        val t = ticket(host)
        try {
            if (!t.job.isCompleted) {
                t.report = state
                state(t.stage.waiting)
                // Only time the decision to air a spare. Never cancel the script for being slow.
                if (bridge != null) {
                    withTimeoutOrNull(3500L) { t.job.join() }
                    if (!t.job.isCompleted) {
                        t.report = null
                        bridge()
                        if (!t.job.isCompleted) {
                            t.report = state
                            state(t.stage.waiting)
                        }
                    }
                }
            }
            val problem = t.job.await()
            currentCoroutineContext().ensureActive()
            if (pending === t) pending = null
            if (problem != null) throw problem
        } finally {
            t.report = null
        }
    }

    fun cancel() {
        val old = pending
        pending = null
        old?.report = null
        old?.job?.cancel()
    }
}
