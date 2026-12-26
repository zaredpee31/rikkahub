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
    // Additional CC0 album catalog, listed in the upstream media license at this pinned revision.
    private const val HOLIZNA = "https://cdn.jsdelivr.net/gh/C-C-Minetest-Server/phonograph_albumm_holiznacc0@8e92d40db5583cca3e10e4dcf43116e32e62e6fa/"
    fun url(song: Tune): String = if (song.path.startsWith("phonographs/")) HOLIZNA + song.path else BASE + song.path
    val albums = listOf(
        Tune("Creppy Piano 1", "HoliznaCC0", "Scoring", "Background Music", "phonographs/001-background-music/phonograph_album_holiznacc0_001-01-creppy-piano-1.ogg"),
        Tune("Creppy Piano 2", "HoliznaCC0", "Scoring", "Background Music", "phonographs/001-background-music/phonograph_album_holiznacc0_001-02-creppy-piano-2.ogg"),
        Tune("Creppy Piano 3", "HoliznaCC0", "Scoring", "Background Music", "phonographs/001-background-music/phonograph_album_holiznacc0_001-03-creppy-piano-3.ogg"),
        Tune("Creppy Piano 4", "HoliznaCC0", "Scoring", "Background Music", "phonographs/001-background-music/phonograph_album_holiznacc0_001-04-creppy-piano-4.ogg"),
        Tune("Dangerous Voyage", "HoliznaCC0", "Scoring", "Background Music", "phonographs/001-background-music/phonograph_album_holiznacc0_001-05-dangerous-voyage.ogg"),
        Tune("Dangerous Voyage (Music Box)", "HoliznaCC0", "Scoring", "Background Music", "phonographs/001-background-music/phonograph_album_holiznacc0_001-06-dangerous-voyage-music-box.ogg"),
        Tune("A Small Town on Pluto (Music Box)", "HoliznaCC0", "Scoring", "Background Music", "phonographs/001-background-music/phonograph_album_holiznacc0_001-07-a-small-town-on-pluto-music-box.ogg"),
        Tune("A Small Town on Pluto (Composed)", "HoliznaCC0", "Scoring", "Background Music", "phonographs/001-background-music/phonograph_album_holiznacc0_001-08-a-small-town-on-pluto-composed.ogg"),
        Tune("Cabin Fever", "HoliznaCC0", "Scoring", "Background Music", "phonographs/001-background-music/phonograph_album_holiznacc0_001-09-cabin-fever.ogg"),
        Tune("Spring On The Horizon", "HoliznaCC0", "Scoring", "Background Music", "phonographs/001-background-music/phonograph_album_holiznacc0_001-10-spring-on-the-horizon.ogg"),
        Tune("2 Hour Delay", "HoliznaCC0", "Lo-fi", "Winter Lofi", "phonographs/002-winter-lofi/phonograph_album_holiznacc0_002-01-2-hour-delay.ogg"),
        Tune("Fire Place", "HoliznaCC0", "Lo-fi", "Winter Lofi", "phonographs/002-winter-lofi/phonograph_album_holiznacc0_002-02-fire-place.ogg"),
        Tune("Snow Drift", "HoliznaCC0", "Lo-fi", "Winter Lofi", "phonographs/002-winter-lofi/phonograph_album_holiznacc0_002-03-snow-drift.ogg"),
        Tune("First Snow", "HoliznaCC0", "Lo-fi", "Winter Lofi", "phonographs/002-winter-lofi/phonograph_album_holiznacc0_002-04-first-snow.ogg"),
        Tune("Winter Blues", "HoliznaCC0", "Lo-fi", "Winter Lofi", "phonographs/002-winter-lofi/phonograph_album_holiznacc0_002-05-winter-blues.ogg"),
    )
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
