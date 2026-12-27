package me.rerere.rikkahub

import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS

// Both old chat recorders wrote UUIDv4.wav directly under files/voice.
// Never use a path supplied by a message, descend into folders or follow links.
internal fun purgeLegacyVoiceNotes(filesDir: File, noBackupDir: File) {
    val done = File(noBackupDir, "local-voice-cleanup-v1")
    if (done.exists()) return
    val dir = File(filesDir, "voice")
    if (!Files.notExists(dir.toPath(), NOFOLLOW_LINKS)) {
        check(Files.isDirectory(dir.toPath(), NOFOLLOW_LINKS))
        val wav = Regex("""[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}\.wav""")
        val entries = checkNotNull(dir.listFiles())
        var complete = true
        for (file in entries) {
            if (!wav.matches(file.name) || !Files.isRegularFile(file.toPath(), NOFOLLOW_LINKS)) continue
            if (!file.delete() && !Files.notExists(file.toPath(), NOFOLLOW_LINKS)) complete = false
        }
        check(complete)
    }
    done.createNewFile()
}
