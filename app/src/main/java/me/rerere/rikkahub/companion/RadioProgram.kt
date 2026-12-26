package me.rerere.rikkahub.companion

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime

// One program per outline; one model call per point, not per spoken beat.
internal class RadioProgram(
    val desk: RadioDesk,
    private val generate: suspend (String, Boolean) -> String,
    private val canSearch: suspend () -> Boolean,
    private val search: suspend () -> List<String>,
    private val library: () -> List<Tune>,
    private val lastAnchor: () -> String?,
    private val fired: (String) -> Unit,
    private val catalog: suspend (String) -> List<Tune> = { emptyList() }
) {
    private val history = ArrayDeque<String>()
    private var said = 0
    private var returning = false
    private var afterSong = ""
    private var newsTask: kotlinx.coroutines.Job? = null
    private var retryAt = 0L
    private var web = false
    private var prepared: Airing? = null
    private var request: Pair<Show, String?>? = null
    private val buffer = ArrayDeque<Line>()
    private val queue = ArrayDeque<Tune>()
    private var explicit = false
    private var generation = 0
    private var musicVersion = 0
    private var ahead: Deferred<Unit>? = null
    private var planning: Deferred<Unit>? = null
    private var picking: Deferred<Unit>? = null
    private var liveTune: Tune? = null
    private var pickedFor: TrackNote? = null
    data class Line(val text: String, val anchor: String?, val index: Int, val last: Boolean)
    val label get() = desk.current?.label.orEmpty()
    val owesSong get() = boundary
    private var boundary = false
    private fun transcript() = history.joinToString("\n")
    fun heard(who: String, text: String) {
        history.addLast("$who：$text")
        while (history.size > 12) history.removeFirst()
    }
    private fun refresh(scope: CoroutineScope) {
        if (!web || newsTask?.isActive == true || !desk.refreshDue || System.currentTimeMillis() < retryAt) return
        newsTask = scope.launch {
            try {
                radioAttempt {
                    val docs = search()
                    if (docs.isEmpty() || !canSearch()) return@radioAttempt
                    val raw = generate(RadioCopy.research(docs, desk.avoidTitles()), true)
                    val candidates = readRadioObject<Bulletin>(raw)?.topics.orEmpty()
                    val now = LocalDate.now()
                    val dates = setOf(now.toString(), now.minusDays(1).toString())
                    currentCoroutineContext().ensureActive()
                    desk.merge(candidates.filter { it.source in 1..docs.size && it.date in dates })
                }
            } finally {
                if (currentCoroutineContext()[kotlinx.coroutines.Job]?.isActive == true && desk.refreshDue) {
                    retryAt = System.currentTimeMillis() + 6 * HOUR_MS
                }
            }
        }
    }
    private suspend fun make(req: Pair<Show, String?>?): Airing? {
        val songs = library().shuffled().take(80)
        return desk.plan(web, req?.first, req?.second) { a ->
            val raw = generate(RadioCopy.plan(a, songs), false)
            currentCoroutineContext().ensureActive()
            readRadioObject<Outline>(raw)
        }
    }
    private suspend fun active(): Airing {
        desk.current?.let { return it }
        planning?.takeIf { it.isActive }?.await()
        val wanted = request
        val next = prepared?.takeIf { it.id != Show.today || web } ?: make(wanted)
        currentCoroutineContext().ensureActive()
        prepared = null; request = null
        checkNotNull(next) { "栏目提纲不可用" }
        if (next.id == Show.record && !explicit) clearMusic()
        desk.install(next)
        return next
    }
    private suspend fun fill(scope: CoroutineScope) {
        if (buffer.isNotEmpty() || boundary) return
        web = canSearch()
        refresh(scope)
        val version = generation
        val run = active()
        if (run.next >= run.plan.points.size - 2 && prepared == null && planning?.isActive != true) {
            planning = scope.async {
                val plan = radioAttempt { make(null) }
                currentCoroutineContext().ensureActive()
                if (version == generation) prepared = plan
            }
        }
        if (!explicit) {
            val track = run.plan.points[run.next].track?.takeIf { run.id == Show.record && it.title.isNotBlank() }
            if (track != pickedFor) { clearMusic(); pickedFor = track }
            prime(scope, liveTune)
        }
        val anchor = if (!run.opened && run.next == 0) OnAirPolicy.anchor(LocalDateTime.now())?.takeUnless { it == lastAnchor() } else null
        val prompt = RadioCopy.point(run, said, desk.resumed, returning, afterSong, anchor, transcript())
        val limit = (run.id.beats.last - said).coerceAtLeast(1)
        for (attempt in 1..2) {
            val parts = readRadioObject<Parts>(generate(prompt, false))?.beats.orEmpty()
                .map { it.text.trim() }.filter { it.isNotEmpty() }.distinct().take(limit)
            currentCoroutineContext().ensureActive()
            if (version != generation) return
            if (parts.isEmpty()) continue
            parts.forEachIndexed { i, text -> buffer.addLast(Line(text, anchor.takeIf { i == 0 }, run.next, i == parts.lastIndex)) }
            returning = false; afterSong = ""
            return
        }
        error("口播格式无效")
    }
    suspend fun next(scope: CoroutineScope): Line {
        ahead?.takeIf { it.isActive }?.await()
        if (buffer.isEmpty()) fill(scope)
        return buffer.first()
    }
    fun aired(line: Line) {
        if (buffer.firstOrNull() !== line) return
        buffer.removeFirst()
        heard("主持", line.text)
        desk.opened()
        line.anchor?.let(fired)
        said++
        if (line.last) {
            desk.pointAired(line.index)
            boundary = true; said = 0
        }
    }
    fun crossed(scope: CoroutineScope, song: String) {
        boundary = false
        afterSong = song
        if (ahead?.isActive != true && buffer.isEmpty()) ahead = scope.async { radioAttempt { fill(scope) }; Unit }
    }
    fun interrupt() {
        buffer.clear(); returning = true; afterSong = ""
    }
    suspend fun reply(line: String, live: Tune?): Direction {
        web = canSearch()
        val prompt = RadioCopy.steer(line, label, live?.label.orEmpty(), transcript(), desk.eligible(Show.today, web), library().any { it.key != live?.key })
        val result = checkNotNull(readRadioObject<Direction>(generate(prompt, false)))
        currentCoroutineContext().ensureActive()
        check(result.text.isNotBlank())
        if (result.action == "request_program") {
            val id = Show.entries.find { it.name == result.program || it.title == result.program }
            if (id != null && desk.eligible(id, web)) {
                generation++; planning?.cancel(); ahead?.cancel(); prepared = null
                desk.install(null); said = 0; boundary = false; returning = false; buffer.clear()
                request = id to result.subject.trim().ifBlank { null }
                clearMusic()
            }
        }
        heard("小葵", line); heard("主持", result.text)
        return result
    }
    private fun clearMusic() {
        musicVersion++; picking?.cancel(); queue.clear(); pickedFor = null; explicit = false
    }
    fun prime(scope: CoroutineScope, live: Tune?, hint: String = "") {
        if (hint.isNotBlank()) clearMusic()
        if (picking?.isActive == true || queue.isNotEmpty()) return
        val exact = pickedFor
        val version = musicVersion
        if (exact != null) {
            picking = scope.async {
                val query = listOf(exact.title, exact.artist).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ")
                val hits = if (query.length in 1..150 && '\n' !in query && "://" !in query) {
                    radioAttempt { catalog(query) }.orEmpty()
                } else emptyList()
                currentCoroutineContext().ensureActive()
                if (version != musicVersion) return@async
                val pick = resolveRadioSong(exact, hits, library(), live)
                if (pick != null) queue.addLast(pick)
            }
            return
        }
        val options = desk.choices(library(), live).take(80)
        if (options.isEmpty()) return
        if (options.size <= 2 && hint.isBlank()) {
            queue.addAll(options)
            return
        }
        picking = scope.async {
            val raw = radioAttempt { generate(RadioCopy.pick(options, label, hint), false) }
            currentCoroutineContext().ensureActive()
            if (version == musicVersion) {
                val chosen = raw?.let { readRadioObject<Selection>(it) }?.picks.orEmpty()
                    .distinct().mapNotNull { options.getOrNull(it - 1) }.take(2)
                queue.addAll(if (hint.isBlank() && chosen.isEmpty()) options.take(2) else chosen)
            }
        }
    }
    suspend fun change(scope: CoroutineScope, live: Tune?, hint: String, track: TrackNote? = null): Tune? {
        val named = track?.takeIf { it.title.isNotBlank() }
        if (named != null || (pickedFor != null && queue.isEmpty())) clearMusic()
        if (named != null) pickedFor = named
        prime(scope, live, if (named != null) "" else hint)
        picking?.takeIf { it.isActive }?.await()
        val songs = library()
        while (queue.isNotEmpty() && (queue.first() !in songs || queue.first().key == live?.key)) queue.removeFirst()
        if (named != null) pickedFor = null
        if (live == null) { explicit = queue.isNotEmpty(); return queue.firstOrNull() }
        return queue.removeFirstOrNull()
    }
    fun switched(scope: CoroutineScope, song: Tune) {
        ahead?.cancel(); ahead = null; buffer.clear()
        started(scope, song)
        crossed(scope, song.label)
    }
    fun atBreak(): Tune? {
        explicit = false; liveTune = null
        if (pickedFor != null) { pickedFor = null; musicVersion++; picking?.cancel() }
        return queue.removeFirstOrNull()
    }
    fun started(scope: CoroutineScope, song: Tune) {
        liveTune = song
        desk.started(song)
        if (desk.current?.id != Show.record) prime(scope, song)
    }
}

// Directory titles may disambiguate versions, but never supply a playable URI.
internal fun resolveRadioSong(wanted: TrackNote, hits: List<Tune>, available: List<Tune>, live: Tune?): Tune? {
    val title = radioKey(wanted.title)
    val artist = radioKey(wanted.artist)
    if (title.isEmpty()) return null
    val grants = available.filterNot { it.key == live?.key }
    val candidates = hits.filter { radioKey(it.name) == title && (artist.isEmpty() || radioKey(it.artist) == artist) }
    for (hit in candidates + Tune(wanted.title, wanted.artist)) {
        val who = radioKey(hit.artist)
        val match = grants.firstOrNull { song ->
            val author = radioKey(song.artist)
            val file = radioKey(song.name)
            if (author.isEmpty() || song.artist == "本地音频") {
                if (who.isEmpty()) file == title else file == who + title || file == title + who
            } else file == title && (who.isEmpty() || who == author)
        }
        if (match != null) return match
    }
    return null
}
