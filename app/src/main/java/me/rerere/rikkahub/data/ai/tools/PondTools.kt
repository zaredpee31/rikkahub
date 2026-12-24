package me.rerere.rikkahub.data.ai.tools

import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.*
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.companion.StashApi

internal fun createPondTools(): List<Tool> {
    // Keep the revision local to this tool loop, never shared across chats.
    val lock = Mutex()
    var revision: String? = null
    return listOf(Tool(
        name = "pond_care",
        description = "共养的虚拟池塘。先「查看」不推进。每次一条：状态、凝视、图鉴、趋势、年鉴、万物志；照料用投放/移除 物种 数量、投喂、清理、凿冰、落叶床、取名、选择 序号。观察过一天，等待 1-7 过多天。只问不推进，遇待选先问。",
        parameters = { InputSchema.Obj(properties = buildJsonObject {
            put("cmd", buildJsonObject { put("type", "string") })
        }, required = listOf("cmd")) },
        execute = { args ->
            val output = lock.withLock {
                val cmd = args.jsonObject["cmd"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                val previous = revision
                if (cmd != "查看" && previous == null) return@withLock "请先用「查看」读取池塘。"
                revision = null
                try {
                    val body = buildJsonObject {
                        put("op", "chat")
                        put("cmd", cmd)
                        put("id", UUID.randomUUID().toString())
                        if (cmd != "查看" && previous != null) put("revision", previous)
                    }
                    val result = StashApi.call("POST", "pond", body)
                    if (result["ok"]?.jsonPrimitive?.booleanOrNull == true) {
                        revision = result["revision"]?.jsonPrimitive?.contentOrNull
                    }
                    when {
                        result["inactive"]?.jsonPrimitive?.booleanOrNull == true -> "池塘尚未开放。"
                        result["denied"]?.jsonPrimitive?.booleanOrNull == true -> "池塘未执行，请检查指令和服务版本。"
                        else -> result["text"]?.jsonPrimitive?.contentOrNull ?: "未确认，先查看，不重复操作。"
                    }
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    "池塘请求未确认，先查看，不重复操作。"
                }
            }
            listOf(UIMessagePart.Text(output))
        },
    ))
}
