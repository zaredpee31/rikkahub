package me.rerere.rikkahub.companion

import kotlinx.coroutines.*
import kotlin.random.Random

// Murmur Director: the voice queue, music preparation and planner run independently.
// Only this loop owns speech. A new interjection cancels its scope including pending synthesis.
internal class RadioAir(
    private val host: CoroutineScope, private val program: RadioProgram,
    private val stock: RadioStock, private val speech: RadioVoice, private val audio: RadioMix,
    private val generate: suspend (String) -> String, private val state: (String) -> Unit,
    private val spoken: (String?) -> Unit, private val finish: () -> Unit
) {
    private val memory get() = program.memory
    private var failures = 0
    private var lastSong: Tune? = null
    private var ride = 0
    private var talkPoints = 0
    private var extra = false
    private suspend fun say(text: String, status: String, cached: AirClip? = null, guard: () -> Boolean = { true }, onAir: () -> Unit = {}): Boolean {
        state(status)
        var began = false
        try {
            val ok = speech.play(text, cached, guard) {
                audio.volume(host, true); spoken(text); began = true; onAir()
            }
            host.ensureActive()
            if (ok) failures = 0 else if (guard() && ++failures >= 3) error("语音连续失败")
            return began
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
        val allowFirstSong = program.label.isEmpty() && memory.settings.music
        state("准备节目…")
        if (allowFirstSong) program.prime(host, null)
        program.crossed(host, "")
        val deadline = android.os.SystemClock.elapsedRealtime() + 45000L
        while (stock.opening && !audio.live && android.os.SystemClock.elapsedRealtime() < deadline) {
            val head = program.peek()
            if (head != null && speech.ready(head.text)) break
            val held = stock.next()
            if (held != null) {
                say(held.text, "开场", held.clip) { program.heard("主持", held.text) }
                gap(); continue
            }
            if (!allowFirstSong || head != null || !program.preparing()) break
            val first = program.takeOpening()
            if (first != null) {
                state("音乐准备中…")
                val live = program.attempts(first).firstOrNull { audio.start(it) }
                if (live != null) program.started(host, live)
                break
            }
            delay(100)
        }
        stock.ready()
    }
    private suspend fun onMusic() {
        val song = audio.current ?: return
        if (song != lastSong) {
            lastSong = song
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
        val aired = say(line.text, program.label) {
            program.aired(line)
            stock.replenish(host, speech, generate)
        }
        if (!aired) program.skip(line)
    }
    private suspend fun songBoundary() {
        talkPoints++
        val prefs = memory.settings
        val skip = !prefs.music || (prefs.blend == "more_talk" && talkPoints % 2 == 1 && !program.forcedSong())
        state(if (skip) "准备下一段…" else "音乐准备中…")
        if (!prefs.music) { program.crossed(host, ""); return }
        val next = program.atBreak()
        if (!skip && next != null) {
            val song = program.attempts(next).firstOrNull { audio.start(it) }
            if (song != null) {
                program.started(host, song)
                extra = prefs.blend == "more_music"
            }
        }
        program.crossed(host, audio.track)
    }
    suspend fun run() {
        opening()
        var missed = 0
        while (currentCoroutineContext().isActive) {
            if (audio.live) { onMusic(); continue }
            if (audio.switching) { delay(100); continue }
            if (lastSong != null) {
                lastSong = null
                if (extra && memory.settings.music && !program.owesSong) {
                    extra = false
                    val song = program.takeOpening()
                    if (song != null && audio.start(song)) { program.started(host, song); continue }
                }
            }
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
            state(program.label.ifBlank { "准备节目…" })
            val line = radioAttempt { withTimeoutOrNull(120_000L) { program.next(host) } }
            host.ensureActive()
            if (line == null) {
                if (++missed >= 2) error("节目生成未完成")
                gap(); continue
            }
            missed = 0; point(line); gap()
        }
    }
}
