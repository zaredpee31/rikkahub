// AC adapter for wine-fall/murmur@22d1df7 Director (MIT, assets/murmur-license.txt).
package me.rerere.rikkahub.companion

import com.dokar.quickjs.QuickJs
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.serialization.json.*

internal class RadioProblem(reason: String) : Exception(reason)

// One QuickJS instance per uninterrupted run. Promises return only numeric handles;
// Kotlin owns data, cancellation, paid work and the sole Android audio sink.
internal class MurmurTalk(
    private val host: CoroutineScope, private val program: RadioProgram,
    private val voice: RadioVoice, private val stock: RadioStock, private val source: String,
    private val status: (String) -> Unit,
) {
    data class Clip(val id: Int, val text: String, val audio: AirClip, val line: RadioProgram.Line?)
    private val events = Channel<Pair<Int, String>>(Channel.UNLIMITED)
    private val output = Channel<Clip?>(1)
    private val lines = mutableMapOf<Int, RadioProgram.Line>()
    private val clips = mutableMapOf<Int, Clip>()
    private var nextId = 0
    private var waiting = false
    private var stage = "正在准备节目…"
    private var problem: String? = null
    private var owner: Job? = null
    private var version = 0
    private var failed = 0
    private val progress get() = program.progress()
    private fun update(value: String) { stage = value; if (waiting) status(value) }
    private fun post(value: String) { events.trySend(version to value) }
    suspend fun run(block: suspend () -> Unit) = coroutineScope {
        val js = QuickJs.create(Dispatchers.Default)
        try {
            js.evaluate<Boolean>("(function(){\n" + source + "\n})(); true")
            val openers = stock.available()
            openers.forEachIndexed { i, line -> clips[-i-1] = Clip(-i-1, line.text, line.clip, null) }
            post("{kind:'boot',stock:${openers.indices.map { -it-1 }},progress:$progress}")
            val pump = launch {
                for ((epoch, event) in events) {
                    ensureActive()
                    if (epoch != version) continue
                    js.evaluate<Boolean>("globalThis.acStep($event)")
                    val tasks = radioJson.parseToJsonElement(js.evaluate<String>("globalThis.acDrain()")).jsonArray
                    for (item in tasks) {
                        if (epoch != version) break
                        val command = item.jsonObject
                        val value = command.getValue("value").jsonPrimitive.int
                        val id = command["id"]?.jsonPrimitive?.int
                        val kind = command.getValue("kind").jsonPrimitive.content
                        if (kind == "clip") {
                            val clip = clips.remove(value)
                            if (value > 0) lines.remove(value)
                            check(value == 0 || clip != null)
                            output.send(clip)
                        } else {
                            val ticket = checkNotNull(id)
                            val token = version
                            val batch = owner ?: Job(host.coroutineContext.job).also { owner = it }
                            CoroutineScope(coroutineContext + batch).launch {
                                val result = try {
                                    when (kind) {
                                        "plan" -> {
                                            update("正在准备节目提纲…")
                                            val run = program.prepare(host)
                                            "{next:${run.next},opened:${run.opened},beats:[${run.id.beats.first},${run.id.beats.last}],outline:${run.plan.points.indices.toList()}}"
                                        }
                                        "script" -> {
                                            update("正在写口播稿…")
                                            val draft = program.draft(value)
                                            ensureActive()
                                            draft.map { line -> (++nextId).also { lines[it] = line } }.toString()
                                        }
                                        "render" -> {
                                            update("正在合成语音…")
                                            val line = lines.getValue(value)
                                            val audio = voice.render(line.text) ?: throw RadioProblem("语音合成失败，点播放重试")
                                            ensureActive()
                                            clips[value] = Clip(value, line.text, audio, line)
                                            value.toString()
                                        }
                                        else -> error("Unknown Murmur request")
                                    }
                                } catch (e: Exception) {
                                    ensureActive()
                                    if (kind == "render") lines.remove(value)
                                    val phase = when (kind) {
                                        "plan" -> "节目提纲"
                                        "script" -> "口播稿"
                                        else -> "语音合成"
                                    }
                                    problem = when (e) {
                                        is RadioRequestFailure -> "$phase · ${e.category} · ${e.seconds}秒"
                                        is RadioProblem -> e.message
                                        else -> "$phase · 本地准备失败"
                                    }
                                    "null"
                                }
                                ensureActive()
                                if (token == version) post("{kind:'resolve',id:$ticket,result:$result}")
                            }
                        }
                    }
                }
            }
            try { block() } finally { withContext(NonCancellable) { pump.cancelAndJoin() } }
        } finally {
            owner?.cancel(); events.cancel(); output.cancel(); js.close()
        }
    }
    fun prefetch() = post("{kind:'prefetch'}")
    suspend fun next(ride: Boolean = false): Clip? {
        val epoch = version
        waiting = true
        if (!ride) status(stage)
        try {
            post(if (ride) "{kind:'ride'}" else "{kind:'next'}")
            val clip = output.receive()
            if (epoch != version) return null
            if (clip == null && !ride) {
                // Skip a failed beat when its siblings are already queued; never loop buying new drafts.
                if (lines.isEmpty() || ++failed > 1) throw RadioProblem(problem ?: "口播未能准备好，点播放重试")
            }
            if (clip != null) { failed = 0; problem = null }
            return clip
        } finally { waiting = false }
    }
    fun aired(clip: Clip, refill: Boolean) {
        if (clip.line == null) stock.next() else {
            stock.ready()
            clips.keys.removeAll { it < 0 }
        }
        post("{kind:'aired',id:${clip.id},refill:$refill}")
    }
    fun discard() {
        version++; owner?.cancel(); owner = null
        clips.clear(); lines.clear(); failed = 0; problem = null
        while (output.tryReceive().isSuccess) { /* release stale clips */ }
        if (waiting) output.trySend(null)
        post("{kind:'discard',progress:$progress}")
    }
}
