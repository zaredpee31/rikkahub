package me.rerere.rikkahub.companion

// Port of wine-fall/murmur@22d1df7 programs/{catalogue,schedule,desk,subject}, brain/rwt.
// MIT, see assets/murmur-license.txt. State transitions run on the director's thread.
import java.text.Normalizer
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal const val HOUR_MS = 3_600_000L
private const val DAY_MS = HOUR_MS * 24
internal val radioJson = Json { ignoreUnknownKeys = true; coerceInputValues = true }
internal fun radioKey(label: String) = Normalizer.normalize(label, Normalizer.Form.NFKC)
    .lowercase().replace(Regex("[^\\p{L}\\p{N}]"), "")

internal enum class Show(val title: String, val minutes: Int, val size: Int, val beats: IntRange, val days: Int) {
    puzzle("《想不通的事》", 40, 6, 3..4, 30), today("《今天这件事》", 20, 3, 3..4, 0),
    record("《一张唱片》", 30, 6, 1..2, 30), poem("《读一首》", 30, 4, 2..3, 180),
    origin("《来历》", 30, 5, 3..4, 90)
}
@Serializable internal data class TrackNote(val artist: String = "", val title: String)
@Serializable internal data class RadioPoint(val title: String, val content: String, val track: TrackNote? = null)
@Serializable internal data class Outline(val subject: String, val angle: String, val points: List<RadioPoint>, val leads: List<String> = emptyList())
@Serializable internal data class Airing(val id: Show, val plan: Outline, val next: Int = 0, val opened: Boolean = false, val updated: Long = 0) {
    val label get() = "${id.title} · ${plan.subject} · ${next + 1}/${plan.points.size}"
    val names get() = when (id) {
        Show.today -> emptyList()
        Show.puzzle -> plan.leads
        else -> listOf(plan.subject)
    }
}
@Serializable internal data class NewsItem(val title: String, val gist: String, val category: String, val fetched: Long = 0, val source: Int = 0, val date: String = "")
@Serializable internal data class ShowEntry(val id: Show, val names: List<String>, val at: Long)
@Serializable internal data class RadioFile(
    val shows: List<ShowEntry> = emptyList(), val current: Airing? = null,
    val deck: List<Int> = emptyList(), val shuffled: Long = 0,
    val topics: List<NewsItem> = emptyList(), val used: List<String> = emptyList(), val refreshed: Long = 0,
    val played: Map<String, Long> = emptyMap()
)
internal data class Assignment(val id: Show, val subject: String?, val avoid: List<String>, val items: List<NewsItem>)
internal data class Tune(
    val name: String, val artist: String = "", val genre: String = "",
    val album: String = "", val path: String = ""
) {
    val label get() = if (artist.isBlank()) name else "$artist — $name"
    val key: String = radioKey(label).ifEmpty { label }
    val entry get() = listOf(label, genre, album).filter { it.isNotEmpty() }.joinToString(" · ")
}

internal class RadioDesk(
    saved: String?, private val write: (String) -> Unit,
    private val clock: () -> Long = System::currentTimeMillis,
    private val random: Random = Random.Default,
    private val key: (String) -> String = ::radioKey
) {
    private var state = runCatching { radioJson.decodeFromString<RadioFile>(saved.orEmpty()) }.getOrDefault(RadioFile())
    val current get() = state.current
    var resumed = false
        private set
    init {
        current?.let {
            if (clock() - it.updated !in 0 until 6 * HOUR_MS || it.next !in it.plan.points.indices) install(null)
            else resumed = it.opened
        }
    }
    private fun save(next: RadioFile) {
        state = next
        write(radioJson.encodeToString(next))
    }
    fun install(run: Airing?) {
        resumed = false
        save(state.copy(current = run?.copy(updated = clock())))
    }
    fun opened() {
        val run = current ?: return
        if (run.opened) return
        val now = clock()
        val entries = state.shows.filter { now - it.at <= 180 * DAY_MS } + ShowEntry(run.id, run.names, now)
        save(state.copy(shows = entries, current = run.copy(opened = true, updated = now)))
    }
    fun pointAired(index: Int) {
        val run = current ?: return
        if (index == run.next) install(if (index == run.plan.points.lastIndex) null else run.copy(next = index + 1))
    }
    val refreshDue get() = state.refreshed == 0L || clock() - state.refreshed >= 6 * HOUR_MS
    private fun fresh() = state.topics.filter { clock() - it.fetched in 0 until 48 * HOUR_MS }
    fun avoidTitles() = (fresh().map { it.title } + state.used).distinct()
    fun merge(items: List<NewsItem>) {
        val held = avoidTitles().toMutableSet()
        val now = clock()
        val add = items.take(8).map { it.copy(title = it.title.trim(), gist = it.gist.trim(), fetched = now) }
            .filter { it.title.length in 1..120 && it.gist.length in 1..600 && it.category.length <= 40 && held.add(it.title) }
        if (add.isNotEmpty()) save(state.copy(topics = fresh() + add, refreshed = now))
    }
    fun eligible(id: Show, web: Boolean) = id != Show.today || (web && fresh().size >= 2)
    private fun items(id: Show, web: Boolean): List<NewsItem> {
        if (!web) return emptyList()
        if (id == Show.puzzle) return fresh().take(5)
        if (id != Show.today) return emptyList()
        val batch = fresh().take(3)
        save(state.copy(topics = fresh().drop(batch.size), used = (state.used + batch.map { it.title }).takeLast(32)))
        return batch
    }
    private fun draw(tried: Set<Show>, web: Boolean): Show? {
        val recent = (state.shows.takeLast(2).map { it.id } + listOfNotNull(current?.takeUnless { it.opened }?.id)).takeLast(2)
        val all = Show.entries.filter { it !in tried && eligible(it, web) }
        val field = all.filterNot { it in recent }.ifEmpty { all }
        if (field.isEmpty()) return null
        if (state.deck.size != 5 || clock() - state.shuffled >= 3 * DAY_MS) {
            save(state.copy(deck = listOf(1, 1, 2, 3, 4).shuffled(random), shuffled = clock()))
        }
        var r = random.nextInt(field.sumOf { state.deck[it.ordinal] })
        return field.first { r -= state.deck[it.ordinal]; r < 0 }
    }
    suspend fun plan(web: Boolean, request: Show? = null, subject: String? = null, make: suspend (Assignment) -> Outline?): Airing? {
        val tried = mutableSetOf<Show>()
        repeat(if (request == null) 3 else 1) {
            val id = request ?: draw(tried, web) ?: return null
            if (!eligible(id, web)) return null
            tried += id
            val avoid = state.shows.filter { it.id == id && clock() - it.at <= id.days * DAY_MS }.flatMap { it.names } +
                current?.takeIf { !it.opened && it.id == id }?.names.orEmpty()
            val blocked = avoid.map(key).toSet()
            val material = items(id, web)
            for (attempt in 1..2) {
                val raw = make(Assignment(id, subject, avoid.distinct(), material)) ?: continue
                val points = raw.points.filterNot { it.title.isBlank() && it.content.isBlank() }
                if (points.size < 2 || raw.subject.isBlank()) continue
                val run = Airing(id, raw.copy(subject = raw.subject.trim(), points = points), updated = clock())
                val keys = run.names.map(key).filter { it.isNotEmpty() }
                if (id.days > 0 && keys.isEmpty()) continue
                if (subject.isNullOrBlank() && keys.any { it in blocked }) continue
                return run
            }
        }
        return null
    }
    fun started(tune: Tune) {
        val played = state.played.filterValues { clock() - it <= 7 * DAY_MS }.toMutableMap()
        played.remove(tune.key)
        played[tune.key] = clock()
        save(state.copy(played = played.entries.toList().takeLast(256).associate { it.toPair() }))
    }
    fun choices(library: List<Tune>, live: Tune?, exact: TrackNote? = null): List<Tune> {
        val pool = library.distinctBy { it.key }.filterNot { it.key == live?.key }
        if (exact != null) return pool.filter {
            val name = radioKey(exact.title)
            name.isNotEmpty() && (radioKey(it.name) == name || it.key == radioKey(exact.artist + exact.title)) &&
                (exact.artist.isBlank() || it.artist.isBlank() || radioKey(exact.artist) == radioKey(it.artist))
        }
        val recent = state.played.filterValues { clock() - it <= 7 * DAY_MS }
        return pool.filterNot { it.key in recent }.shuffled(random).ifEmpty { pool.sortedBy { recent[it.key] } }
    }
}

internal suspend fun <T> radioAttempt(block: suspend () -> T): T? = try { block() }
catch (e: CancellationException) { throw e }
catch (_: Exception) { null }
