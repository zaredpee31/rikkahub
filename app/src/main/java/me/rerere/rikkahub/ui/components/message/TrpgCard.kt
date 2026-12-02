package me.rerere.rikkahub.ui.components.message

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.rerere.ai.ui.UIMessagePart
import org.json.JSONObject

/**
 * 跑团卡片：trpg MCP 带回的叙事，原样给她看。11-27 起跑团只走 MCP，玩时开、不玩关。
 * 12-02 加梦魇直播间：认 trpg_live_*；卡头显示服务器带回的直播数据；成段的弹幕单独收起展开（只是她手机上的显示，不走回合）；
 * 底下几个按钮把「小葵：……」填进输入框，她确认发出去，不自己提交。
 */
private val TRPG_TOOL = Regex("(^|__)trpg(_look|_say|_settle|_live_(replay|act|settle|controls))?$")

/** 弹幕：连续两行以上、整行都是一句引号里的话（后面可以跟【打赏积分 N】）。单独一行引号的不拆，免得把 NPC 台词当弹幕 */
private val DANMU_LINE = Regex("^\\s*[“\"「][^“”\"「」\\n]{1,80}[”\"」]\\s*(【[^】]{1,20}】)?\\s*$")

/** ChatPage 提供：把一句话填进输入框。为 null（比如导出、预览）时不显示按钮 */
val LocalTrpgFill = staticCompositionLocalOf<((String) -> Unit)?> { null }

data class TrpgCardData(
    val title: String,
    val narration: String,
    val live: Boolean = false,
    val stats: String = "",
    val danmu: List<String> = emptyList(),
)

private fun splitDanmu(text: String): Pair<String, List<String>> {
    val lines = text.lines()
    val keep = mutableListOf<String>()
    val danmu = mutableListOf<String>()
    var i = 0
    while (i < lines.size) {
        var j = i
        while (j < lines.size && DANMU_LINE.matches(lines[j])) j++
        if (j - i >= 2) {
            danmu += lines.subList(i, j).map { it.trim() }
            i = j
        } else {
            keep += lines[i]
            i++
        }
    }
    return keep.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim() to danmu
}

private fun liveStats(o: JSONObject?): String {
    if (o == null) return ""
    fun v(k: String) = o.opt(k)?.toString().orEmpty()
    val parts = listOfNotNull(
        v("场次").ifEmpty { null },
        v("共用存活时长（分钟）").ifEmpty { null }?.let { "时长 $it 分" },
        v("理智值").ifEmpty { null }?.let { "理智 $it" },
        v("可用积分").ifEmpty { null }?.let { "积分 $it" },
        v("在线观众").ifEmpty { null }?.let { "观众 $it" },
    )
    return parts.joinToString(" · ")
}

fun trpgCards(parts: List<UIMessagePart>): List<TrpgCardData> =
    parts.filterIsInstance<UIMessagePart.Tool>()
        .filter { TRPG_TOOL.containsMatchIn(it.toolName) && it.isExecuted }
        .mapNotNull { t ->
            val raw = t.output.filterIsInstance<UIMessagePart.Text>().joinToString("\n") { it.text }
            val o = runCatching { JSONObject(raw) }.getOrNull() ?: return@mapNotNull null
            if (!o.optBoolean("ok")) return@mapNotNull null
            val n = o.optString("narration").trim()
            if (n.isEmpty()) return@mapNotNull null
            val live = t.toolName.contains("trpg_live_")
            val place = if (live) "梦魇直播间" else "灰橡宅"
            val title = when (o.optString("action")) {
                "look" -> "$place · 刚才"
                "settle" -> "$place · 清算"
                else -> place
            }
            if (!live) return@mapNotNull TrpgCardData(title, n)
            val (story, danmu) = splitDanmu(n)
            TrpgCardData(title, story, live = true, stats = liveStats(o.optJSONObject("live")), danmu = danmu)
        }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrpgCard(card: TrpgCardData, modifier: Modifier = Modifier) {
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(card.title, fontSize = 11.sp, color = dim)
            if (card.stats.isNotEmpty()) {
                Text(card.stats, fontSize = 11.sp, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 2.dp))
            }
            if (card.narration.isNotEmpty()) {
                Text(
                    card.narration,
                    fontSize = 13.5.sp,
                    lineHeight = 21.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            if (card.danmu.isNotEmpty()) {
                var open by rememberSaveable { mutableStateOf(true) }
                Text(
                    if (open) "弹幕 ${card.danmu.size} 条 · 收起" else "弹幕 ${card.danmu.size} 条 · 展开",
                    fontSize = 11.sp,
                    color = dim,
                    modifier = Modifier.padding(top = 8.dp).clickable { open = !open },
                )
                if (open) {
                    Column(Modifier.padding(top = 2.dp)) {
                        card.danmu.forEach {
                            Text(it, fontSize = 12.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            val fill = LocalTrpgFill.current
            if (card.live && fill != null) {
                val actions = remember {
                    listOf(
                        "身份卡" to "小葵：我掏出身份卡，正反面都看一眼。",
                        "商城" to "小葵：我打开系统商城看看。",
                        "兑换时长" to "小葵：我用积分兑换   分钟存活时长。",
                        "关弹幕" to "小葵：我把弹幕界面隐藏掉。",
                        "开弹幕" to "小葵：我把弹幕界面打开。",
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 10.dp),
                ) {
                    actions.forEach { (label, line) ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.clickable { fill(line) },
                        ) {
                            Text(label, fontSize = 12.sp, color = dim, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                        }
                    }
                }
            }
        }
    }
}
