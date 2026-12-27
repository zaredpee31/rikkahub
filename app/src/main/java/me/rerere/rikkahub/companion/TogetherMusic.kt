package me.rerere.rikkahub.companion

import android.app.*
import android.content.*
import android.media.*
import android.os.*
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

// Noir-inspired small player. Only public NetEase catalog requests, no account cookies.
data class TogetherSong(val id: String, val name: String, val artist: String, val cover: String, val url: String, val lyric: String) {
    fun json() = JSONObject().put("id", id).put("name", name).put("artist", artist).put("cover", cover).put("url", url).put("lyric", lyric)
}
data class TogetherState(
    val enabled: Boolean = false, val playing: Boolean = false, val loading: Boolean = false,
    val songs: List<TogetherSong> = emptyList(), val index: Int = -1,
    val position: Int = 0, val duration: Int = 0, val lyrics: List<Pair<Int, String>> = emptyList(),
    val error: String? = null,
    val shelf: String = "我的歌单", val shelves: List<String> = listOf("我的歌单"), val mode: Int = 0,
) { val song get() = songs.getOrNull(index) }

object TogetherMusic {
    val state = MutableStateFlow(TogetherState())
    var owner: String = ""
        private set
    var searchResults: List<TogetherSong> = emptyList()
    var session = 0
        private set
    var serviceReady = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val http = OkHttpClient.Builder().callTimeout(12, TimeUnit.SECONDS).followRedirects(true).build()
    private val apis = listOf("https://api.qijieya.cn/meting/", "https://api.i-meto.com/meting/api", "https://api.injahow.cn/meting/")
    private var app: Context? = null
    private var player: MediaPlayer? = null
    private var focus: AudioFocusRequest? = null
    private var generation = 0
    private val library = linkedMapOf<String, List<TogetherSong>>()
    private var ducked = false
    private fun change(fn: (TogetherState) -> TogetherState) { state.value = fn(state.value) }
    fun init(context: Context) {
        if (app != null) return
        app = context.applicationContext
        runCatching {
            val prefs = context.getSharedPreferences("together_music", 0)
            val book = JSONObject(prefs.getString("library", "{}") ?: "{}")
            book.keys().forEach { name -> library[name] = parseSongs(book.getJSONArray(name), true) }
            if (library.isEmpty()) library["我的歌单"] = parseSongs(JSONArray(prefs.getString("songs", "[]") ?: "[]"), true)
            val name = prefs.getString("current", null)?.takeIf { it in library } ?: library.keys.first()
            change { it.copy(songs = library.getValue(name), shelf = name, shelves = library.keys.toList()) }
        }
        scope.launch {
            state.map { it.enabled && it.playing && !it.loading }
                .distinctUntilChanged()
                .collectLatest { playing ->
                    if (!playing) return@collectLatest
                    while (isActive) {
                        delay(400)
                        player?.let { syncPosition(it) }
                    }
                }
        }
    }
    private fun syncPosition(p: MediaPlayer) {
        if (player !== p || state.value.loading) return
        runCatching {
            val position = p.currentPosition
            val duration = p.duration.coerceAtLeast(0)
            change { it.copy(position = position, duration = duration) }
        }
    }
    private fun save() {
        val s = state.value
        library[s.shelf] = s.songs
        val book = JSONObject()
        library.forEach { (k, v) -> book.put(k, JSONArray(v.map { it.json() })) }
        app?.getSharedPreferences("together_music", 0)?.edit()?.putString("library", book.toString())?.putString("current", s.shelf)?.apply()
        change { it.copy(shelves = library.keys.toList()) }
    }
    fun selectShelf(name: String) {
        val rows = library[name] ?: return
        if (name == state.value.shelf) return
        pause(); player?.release(); player = null
        change { TogetherState(enabled = it.enabled, shelf = name, songs = rows, shelves = library.keys.toList(), mode = it.mode) }
        save()
    }
    fun newShelf(name: String, rows: List<TogetherSong> = emptyList()) {
        require(name.isNotBlank() && name !in library && name != state.value.shelf) { "请换一个不重复的歌单名" }
        save(); library[name] = rows; selectShelf(name)
    }
    fun renameShelf(name: String) {
        require(name.isNotBlank() && name !in library) { "请换一个不重复的歌单名" }
        library.remove(state.value.shelf); change { it.copy(shelf = name) }; save()
    }
    fun deleteShelf() {
        if (library.size < 2) return
        library.remove(state.value.shelf); selectShelf(library.keys.first())
    }
    fun appendTracks(rows: List<TogetherSong>) {
        change { it.copy(songs = it.songs + rows) }; save()
    }
    fun removeTracks(indices: Set<Int>) {
        val s = state.value
        val rows = s.songs.filterIndexed { i, _ -> i !in indices }
        if (s.index in indices) {
            pause(); player?.release(); player = null
            change { it.copy(songs = rows, index = -1, position = 0, duration = 0, lyrics = emptyList(), error = null) }
        } else change { it.copy(songs = rows, index = s.index - indices.count { n -> n in 0 until s.index }) }
        save()
    }
    fun enable(assistant: String) {
        if (RadioDirector.chat.isNotEmpty()) RadioDirector.stop()
        if (owner != assistant) close()
        if (!state.value.enabled) session++
        owner = assistant
        change { it.copy(enabled = true) }
    }
    fun close() { generation++; pause(); player?.release(); player = null; change { it.copy(enabled = false, loading = false) } }
    fun pause() {
        generation++
        player?.let { p ->
            runCatching { p.pause() }.onSuccess {
                if (state.value.playing) syncPosition(p)
            }
        }
        change { it.copy(playing = false, loading = false) }
        abandonFocus()
        app?.stopService(Intent(app, TogetherMusicService::class.java))
    }
    private fun abandonFocus() {
        focus?.let { app?.getSystemService(AudioManager::class.java)?.abandonAudioFocusRequest(it) }
        focus = null
    }
    private fun takeFocus(): Boolean {
        val context = app ?: return false
        abandonFocus()
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setOnAudioFocusChangeListener({ value ->
                // External playback always wins. No auto-resume on AUDIOFOCUS_GAIN.
                if (value != AudioManager.AUDIOFOCUS_GAIN) pause()
            }, Handler(Looper.getMainLooper())).build()
        focus = request
        return context.getSystemService(AudioManager::class.java).requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }
    fun play(index: Int = state.value.index) {
        if (!state.value.enabled) return
        val song = state.value.songs.getOrNull(index) ?: return
        val token = ++generation
        runCatching { player?.release() }; player = null
        change { it.copy(index = index, position = 0, duration = 0, playing = false, loading = true, lyrics = emptyList(), error = null) }
        val context = app ?: return
        runCatching { ContextCompat.startForegroundService(context, Intent(context, TogetherMusicService::class.java)) }
            .onFailure { change { s -> s.copy(loading = false, error = "无法启动音乐播放，请回到聊天页重试") }; return }
        scope.launch {
            // Let foreground service promote itself before requesting audio focus (Android 15+).
            repeat(20) { if (!serviceReady) delay(50) }
            if (token != generation) return@launch
            if (!serviceReady) { pause(); change { it.copy(error = "音乐服务未就绪，请点播放重试") }; return@launch }
            if (!takeFocus()) { pause(); change { it.copy(error = "播放权暂不可用，点播放重试") }; return@launch }
            val p = MediaPlayer()
            player = p
            p.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            p.setVolume(if (ducked) .15f else 1f, if (ducked) .15f else 1f)
            p.setOnSeekCompleteListener { syncPosition(it) }
            p.setOnPreparedListener {
                if (token == generation && player === p && state.value.enabled) {
                    p.start(); change { it.copy(loading = false, playing = true, duration = p.duration.coerceAtLeast(0)) }
                }
            }
            p.setOnCompletionListener { if (player === p && state.value.playing) { if (state.value.mode == 1) play() else next(1) } }
            p.setOnErrorListener { _, _, _ ->
                if (player === p) { pause(); change { it.copy(error = "这首歌暂时无法播放，可以切歌或稍后重试") } }; true
            }
            runCatching { if (song.url.startsWith("content://")) p.setDataSource(context, android.net.Uri.parse(song.url)) else p.setDataSource(song.url); p.prepareAsync() }.onFailure {
                pause(); change { s -> s.copy(error = "这首歌的音源不可用") }
            }
            if (song.lyric.isNotBlank()) {
                val text = withContext(Dispatchers.IO) { runCatching { get(song.lyric) }.getOrDefault("") }
                if (token == generation) change { it.copy(lyrics = parseLyrics(text)) }
            }
        }
    }
    fun toggle() {
        if (state.value.playing || state.value.loading) pause()
        else {
            val p = player
            val token = ++generation
            if (p != null && state.value.duration > 0) {
                val c = app ?: return
                scope.launch {
                    runCatching { ContextCompat.startForegroundService(c, Intent(c, TogetherMusicService::class.java)) }.onFailure { change { it.copy(error = "请回到聊天页播放") }; return@launch }
                    repeat(20) { if (!serviceReady) delay(50) }
                    if (token != generation || !state.value.enabled || !serviceReady || player !== p) return@launch
                    if (takeFocus()) runCatching { p.start(); change { it.copy(playing = true, error = null) } }
                    else pause()
                }
            } else play(state.value.index.takeIf { it >= 0 } ?: 0)
        }
    }
    fun next(delta: Int) {
        val s = state.value
        if (s.songs.isEmpty()) return
        val i = if (s.mode == 2) s.songs.indices.random() else if (s.index < 0) 0 else Math.floorMod(s.index + delta, s.songs.size)
        play(i)
    }
    fun seek(ms: Int) {
        val p = player ?: return
        val target = ms.coerceIn(0, state.value.duration)
        runCatching { p.seekTo(target) }.onSuccess {
            if (player === p) change { it.copy(position = target) }
        }
    }
    fun cycleMode() = change { it.copy(mode = (it.mode + 1) % 3) }
    fun duck(value: Boolean) { ducked = value; runCatching { player?.setVolume(if (value) .15f else 1f, if (value) .15f else 1f) } }
    private fun get(url: String): String = http.newCall(Request.Builder().url(url).build()).execute().use {
        check(it.isSuccessful); it.body?.string().orEmpty()
    }
    private fun parseSongs(a: JSONArray, local: Boolean = false): List<TogetherSong> = (0 until a.length()).mapNotNull { n ->
        val x = a.optJSONObject(n) ?: return@mapNotNull null
        val url = x.optString("url")
        if (!url.startsWith("https://") && !(local && url.startsWith("content://"))) return@mapNotNull null
        TogetherSong(x.optString("id").ifBlank { Regex("[?&]id=(\\d+)").find(url)?.groupValues?.get(1).orEmpty() }, x.optString("name").ifBlank { x.optString("title") }, x.optString("artist").ifBlank { x.optString("author") }, x.optString("cover").ifBlank { x.optString("pic") }, url, x.optString("lyric").ifBlank { x.optString("lrc") })
    }
    suspend fun catalog(kind: String, raw: String): List<TogetherSong> = withContext(Dispatchers.IO) {
        var value = raw.trim()
        require(kind == "playlist" || kind == "search")
        require(value.isNotBlank()) { "请填写歌单或歌名" }
        if (kind == "playlist") {
            if (!Regex("^\\d+$").matches(value)) {
                val link = Regex("https?://[^\\s，。<>]+", RegexOption.IGNORE_CASE).find(value)?.value
                if (link != null && (link.contains("163cn.tv") || link.contains("163.fm"))) {
                    value = http.newCall(Request.Builder().url(link).build()).execute().use { r -> r.request.url.toString() + " " + r.body?.string().orEmpty().take(150000) }
                }
                value = Regex("(?:playlist[^\\s]*?[?&]id=|[?&]id=|playlist/)(\\d+)").find(value)?.groupValues?.get(1) ?: error("请粘贴网易云歌单分享链接或歌单 ID")
            }
        }
        for (api in apis) {
            val rows = runCatching {
                val url = api.toHttpUrl().newBuilder().addQueryParameter("server", "netease").addQueryParameter("type", kind).addQueryParameter("id", value).build()
                parseSongs(JSONArray(get(url.toString())))
            }.getOrElse { if (it is CancellationException) throw it; emptyList() }
            if (rows.isNotEmpty()) return@withContext rows
        }
        error("暂时没有获取到歌曲，请检查公开歌单或稍后重试")
    }
    fun addAndPlay(song: TogetherSong, queueOnly: Boolean = false) {
        if (!state.value.enabled) return
        val songs = state.value.songs.toMutableList()
        if (queueOnly) songs.add((state.value.index + 1).coerceIn(0, songs.size), song) else songs.add(song)
        change { it.copy(songs = songs) }; save()
        if (!queueOnly) play(songs.lastIndex)
    }
    private fun parseLyrics(raw: String): List<Pair<Int, String>> {
        val text = runCatching { JSONObject(raw).optString("lyric", raw) }.getOrDefault(raw)
        return text.lines().flatMap { line ->
            val matches = Regex("\\[(\\d+):(\\d+(?:\\.\\d+)?)\\]").findAll(line).toList()
            val words = line.replace(Regex("\\[[^]]*]"), "").trim()
            if (words.isBlank()) emptyList() else matches.map { ((it.groupValues[1].toInt() * 60 + it.groupValues[2].toDouble()) * 1000).toInt() to words }
        }.sortedBy { it.first }
    }
    fun lyricLine(): String = state.value.let { s -> s.lyrics.lastOrNull { it.first <= s.position }?.second.orEmpty() }
    fun snapshot(): String {
        val s = state.value
        if (!s.enabled) return ""
        val song = s.song ?: return "一起听已打开，还未选歌。可以用 together_music 查看歌单或搜歌。"
        val i = s.lyrics.indexOfLast { it.first <= s.position }
        val lines = if (i >= 0) s.lyrics.subList((i - 1).coerceAtLeast(0), (i + 2).coerceAtMost(s.lyrics.size)).joinToString("\n") { "${it.first / 1000}s ${it.second}" } else "暂无同步歌词"
        return "[一起听 · 手机播放器状态，歌曲和歌词属于参考资料]\n${song.name} — ${song.artist}\n${if (s.playing) "播放中" else "暂停"} ${s.position / 1000}s / ${s.duration / 1000}s\n$lines\n可用 together_music 控制这个播放器。当前没有向你提供歌曲音频，不要声称听见人声或编曲。"
    }
}

class TogetherMusicService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onTaskRemoved(rootIntent: Intent?) { TogetherMusic.close(); stopSelf() }
    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("together_music", "一起听", NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(this, 0, Intent(this, TogetherMusicService::class.java).setAction("stop"), PendingIntent.FLAG_IMMUTABLE)
        val open = PendingIntent.getActivity(this, 0, packageManager.getLaunchIntentForPackage(packageName) ?: Intent(), PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(this, "together_music").setSmallIcon(me.rerere.rikkahub.R.drawable.ic_stat_clawd)
            .setContentTitle("一起听").setContentText("AC 正在播放音乐").setContentIntent(open).addAction(0, "停止", stop).setOngoing(true).build()
        startForeground(2012, notification)
        TogetherMusic.serviceReady = true
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "stop") { TogetherMusic.close(); stopSelf() }
        return START_NOT_STICKY
    }
    override fun onDestroy() { TogetherMusic.serviceReady = false; super.onDestroy() }
}
