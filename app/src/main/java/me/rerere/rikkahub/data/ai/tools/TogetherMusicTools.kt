package me.rerere.rikkahub.data.ai.tools

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.companion.TogetherMusic
import org.json.JSONArray
import org.json.JSONObject

fun createTogetherMusicTools(context: Context, owner: String): List<Tool> = listOf(Tool(
    name = "together_music",
    description = "聊天页的一起听播放器。用户先打开一起听才允许点歌或控制。action=list/search/play/queue/pause/resume/next/status/lyrics。search 的 query 是歌名，返回搜索编号；play/queue 的 index 是歌曲编号（从1开始），source=search 选搜索结果，默认 playlist。queue 放下一首，不打断当前歌曲。没有音频理解，歌曲和歌词只是参考资料。",
    parameters = { InputSchema.Obj(properties = buildJsonObject {
        put("action", buildJsonObject { put("type", "string") })
        put("query", buildJsonObject { put("type", "string") })
        put("index", buildJsonObject { put("type", "integer") })
        put("source", buildJsonObject { put("type", "string"); put("description", "playlist 或 search") })
    }, required = listOf("action")) },
    execute = { args ->
        val output = try {
            val obj = args.jsonObject
            val action = obj["action"]?.jsonPrimitive?.content.orEmpty()
            withContext(Dispatchers.Main) { TogetherMusic.init(context) }
            if (!TogetherMusic.state.value.enabled || TogetherMusic.owner != owner) {
                "一起听没有为当前助手打开。可以向用户分享歌名，不能自动播放。"
            } else when (action) {
                "status" -> TogetherMusic.snapshot()
                "lyrics" -> TogetherMusic.state.value.lyrics.take(180).joinToString("\n") { "${it.first / 1000}s ${it.second}" }
                "list" -> JSONArray(TogetherMusic.state.value.songs.mapIndexed { i, song -> JSONObject().put("index", i + 1).put("name", song.name).put("artist", song.artist) }).toString()
                "search" -> {
                    val rows = TogetherMusic.catalog("search", obj["query"]?.jsonPrimitive?.content.orEmpty())
                    withContext(Dispatchers.Main) { TogetherMusic.searchResults = rows }
                    JSONArray(rows.mapIndexed { i, song -> JSONObject().put("index", i + 1).put("name", song.name).put("artist", song.artist) }).toString()
                }
                else -> withContext(Dispatchers.Main) {
                    check(TogetherMusic.state.value.enabled && TogetherMusic.owner == owner) { "一起听已关闭" }
                    when (action) {
                        "pause" -> { TogetherMusic.pause(); "已暂停" }
                        "resume" -> { if (!TogetherMusic.state.value.playing && !TogetherMusic.state.value.loading) TogetherMusic.toggle(); "已提交继续播放，请以播放器状态为准" }
                        "next" -> { TogetherMusic.next(1); "已提交下一首，请以播放器状态为准" }
                        "play", "queue" -> {
                            val i = (obj["index"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0) - 1
                            val search = obj["source"]?.jsonPrimitive?.content == "search"
                            val rows = if (search) TogetherMusic.searchResults else TogetherMusic.state.value.songs
                            val song = rows.getOrNull(i) ?: error("歌曲编号无效，先 list 或 search")
                            if (action == "queue" || search) TogetherMusic.addAndPlay(song, action == "queue") else TogetherMusic.play(i)
                            if (action == "queue") "已排到下一首：${song.name}" else "已提交播放：${song.name}，等待音源加载"
                        }
                        else -> "不支持这个操作"
                    }
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { "音乐操作失败：${e.message}" }
        listOf(UIMessagePart.Text(output))
    }
))
