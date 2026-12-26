package me.rerere.rikkahub.companion

// FreePD public domain recordings; CC0 1.0. Only the index ships in the APK.
// https://github.com/0lhi/FreePD/blob/cf011c7016595833b550a88ff127f089188b25f8/LICENSE
internal object RadioFreePD {
    private const val REV = "cf011c7016595833b550a88ff127f089188b25f8"
    private const val BASE = "https://cdn.jsdelivr.net/gh/0lhi/FreePD@$REV/"
    fun parse(line: String): Tune? {
        val fields = line.split('\t')
        if (fields.size != 5) return null
        val (name, artist, genre, album, path) = fields
        if (name.isBlank() || genre.isBlank() || path.substringBefore('/') != genre ||
            !path.endsWith(".mp3") || path.count { it == '/' } != 1 || genre.any { !it.isLetter() } ||
            path.any { it.isWhitespace() || it in "?#:\\" }) return null
        return Tune(name, artist, genre, album, path)
    }
    fun url(song: Tune): String = BASE + song.path
    fun find(note: TrackNote, songs: List<Tune>, live: Tune?): Tune? {
        val title = radioKey(note.title)
        val artist = radioKey(note.artist)
        if (title.isBlank()) return null
        return songs.firstOrNull { song ->
            song.key != live?.key && radioKey(song.name) == title &&
                (artist.isEmpty() || radioKey(song.artist) == artist)
        }
    }
    fun sample(songs: List<Tune>, hint: String): List<Tune> {
        if (songs.size <= 80) return songs
        val q = radioKey(hint)
        val matches = if (q.isEmpty()) emptyList() else songs.filter { q in radioKey(it.entry) }
        // Interleave styles so the largest folder never takes the entire shortlist.
        val groups = songs.groupBy { it.genre }.values.shuffled()
        val rows = linkedSetOf<Tune>()
        rows.addAll(matches.take(80))
        for (i in 0 until 80) {
            for (group in groups) {
                if (rows.size == 80) return rows.toList()
                group.getOrNull(i)?.let { rows.add(it) }
            }
        }
        return rows.toList()
    }
}
