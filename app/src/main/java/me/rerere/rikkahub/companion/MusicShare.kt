package me.rerere.rikkahub.companion

import android.content.Context
import android.media.*
import android.os.SystemClock
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

internal object MusicShare {
    class Failure(val status: Int, val reason: String) : Exception("HTTP $status")
    private fun failure(r: okhttp3.Response) = Failure(r.code, when (r.code) {
        401 -> "家里没有通过身份验证"
        400, 422 -> "片段格式不对或无法识别"
        429 -> "上一个片段还在处理，请稍等"
        503 -> "音乐分析暂时不可用"
        else -> "音乐片段未送达"
    })
    private const val model = "home-pitch-v2"
    private val lock = Mutex()
    private val client by lazy { OkHttpClient.Builder().retryOnConnectionFailure(false)
        .followRedirects(false).readTimeout(90, TimeUnit.SECONDS).writeTimeout(40, TimeUnit.SECONDS).callTimeout(135, TimeUnit.SECONDS).build() }
    private fun store(c: Context) = c.getSharedPreferences("music_share_v1", 0)
    fun read(c: Context, id: String): String? = store(c).getString(id.substringBefore('@'), null)
    private fun digest(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
    suspend fun share(c: Context, s: TogetherState, full: Boolean): Pair<String,String> = withContext(Dispatchers.IO) {
        lock.withLock {
            val song = requireNotNull(s.song)
            if (full && s.duration !in 2000..360000) error("duration")
            val start = if (full) 0 else (s.position - 12000).coerceIn(0, (s.duration-15000).coerceAtLeast(0)) / 1000
            val source = if (song.url.startsWith("content://") || song.id.isBlank()) song.url else song.id
            val base = digest("$model|$source|${song.name}|${song.artist}|${s.duration}")
            val focus = if (full) (s.position / 1000 - 5).coerceAtLeast(0) else start
            val lyrics = s.lyrics.filter { it.first in focus*1000..(focus+15)*1000 }.take(4).joinToString(" / ") { it.second }.take(140)
            val label = "[分享音乐] ${song.name.take(60)} — ${song.artist.take(50)} · ${s.position/1000}秒" + if (full) " · 整首" else ""
            val id = if (full) "$base:full" else "$base:$start"
            val ref = if (full) "$id@${s.position/1000}" else id
            if (read(c,id) != null) return@withLock label to ref
            val (home, auth) = try { HomeLink.connection() }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { error("home") }
            val wav = extract(c,song,start,if (full) s.duration else 15000,full)
            currentCoroutineContext().ensureActive()
            val request = Request.Builder().url("$home/companion/music/clip")
                .header("Authorization", "Bearer $auth")
                .post(wav.toRequestBody("audio/wav".toMediaType())).build()
            val result = client.newCall(request).execute().use { r ->
                if (!r.isSuccessful) throw failure(r)
                val obj = JSONObject(r.peekBody(16384L).string())
                val estimate = obj.getString("estimate").trim().take(if (full) 800 else 220)
                val pitch = obj.getString("pitch").trim().take(320)
                check(estimate.isNotBlank() && (full || pitch.isNotBlank()))
                "$estimate\n$pitch"
            }
            val data = if (full) "整首约${s.duration/1000}秒，音频模型估计：$result" else "片段起点${start}秒，附近歌词：$lyrics\n音频模型估计：$result"
            val prefs = store(c)
            val edit = prefs.edit()
            if (prefs.all.size >= 300) prefs.all.keys.take(30).forEach { edit.remove(it) }
            edit.putString(id,data).apply()
            label to ref
        }
    }

    // Decode only a bounded excerpt. No microphone, audio file or playback seeks.
    private suspend fun extract(c: Context, song: TogetherSong, start: Int, lengthMs: Int, full: Boolean): ByteArray {
        val ex = MediaExtractor()
        try {
            if (song.url.startsWith("content://")) ex.setDataSource(c,android.net.Uri.parse(song.url),null)
            else { require(song.url.startsWith("https://")); ex.setDataSource(song.url, emptyMap<String,String>()) }
            val track = (0 until ex.trackCount).first { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
            ex.selectTrack(track)
            val fmt = ex.getTrackFormat(track)
            val begin = start*1000000L
            ex.seekTo(begin,MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val codec = MediaCodec.createDecoderByType(requireNotNull(fmt.getString(MediaFormat.KEY_MIME)))
            try {
                codec.configure(fmt,null,null,0); codec.start()
                val info = MediaCodec.BufferInfo()
                val deadline = SystemClock.elapsedRealtime() + (if (full) 120000L else 25000L)
                val dst = ByteBuffer.allocate(44+lengthMs*32).order(ByteOrder.LITTLE_ENDIAN)
                dst.position(44)
                var eos = false
                var phase = 0
                while (dst.hasRemaining()) {
                    currentCoroutineContext().ensureActive()
                    check(SystemClock.elapsedRealtime()<deadline)
                    val i = if (eos) -1 else codec.dequeueInputBuffer(5000)
                    if (i >= 0) {
                        val pts = ex.sampleTime
                        val size = if (pts < 0 || pts >= begin+lengthMs*1000L) -1 else ex.readSampleData(requireNotNull(codec.getInputBuffer(i)),0)
                        eos = size < 0
                        codec.queueInputBuffer(i,0,size.coerceAtLeast(0),pts.coerceAtLeast(0),if(eos) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                        if (!eos) ex.advance()
                    }
                    val j = codec.dequeueOutputBuffer(info,5000)
                    if (j < 0) continue
                    if (info.size>0) {
                        val format = codec.getOutputFormat(j)
                        val rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        check(rate in 8000..192000 && channels in 1..8)
                        check(!format.containsKey(MediaFormat.KEY_PCM_ENCODING) || format.getInteger(MediaFormat.KEY_PCM_ENCODING)==AudioFormat.ENCODING_PCM_16BIT)
                        val buf = requireNotNull(codec.getOutputBuffer(j)).order(ByteOrder.LITTLE_ENDIAN)
                        var t = info.presentationTimeUs*rate
                        while (buf.remaining()>=channels*2 && dst.hasRemaining()) {
                            var sum = 0
                            repeat(channels) { sum += buf.short.toInt() }
                            if (t>=begin*rate && t<(begin+lengthMs*1000L)*rate) {
                                phase += 16000
                                while (phase>=rate && dst.hasRemaining()) { dst.putShort((sum/channels).toShort()); phase-=rate }
                            }
                            t+=1000000L
                        }
                    }
                    codec.releaseOutputBuffer(j,false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
                val n = dst.position()
                if (full && n < 44 + (lengthMs - 500)*32) error("short")
                check(n>=64044)
                dst.rewind()
                dst.put("RIFF".toByteArray()).putInt(n-8).put("WAVEfmt ".toByteArray()).putInt(16)
                    .putShort(1).putShort(1).putInt(16000).putInt(32000).putShort(2).putShort(16).put("data".toByteArray()).putInt(n-44)
                return dst.array().copyOf(n)
            } finally { codec.release() }
        } finally { ex.release() }
    }
}
