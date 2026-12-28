package me.rerere.rikkahub.companion

import kotlinx.coroutines.*
import kotlin.random.Random

internal class RadioProblem(reason: String) : Exception(reason)

// Only actual host playback counts, never time spent waiting, paused or on music.
internal class HostClock {
    private var played = 0L
    fun add(ms: Long) { played += ms.coerceAtLeast(0L) }
    fun reset() { played = 0L }
    fun due(blend: String) = played >= when (blend) {
        "more_music" -> 180_000L
        "more_talk" -> 300_000L
        else -> 240_000L
    }
}

// Murmur Director: the voice queue, music preparation and planner run independently.
// Only this loop owns speech. A new interjection cancels its scope including pending synthesis.
internal class RadioAir(
    private val host: CoroutineScope, private val program: RadioProgram,
    private val stock: RadioStock, private val speech: RadioVoice, private val audio: RadioMix,
    private val generate: suspend (String) -> String, private val state: (String) -> Unit,
    private val spoken: (String?) -> Unit, private val finish: () -> Unit
) {
    private val memory get() = program.memory
    private val clock = HostClock()
    private var lastSong: Tune? = null
    private var ride = 0
    private suspend fun say(text: String, status: String, cached: AirClip? = null, guard: () -> Boolean = { true }, onAir: () -> Unit = {}): Boolean {
        state(if (cached == null && !speech.ready(text)) "正在合成语音…" else status)
        var began = false
        var start = 0L
        try {
            val ok = speech.play(text, cached, guard) {
                state(status)
                start = android.os.SystemClock.elapsedRealtime()
                audio.volume(host, true); spoken(text); began = true; onAir()
            }
            host.ensureActive()
            if (ok && began) clock.add(android.os.SystemClock.elapsedRealtime() - start)
            if (!ok && guard() && cached == null) {
                throw RadioProblem(if (began) "语音播放中断，点播放重试" else "语音未能播放，点播放重试")
            }
            return ok && began
        } finally {
            if (host.isActive && began) { spoken(null); audio.volume(host, false) }
        }
    }
    suspend fun farewell() {
        stock.bye?.let { say(it.text, "收播中…", it.clip) }
        host.ensureActive(); finish()
    }
    suspend fun reply(answer: Direction) {
        if (!memory.settings.music) audio.close()
        if (answer.action == "end_confirmed") {
            if (stock.bye == null) say(answer.text, "收播中…")
            farewell(); return
        }
        say(answer.text, "回你的话")
    }
    suspend fun repeatLine(text: String) { say(text, program.label.ifBlank { "重播" }) }
    private suspend fun gap() { delay((memory.settings.gap * 1000).toLong()) }
    private suspend fun opening() {
        if (!stock.opening) return
        state("准备节目…")
        if (!program.owesSong) program.crossed(host, "")
        while (!audio.live && !program.owesSong) {
            val head = program.peek()
            if (head != null && speech.ready(head.text)) break
            val held = stock.next() ?: break
            say(held.text, "开场", held.clip) { program.heard("主持", held.text) }
            gap()
        }
        stock.ready()
    }
    private suspend fun onMusic() {
        val song = audio.current ?: return
        if (song != lastSong) {
            lastSong = song
            clock.reset()
            ride = if (Random.nextBoolean()) Random.nextInt(8000,12001) else 0
            program.crossed(host, song.label)
            val intro = program.intro(song)
            if (!program.away && intro.isNotBlank() && program.markAnnounced(song)) {
                // A handover invalidates just this intro, not the whole broadcast.
                coroutineScope {
                    val voice = launch {
                        say(intro, song.label, guard = { audio.current == song && audio.remaining() > 5000 }) {
                            program.heard("主持", intro)
                        }
                    }
                    while (voice.isActive && audio.current == song) delay(60)
                    voice.cancelAndJoin()
                }
                if (audio.current != song) return
            }
        }
        state(song.label)
        if (!program.away && ride > 0 && audio.current == song && audio.remaining() in 1..ride) {
            ride = 0
            val head = program.peek()
            if (head != null && speech.ready(head.text)) point(head)
        }
        delay(120)
    }
    private suspend fun point(line: RadioProgram.Line) {
        say(line.text, program.label) {
            program.aired(line)
            if (line.last) {
                // Preload the next point while the current voice is still playing.
                if (!memory.settings.music || (!program.listenerRequest() && !clock.due(memory.settings.blend))) {
                    program.crossed(host, "")
                } else program.prime(host, audio.current)
            }
            stock.replenish(host, speech, generate)
        }
    }
    private suspend fun songBoundary() {
        val prefs = memory.settings
        if (prefs.music && (program.listenerRequest() || clock.due(prefs.blend))) {
            state("音乐准备中…")
            val next = program.atBreak()
            if (next != null) {
                val song = withTimeoutOrNull(8000L) { program.attempts(next).firstOrNull { audio.start(it) } }
                if (song != null) program.started(host, song)
            }
        }
        program.crossed(host, audio.track)
    }
    private suspend fun nextLine(): RadioProgram.Line = coroutineScope {
        val next = async { radioAttempt { program.next(host) } }
        if (!next.isCompleted) {
            state("正在准备下一段…")
            withTimeoutOrNull(3500L) { next.join() }
            if (!next.isCompleted) stock.reserve()?.let { spare ->
                say(spare.text, "节目间隙", spare.clip) { program.heard("主持", spare.text) }
            }
        }
        state("正在准备口播…")
        withTimeoutOrNull(26_000L) { next.await() } ?: kotlin.run {
            val reason = if (next.isCompleted) "口播稿生成失败" else "口播稿等待超时"
            next.cancel()
            throw RadioProblem("$reason，点播放重试")
        }
    }
    suspend fun run() {
        opening()
        while (currentCoroutineContext().isActive) {
            if (audio.live) { onMusic(); continue }
            if (audio.switching) { delay(100); continue }
            lastSong = null
            if (program.owesSong) { songBoundary(); continue }
            if (program.away) {
                state("暂离 · 音乐陪伴")
                if (memory.settings.music) {
                    program.prime(host,null)
                    val song = program.takeOpening()
                    if (song != null && audio.start(song)) program.started(host,song)
                }
                delay(1000); continue
            }
            val line = program.peek() ?: nextLine()
            point(line)
            gap()
        }
    }
}
