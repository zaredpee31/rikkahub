package me.rerere.rikkahub.companion

import android.content.Context
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect
import me.rerere.tts.model.PlaybackStatus
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.Serializable
import me.rerere.rikkahub.utils.stripMarkdown
import me.rerere.tts.controller.AudioPlayer
import me.rerere.tts.controller.TextChunker
import me.rerere.tts.controller.TtsSynthesizer
import me.rerere.tts.model.AudioFormat
import me.rerere.tts.model.TTSResponse
import me.rerere.tts.provider.TTSManager
import me.rerere.tts.provider.TTSProviderSetting
import java.io.*
import java.security.MessageDigest

internal typealias AirClip = List<TTSResponse>
@Serializable internal data class StockScript(val opener: List<String>, val farewell: String = "")
internal data class StockLine(val text: String, val clip: AirClip)

// Stock lives in the app's private cache, never in the conversation or the ordinary TTS queue.
internal class RadioStock(context: Context, owner: String) {
    private val root = File(context.cacheDir, "radio-voice-$owner")
    private var key = ""
    private val openers = ArrayDeque<StockLine>()
    var bye: StockLine? = null
        private set
    var opening = true
    private var refreshed = false
    suspend fun load(identity: String) {
        val fingerprint = MessageDigest.getInstance("SHA-256").digest(identity.toByteArray()).joinToString("") { "%02x".format(it) }
        if (key == fingerprint) return
        val lines = withContext(Dispatchers.IO) {
            root.mkdirs()
            read("open", fingerprint) to read("bye", fingerprint).firstOrNull()
        }
        key = fingerprint; openers.clear(); openers.addAll(lines.first); bye = lines.second; refreshed = false
    }
    fun next() = if (opening) openers.removeFirstOrNull() else null
    fun ready() { opening = false }
    fun reserve() = openers.removeFirstOrNull()
    private fun read(name: String, id: String): List<StockLine> = runCatching {
        DataInputStream(File(root, name).inputStream().buffered()).use { data ->
            check(data.readUTF() == id)
            List(data.readInt().also { check(it in 1..5) }) {
                val text = data.readUTF()
                val chunks = List(data.readInt().also { check(it in 1..12) }) {
                    val format = AudioFormat.valueOf(data.readUTF())
                    val rate = data.readInt().takeIf { it > 0 }
                    val bytes = ByteArray(data.readInt().also { check(it in 1..8_000_000) })
                    data.readFully(bytes); TTSResponse(bytes, format, rate)
                }
                StockLine(text, chunks)
            }
        }
    }.getOrDefault(emptyList())
    private suspend fun store(name: String, id: String, lines: List<StockLine>) = withContext(Dispatchers.IO) {
        if (lines.isEmpty()) return@withContext
        val tmp = File.createTempFile(name.padEnd(3, '_'), ".part", root)
        try {
            DataOutputStream(tmp.outputStream().buffered()).use { out ->
                out.writeUTF(id); out.writeInt(lines.size)
                for (item in lines) {
                    out.writeUTF(item.text); out.writeInt(item.clip.size)
                    for (part in item.clip) {
                        out.writeUTF(part.format.name); out.writeInt(part.sampleRate ?: 0)
                        out.writeInt(part.audioData.size); out.write(part.audioData)
                    }
                }
            }
            ensureActive(); check(tmp.renameTo(File(root, name)))
        } finally { tmp.delete() }
    }
    fun replenish(scope: CoroutineScope, speech: RadioVoice, generate: suspend (String) -> String) {
        if (refreshed || key.isEmpty()) return
        refreshed = true
        val id = key
        scope.launch {
            try {
                radioAttempt {
                    val old = withContext(Dispatchers.IO) { read("open", id).map { it.text } }
                    val needBye = bye == null || System.currentTimeMillis() - File(root,"bye").lastModified() >= 72 * HOUR_MS
                    val script = readRadioObject<StockScript>(generate("""
                        为以后开播或节目间隙准备五段可单独使用、相互独立的有趣小观察，每段几句，无标签。不要提时间、日期、季节、离开多久、重逢、以前的对话、歌曲或播放状态。不重复上次的措辞：$old。
                        ${if (needBye) "再写一句同样要求的收播告别语。" else "不写告别语。"}
                        只返回JSON：{"opener":["第一段","第二段","第三段","第四段","第五段"],"farewell":""}
                    """.trimIndent())) ?: return@radioAttempt
                    suspend fun render(text: String): StockLine? {
                        if (text.isBlank()) return null
                        return speech.render(text)?.let { StockLine(text, it) }
                    }
                    if (needBye) render(script.farewell)?.let { store("bye", id, listOf(it)); bye = it }
                    val lines = script.opener.filter { it.isNotBlank() }.distinct().take(5).mapNotNull { render(it) }
                    store("open", id, lines)
                }
            } finally { if (!isActive && key == id) refreshed = false }
        }
    }
}

internal class RadioVoice(
    context: Context, private val worker: CoroutineScope, manager: TTSManager,
    private val provider: TTSProviderSetting, speed: Float
) {
    private val player = AudioPlayer(context).also { it.setSpeed(speed) }
    private val synth = TtsSynthesizer(manager)
    private val slots = Semaphore(if (provider is TTSProviderSetting.SystemTTS) 1 else 2)
    // AC adaptation of Murmur director.ts: share one producer with the player per beat.
    private val pending = linkedMapOf<String, AirPreparation<TTSResponse>>()
    private var disposed = false
    var onSentence: (String) -> Unit = {}
    var progress = 0f
        private set
    private suspend fun produce(text: String, send: (TTSResponse) -> Unit) {
        val clean = text.stripMarkdown().trim()
        check(clean.isNotBlank() && !clean.contains("<tool_call") && !clean.contains("<trace"))
        for (chunk in TextChunker(160).split(clean)) {
            val part = slots.withPermit {
                currentCoroutineContext().ensureActive()
                val response = withTimeoutOrNull(20_000L) { synth.synthesize(provider, chunk) }
                checkNotNull(response).also { check(it.audioData.isNotEmpty()) }
            }
            currentCoroutineContext().ensureActive()
            send(part)
        }
    }
    suspend fun render(text: String): AirClip? = radioAttempt {
        val parts = mutableListOf<TTSResponse>()
        produce(text) { parts.add(it) }
        parts.takeIf { it.isNotEmpty() }
    }
    private fun prepare(text: String) = AirPreparation<TTSResponse>(worker) { emit -> produce(text, emit) }
    fun warm(text: String) {
        if (!disposed && text.isNotBlank()) pending.getOrPut(text) { prepare(text) }
    }
    fun ready(text: String) = pending[text]?.ready == true
    fun drop(texts: Collection<String>) { texts.forEach { pending.remove(it)?.cancel() } }
    suspend fun play(text: String, cached: AirClip? = null, guard: () -> Boolean, before: () -> Unit): Boolean {
        currentCoroutineContext().ensureActive()
        if (disposed || !guard()) return false
        val job = if (cached == null) pending.remove(text) ?: prepare(text) else null
        var started = false
        fun startedOnce() {
            if (!started) { started = true; before() }
        }
        return try {
            val units = TextChunker(160).split(text.stripMarkdown().trim())
            val total = cached?.size ?: units.size
            if (total == 0) throw RadioProblem("口播内容为空，点播放重试")
            for (i in 0 until total) {
                val item = cached?.get(i) ?: job?.next()
                    ?: throw RadioProblem(if (i == 0) "首片合成失败，点播放重试" else "后续语音合成失败，点播放重试")
                currentCoroutineContext().ensureActive()
                if (disposed || !guard()) return false
                progress = i.toFloat() / total
                val cues = RadioSentences.split(units.getOrNull(i)?.text.orEmpty())
                // Reuse the player's media clock. Never publish a pre-rendered or buffering clip.
                val completed = coroutineScope {
                    var emitted = 0
                    var lastMove = android.os.SystemClock.elapsedRealtime()
                    var position = 0L
                    val playback = async(start = CoroutineStart.UNDISPATCHED) { player.play(item) }
                    val observer = launch(start = CoroutineStart.UNDISPATCHED) {
                        player.playbackState.collect { frame ->
                            if (!disposed && frame.status == PlaybackStatus.Playing && frame.positionMs > 0L) {
                                if (frame.positionMs > position) {
                                    position = frame.positionMs
                                    lastMove = android.os.SystemClock.elapsedRealtime()
                                    startedOnce()
                                }
                                val portion = if (frame.durationMs > 0L) (frame.positionMs.toDouble() / frame.durationMs).coerceIn(0.0, 1.0) else 0.0
                                progress = (i + portion.toFloat()) / total
                                val count = RadioSentences.visible(cues, portion)
                                while (emitted < count) onSentence(cues[emitted++])
                            }
                        }
                    }
                    try {
                        while (!playback.isCompleted) {
                            if (android.os.SystemClock.elapsedRealtime() - lastMove > 10_000L) {
                                playback.cancelAndJoin()
                                return@coroutineScope false
                            }
                            delay(80L)
                        }
                        playback.await()
                        ensureActive()
                        startedOnce()
                        while (emitted < cues.size) onSentence(cues[emitted++])
                        true
                    } finally { observer.cancel() }
                }
                if (!completed) return false
            }
            true
        } catch (e: CancellationException) { throw e }
        catch (e: RadioProblem) { throw e }
        catch (_: Exception) { false }
        finally { job?.cancel(); progress = 0f; onSentence("") }
    }
    fun dispose() {
        if (disposed) return
        disposed = true
        pending.values.forEach { it.cancel() }; pending.clear()
        player.stop(); player.release()
    }
}
