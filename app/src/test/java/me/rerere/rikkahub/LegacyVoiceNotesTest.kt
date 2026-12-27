package me.rerere.rikkahub

import java.nio.file.Files
import java.util.UUID
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LegacyVoiceNotesTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun onlyGeneratedChatWavsAreRemovedOnce() {
        val files = tmp.newFolder("files")
        val markers = tmp.newFolder("markers")
        val dir = files.resolve("voice").apply { mkdir() }
        val name = "${UUID.randomUUID()}.wav"
        val old = dir.resolve(name).apply { writeText("fixture") }
        val upload = files.resolve("upload").apply { mkdir() }.resolve(name).apply { writeText("keep") }
        val nested = dir.resolve("nested").apply { mkdir() }.resolve(name).apply { writeText("keep") }
        val other = dir.resolve("other.wav").apply { writeText("keep") }
        purgeLegacyVoiceNotes(files, markers)
        assertFalse(old.exists())
        assertTrue(listOf(upload, nested, other).all { it.readText() == "keep" })
        old.writeText("later")
        purgeLegacyVoiceNotes(files, markers)
        assertTrue(old.exists())
    }

    @Test fun refusesLinkedDirectoryAndRetriesAfterItIsReplaced() {
        val files = tmp.newFolder("files")
        val markers = tmp.newFolder("markers")
        val outside = tmp.newFolder("elsewhere")
        val name = "${UUID.randomUUID()}.wav"
        val other = outside.resolve(name).apply { writeText("keep") }
        val dir = files.resolve("voice")
        Files.createSymbolicLink(dir.toPath(), outside.toPath())
        assertTrue(runCatching { purgeLegacyVoiceNotes(files, markers) }.isFailure)
        Files.delete(dir.toPath())
        dir.mkdir()
        val old = dir.resolve(name).apply { writeText("fixture") }
        purgeLegacyVoiceNotes(files, markers)
        assertTrue(other.exists())
        assertFalse(old.exists())
    }
}
