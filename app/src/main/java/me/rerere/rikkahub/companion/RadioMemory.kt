package me.rerere.rikkahub.companion

import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

@Serializable internal data class StationPrefs(
    val music: Boolean = true, val anchors: Boolean = true, val rwt: Boolean = true,
    val gap: Double = 2.0, val window: Int = 12, val language: String = "中文",
    val familiar: Int = 30, val blend: String = "balanced", val bed: Boolean = false
)
@Serializable internal data class StationPatch(
    val music: Boolean? = null, val anchors: Boolean? = null, val rwt: Boolean? = null,
    val breathingRoom: Double? = null, val memorySpan: Int? = null, val language: String? = null,
    val familiar: Int? = null, val mix: String? = null, val bed: Boolean? = null
)
@Serializable internal data class StationBook(
    val settings: StationPrefs = StationPrefs(), val notes: List<String> = emptyList(),
    val likes: Map<String, Int> = emptyMap(), val aired: List<String> = emptyList(),
    val interests: List<String> = emptyList()
)
internal class RadioMemory(saved: String? = null, private val write: (String) -> Unit = {}) {
    private var data = runCatching { radioJson.decodeFromString<StationBook>(saved.orEmpty()) }.getOrDefault(StationBook())
    val settings get() = data.settings
    val topics get() = data.interests
    val latest get() = data.notes.takeLast(3).joinToString("；")
    val taste get() = data.likes.entries.sortedByDescending { it.value }.take(12).joinToString { "${it.key}:${it.value}" }
    private fun save(book: StationBook) { data = book; write(radioJson.encodeToString(book)) }
    fun configure(p: StationPatch) {
        val s = settings
        save(data.copy(settings = s.copy(music = p.music ?: s.music, bed = p.bed ?: s.bed, anchors = p.anchors ?: s.anchors,
            rwt = p.rwt ?: s.rwt, gap = p.breathingRoom?.coerceIn(0.0,10.0) ?: s.gap,
            window = p.memorySpan?.coerceIn(4,48) ?: s.window,
            language = p.language?.take(32)?.ifBlank { "中文" } ?: s.language,
            familiar = p.familiar?.coerceIn(0,100) ?: s.familiar,
            blend = p.mix?.takeIf { it in listOf("more_music","balanced","more_talk") } ?: s.blend)))
    }
    fun note(text: String) {
        val concise = text.trim().take(180)
        if (concise.isNotEmpty() && data.notes.lastOrNull() != concise) {
            save(data.copy(notes = (data.notes.filterNot { it == concise } + concise).takeLast(128)))
        }
    }
    fun interest(key: String) {
        if (key.isBlank()) return
        save(data.copy(interests = (data.interests.filterNot { it == key } + key.take(32)).takeLast(12)))
    }
    fun recall(query: String): String {
        val q = radioKey(query)
        return data.notes.filter { q.isEmpty() || q in radioKey(it) }.takeLast(6).joinToString("；")
    }
    fun forget(query: String): Boolean {
        val q = radioKey(query); if (q.isBlank()) return false
        val prior = data
        save(data.copy(notes = data.notes.filterNot { q in radioKey(it) }, interests = data.interests.filterNot { q in radioKey(it) },
            likes = data.likes.filterKeys { q !in radioKey(it) }, aired = data.aired.filterNot { q in it }))
        return data != prior
    }
    fun played(t: Tune) { save(data.copy(aired = (data.aired.filterNot { it == t.key } + t.key).takeLast(2048))) }
    fun feedback(t: Tune, score: Int) {
        val likes = data.likes.toMutableMap()
        for (k in listOf(t.genre,t.artist,t.album).filter { it.isNotBlank() }) likes[k] = ((likes[k] ?: 0) + score).coerceIn(-12,12)
        save(data.copy(likes = likes))
    }
    fun pool(rows: List<Tune>, familiar: Boolean): List<Tune> {
        val known = data.aired.toHashSet()
        return rows.filter { (it.key in known) == familiar }.ifEmpty { rows }
    }
    fun daily(rows: List<Tune>): List<Tune> {
        val day = LocalDate.now().toEpochDay()
        return rows.sortedByDescending { t ->
            val score = listOf(t.genre,t.artist,t.album).sumOf { data.likes[it] ?: 0 }
            score * 1000 + ("$day/${t.key}".hashCode() and 1023)
        }.take(6)
    }
}
