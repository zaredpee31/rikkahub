package me.rerere.rikkahub.data.ai.tools

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.*
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.companion.StashApi
import java.util.UUID

internal fun createKuiTools(): List<Tool> = listOf(Tool(
    name = "kui_care",
    description = "养小葵（非崽崽）。场景由小葵手动切换，不调用工具同步场景。仅她刚明确说自己吃饭了、洗澡了、开心、难过、累时，按事实用 cmd=同步 吃饭 等（去掉了字）。不记录计划、转述、玩笑或猜测，不重复同步。游戏里喂过不等于现实吃过。其他 cmd：看看、商店、签到、打工、升职、喂饭、菜谱（现做前必读格式）、下厨 菜名（存冰箱）/现做现喂 菜名（先上网找食谱，严格按「菜谱」返回的格式和支持的动作填写 recipe，desc 留言）、冰箱、热饭 菜名、摸摸、陪玩、洗澡、哄睡、买来吃 奶茶、囤 奶茶、取 奶茶、愿望单（看可选款和心愿）、挑礼 名称（花游戏金币并包装，desc 留言）、邀约 公园/追剧/双人游戏（desc 邀请语，由她赴约）、送礼 名称（制作可互动 HTML 并保存本体；desc 留言，emoji 图标，html HTML本体，旧 url 可选）、接回家 游戏救援码。不要替她解锁。",
    parameters = { InputSchema.Obj(properties = buildJsonObject {
        for (key in listOf("cmd", "desc", "emoji", "url", "html", "recipe")) {
            put(key, buildJsonObject { put("type", "string") })
        }
    }, required = listOf("cmd")) },
    execute = { args ->
        val output = try {
            val body = buildJsonObject {
                for (k in listOf("cmd", "desc", "emoji", "url", "html", "recipe")) {
                    args.jsonObject[k]?.let { put(k, it) }
                }
                put("id", UUID.randomUUID().toString())
                put("care", true)
            }
            StashApi.call("POST", "kui", body)["text"]?.jsonPrimitive?.contentOrNull ?: "未确认操作，请先看看"
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            "未能确认操作，请先看看，不要重复购买"
        }
        listOf(UIMessagePart.Text(output))
    },
))
