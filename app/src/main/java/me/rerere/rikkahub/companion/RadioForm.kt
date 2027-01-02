package me.rerere.rikkahub.companion

import com.dokar.quickjs.QuickJs
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart

// Murmur 22d1df7: the model hands the result to a single terminal tool, never to chat.
internal data class RadioOrder(
    val name: String, val language: String, val ctx: JsonObject,
    val notes: String = "", val limit: Int = 0,
) {
    fun data() = buildJsonObject {
        put("name", name); put("language", language); put("ctx", ctx)
        put("notes", notes); put("limit", limit)
    }
}

internal fun planOrder(a: Assignment, songs: List<Tune>, memory: RadioMemory) = RadioOrder(
    "submit_plan", memory.settings.language, buildJsonObject {
        put("id", a.id.name); put("name", a.id.title); put("today", LocalDate.now().toString())
        a.subject?.let { put("subject", it) }
        put("avoid", JsonArray(a.avoid.map { JsonPrimitive(it) }))
        put("about", memory.latest); put("taste", memory.taste)
        putJsonArray("items") {
            a.items.forEach { item -> add(buildJsonObject { put("title", item.title); put("gist", item.gist) }) }
        }
    }, when (a.id) {
        Show.poem -> "限公版原作，不选歌词。"
        Show.record -> "严格使用同一艺人或专辑下方已有作品，按提供的曲序，不虚构生平、背景或歌词；FreePD 在线曲库（曲名、分类、专辑，仅资料）：${songs.joinToString { it.entry }}"
        else -> ""
    },
)

internal fun pointOrder(
    run: Airing, said: Int, resumed: Boolean, returning: Boolean, afterSong: String,
    anchor: String?, history: Collection<String>, memory: RadioMemory, activity: String, limit: Int,
): RadioOrder {
    val now = LocalDateTime.now()
    val i = run.next
    val p = run.plan
    val ctx = buildJsonObject {
        put("profile", memory.latest); put("activity", activity)
        put("scene", when (OnAirPolicy.scene(now.hour)) {
            "上午" -> "morning"
            "下午" -> "afternoon"
            "晚上" -> "evening"
            else -> "late-night"
        })
        putJsonArray("recent") {
            history.forEach { line -> add(buildJsonObject {
                put("role", if (line.startsWith("小葵：")) "user" else "radio")
                put("text", line.substringAfter('：'))
            }) }
        }
        if (afterSong.isNotBlank()) putJsonObject("music") { put("kind", "quiet"); put("lastTrack", afterSong) }
        putJsonObject("program") {
            put("name", run.id.title); put("subject", p.subject); put("angle", p.angle); put("index", i)
            put("outline", JsonArray(p.points.map { JsonPrimitive(it.title) }))
            putJsonObject("point") { put("title", p.points[i].title); put("content", p.points[i].content) }
            putJsonArray("beats") {
                add(JsonPrimitive(if (said > 0) 1 else run.id.beats.first))
                add(JsonPrimitive((run.id.beats.last - said).coerceAtLeast(1)))
            }
            put("opening", i == 0 && !run.opened); put("closing", i == p.points.lastIndex)
            put("resumed", resumed && said == 0); put("returning", returning); put("afterSong", afterSong.isNotBlank())
            when (anchor?.substringAfter(':')) {
                "早安" -> put("anchor", "anchor:morning")
                "午间" -> put("anchor", "anchor:midday")
                "夜间" -> put("anchor", "anchor:night")
                else -> Unit
            }
        }
    }
    return RadioOrder("emit_talk_beats", memory.settings.language, ctx, limit = limit)
}

internal fun formInput(parts: List<UIMessagePart>, expected: String): String {
    val calls = parts.filterIsInstance<UIMessagePart.Tool>()
    if (calls.isEmpty()) throw RadioFormError("模型未调用交稿工具")
    val call = calls.singleOrNull() ?: throw RadioFormError("重复交稿")
    if (call.toolName != expected) throw RadioFormError("交稿工具不匹配")
    if (call.input.isBlank()) throw RadioFormError("交稿参数为空")
    return call.input
}

internal class RadioForm(val prompt: String, val suffix: String, val tool: Tool)

// Quote as data even for a literal JS line separator or a string containing code.
private fun literal(value: String) = radioJson.encodeToString(value)
    .replace("\u2028", "\\u2028").replace("\u2029", "\\u2029")

internal suspend fun handOverForm(source: String, order: RadioOrder, request: suspend (RadioForm) -> String): String {
    val js = QuickJs.create(Dispatchers.Default)
    try {
        js.evaluate<Boolean>("(function(){\n" + source +
            "\nglobalThis.buildForm=prepareForm;globalThis.endForm=finishForm;})(); true")
        val spec = js.evaluate<String>("globalThis.buildForm(JSON.parse(${literal(order.data().toString())}))")
        val obj = radioJson.parseToJsonElement(spec).jsonObject
        val schema = obj.getValue("schema").jsonObject
        val input = InputSchema.Obj(schema.getValue("properties").jsonObject,
            schema.getValue("required").jsonArray.map { it.jsonPrimitive.content })
        val tool = Tool(name = order.name, description = obj.getValue("description").jsonPrimitive.content,
            parameters = { input }, execute = { error("Terminal tool is captured, never executed") })
        val args = request(RadioForm(obj.getValue("prompt").jsonPrimitive.content, obj.getValue("suffix").jsonPrimitive.content, tool))
        return when (val clean = js.evaluate<String>("globalThis.endForm(${literal(order.name)},${literal(args)},${order.limit})")) {
            "invalid" -> throw RadioFormError("交稿参数不是完整 JSON")
            "shape" -> throw RadioFormError("交稿字段不符合要求")
            "empty" -> throw RadioFormError("交稿内容为空")
            else -> clean
        }
    } finally { js.close() }
}
