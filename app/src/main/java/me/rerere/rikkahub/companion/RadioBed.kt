package me.rerere.rikkahub.companion

import android.content.Context
import android.media.MediaPlayer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.random.Random

// Murmur 22d1df7 audio/engine + audio/bed. Two rotating FreePD streams,
// independent of the featured player, TTS and the program generation job.
internal class RadioBed(
    app: Context, owner: String, private val scope: CoroutineScope,
    private val cache: RadioCache, private val library: () -> List<Tune>
) {
    private val prefs = app.getSharedPreferences("radio_$owner", Context.MODE_PRIVATE)
    private val tracks by lazy { runCatching { library().filter { bedTrack(it.name) } }.getOrDefault(emptyList()) }
    private var current: Slot? = null
    private var next: Slot? = null
    private var cacheScope: CoroutineScope? = null
    private var loading: Job? = null
    private var loop: Job? = null
    private var cursor = -1
    private var offset = -1
    private var master = 0f
    private var covered = false
    private var running = false
    private var misses = 0

    private class Slot(val tune: Tune) {
        val player = MediaPlayer()
        val prepared = CompletableDeferred<Boolean>()
        var done = false
        var started = false
        var fraction = 0f
        var lastGain = -1f
        fun remaining(): Int = runCatching {
            if (player.duration > 0) player.duration - player.currentPosition else Int.MAX_VALUE
        }.getOrDefault(Int.MAX_VALUE)
        fun applyGain(master: Float) {
            val volume = master * fraction
            if (lastGain == volume || done) return
            try {
                player.setVolume(volume, volume)
                lastGain = volume
            } catch (_: Exception) { done = true }
        }
        fun play() {
            if (done) return
            try { player.start(); started = true } catch (_: Exception) { done = true }
        }
        fun pause() {
            if (started && !done) runCatching { player.pause() }.onFailure { done = true }
        }
        fun close() { done = true; player.release() }
    }

    private fun prepare() {
        if (loading?.isActive == true || next != null || tracks.isEmpty()) return
        if (cursor < 0) {
            val saved = prefs.getString("bed_track", null)
            val i = tracks.indexOfFirst { it.path == saved }
            cursor = if (i >= 0) i else Random.nextInt(tracks.size)
            if (i >= 0) offset = prefs.getInt("bed_ms", -1)
        }
        val song = tracks[cursor]
        cursor = (cursor + 1) % tracks.size
        val seek = offset
        offset = 0
        loading = scope.launch {
            if (misses > 0) delay(if (misses < 3) 250L else 5000L)
            val slot = runCatching { Slot(song) }.getOrNull()
            if (slot == null) { misses++; return@launch }
            try {
                val p = slot.player
                p.setOnPreparedListener { slot.prepared.complete(true) }
                p.setOnCompletionListener { slot.done = true }
                p.setOnErrorListener { _, _, _ -> slot.done = true; slot.prepared.complete(false); true }
                val source = cache.source(song)
                p.setDataSource(source)
                p.prepareAsync()
                if (withTimeoutOrNull(12000) { slot.prepared.await() } != true || slot.done) return@launch
                currentCoroutineContext().ensureActive()
                val limit = (p.duration - 10000).coerceAtLeast(1)
                val pos = if (seek in 0 until limit) seek else Random.nextInt(limit)
                if (pos > 0) p.seekTo(pos)
                slot.applyGain(0f)
                if (!slot.done) {
                    next = slot; misses = 0
                    cacheScope?.let { worker ->
                        cache.prefetch(worker, tracks[cursor])
                        if (!source.startsWith("/")) cache.prefetch(worker, song)
                    }
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { /* Another track on the next tick; never stop speech. */ }
            finally { if (next !== slot) { slot.close(); misses++ } }
        }
    }

    private fun tick() {
        master = step(master, if (covered) 0f else GAIN, GAIN / STEPS)
        if (current?.done == true) { current?.close(); current = null }
        if (next?.done == true) { next?.close(); next = null }
        if (current == null) {
            current = next; next = null
            current?.let {
                if (!it.started) it.play()
                if (!it.started) return
            }
        }
        val a = current
        val left = a?.remaining() ?: 0
        if (left <= 16000) prepare()
        if (a == null) { master = 0f; return }
        val b = next
        if (b != null && (left <= FADE_MS || b.started)) {
            if (!b.started) b.play()
            if (!b.done) {
                b.fraction = step(b.fraction, 1f, 1f / STEPS)
                b.applyGain(master)
                a.fraction = 1f - b.fraction
                a.applyGain(master)
                if (b.fraction >= 1f) { a.close(); current = b; next = null }
                return
            }
        }
        a.fraction = step(a.fraction, 1f, 1f / STEPS)
        a.applyGain(master)
    }

    val audibleTitle: String get() = if (running && master > 0f)
        current?.takeIf { it.started && !it.done }?.tune?.label.orEmpty() else ""
    fun featured(playing: Boolean) { covered = playing }
    fun resume(playing: Boolean) {
        covered = playing
        if (running) return
        running = true
        cacheScope = CoroutineScope(scope.coroutineContext + kotlinx.coroutines.SupervisorJob(scope.coroutineContext[Job]))
        current?.let { if (it.started) it.play() }
        next?.let { if (it.started) it.play() }
        loop = scope.launch {
            while (isActive) {
                tick()
                delay(TICK_MS)
            }
        }
    }
    fun pause() {
        if (!running) return
        running = false
        cacheScope?.coroutineContext?.get(Job)?.cancel(); cacheScope = null
        loop?.cancel(); loop = null
        loading?.cancel(); loading = null
        current?.pause(); next?.pause()
        val slot = current ?: return
        if (!slot.started || slot.done) return
        val pos = runCatching { slot.player.currentPosition }.getOrNull() ?: return
        prefs.edit().putString("bed_track", slot.tune.path).putInt("bed_ms", pos).apply()
    }
    fun release() {
        pause()
        current?.close(); current = null
        next?.close(); next = null
        master = 0f; cursor = -1; offset = -1; misses = 0
    }
    companion object {
        const val FADE_MS = 1500
        private const val TICK_MS = 30L
        private const val STEPS = 50
        private const val GAIN = 0.14f
        fun bedTrack(name: String) = name.startsWith("Chill ") || name.startsWith("Ambient ") ||
            name in listOf("Infinite Peace", "Kalimba Relaxation Music", "Study and Relax", "Calm Sketch for Piano")
        private fun step(value: Float, target: Float, by: Float) = if (value < target)
            (value + by).coerceAtMost(target) else (value - by).coerceAtLeast(target)
    }
}
