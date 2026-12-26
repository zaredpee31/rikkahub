package me.rerere.rikkahub.companion

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import okhttp3.OkHttpClient
import okhttp3.Request

// Only indexed CC0 objects. Store complete tracks atomically; probe actual MP3 data, not a 200 error page.
internal class RadioCache(context: Context) {
    private val root = File(context.cacheDir, "radio-freepd-cf011c7")
    private val http = OkHttpClient.Builder().callTimeout(36, TimeUnit.SECONDS).build()
    private val jobs = mutableMapOf<String, Job>()
    private fun file(song: Tune) = File(root, song.path.replace('/', '_'))
    fun source(song: Tune): String {
        val f = file(song)
        return if (f.isFile && f.length() > 4096) f.absolutePath else RadioFreePD.url(song)
    }
    fun prefetch(scope: CoroutineScope, song: Tune) {
        if (song.path.isEmpty() || jobs[song.key]?.isActive == true || file(song).isFile) return
        jobs.entries.removeAll { !it.value.isActive }
        jobs[song.key] = scope.launch {
            radioAttempt { withContext(Dispatchers.IO) {
                root.mkdirs()
                val target = file(song)
                val tmp = File.createTempFile("fm-", ".part", root)
                val call = http.newCall(Request.Builder().url(RadioFreePD.url(song)).build())
                val cancel = launch(Dispatchers.IO) { try { awaitCancellation() } finally { call.cancel() } }
                try {
                    call.execute().use { r ->
                        check(r.code == 200)
                        val body = checkNotNull(r.body)
                        val length = body.contentLength()
                        body.byteStream().buffered().use { input ->
                            FileOutputStream(tmp).use { out ->
                                val buf = ByteArray(32768)
                                while (true) {
                                    ensureActive()
                                    val n = input.read(buf); if (n < 0) break
                                    out.write(buf, 0, n)
                                }
                            }
                        }
                        check(tmp.length() > 4096 && (length < 0 || tmp.length() == length))
                        val head = ByteArray(3); tmp.inputStream().use { it.read(head) }
                        check(String(head, Charsets.US_ASCII) == "Ogg" || String(head, Charsets.US_ASCII) == "ID3" || (head[0].toInt() == -1 && (head[1].toInt() and 224) == 224))
                        // Verify an audio track exists before making a cache hit visible to the mixer.
                        val probe = android.media.MediaExtractor()
                        try {
                            probe.setDataSource(tmp.absolutePath)
                            check((0 until probe.trackCount).any { i ->
                                probe.getTrackFormat(i).getString(android.media.MediaFormat.KEY_MIME)?.startsWith("audio/") == true
                            })
                        } finally { probe.release() }
                        ensureActive(); check(tmp.renameTo(target))
                        val files = root.listFiles()?.filter { it.name.endsWith(".mp3") || it.name.endsWith(".ogg") }.orEmpty().sortedByDescending { it.lastModified() }
                        var total = 0L
                        for (f in files) { total += f.length(); if (total > 256L * 1024 * 1024 && f != target) f.delete() }
                    }
                } finally { cancel.cancel(); tmp.delete() }
            } }
        }
    }
}
