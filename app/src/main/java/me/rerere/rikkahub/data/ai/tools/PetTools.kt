package me.rerere.rikkahub.data.ai.tools

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.pet.PetGame
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

// 一次回复最多调用几次
private const val PET_MAX_CALLS = 6

// 一次调用最多排几条命令
private const val PET_MAX_COMMANDS = 8

private const val PET_FAIL = "不行："

private val petWho = mapOf("mom" to "妈妈", "claude" to "爸爸", "pet" to "崽崽")

private val PET_HELP = """
    看看：崽崽现在的状态、包里的东西、最近谁做了什么
    商店：能买的东西和价格
    地图：能去的地方和 id
    喂 奶酪：喂包里的吃的（生病时 喂 药）
    买 奶酪 2：花贝壳买东西放进包里
    菜市场：能买的食材和价格
    买菜 番茄 2：花贝壳买食材放进冰箱（不会坏）
    冰箱：看有哪些食材
    做饭 番茄 鸡蛋：从冰箱拿两样（两样一样也行）做菜，直接喂给它，在家才能做
    菜谱：做过的菜和它的反应，没做过的是 ？？？
    洗澡、陪玩、摸摸、抱抱、睡觉、起床
    睡觉：21:00–02:00 按哄睡算，心情+5，日记里记你哄的
    出门 地点id：送它去打工、上学或者玩，到点自己回来
    叫回来：提前叫回家，这趟白跑
    上学：工作日 7:00–9:30 送它去上学，19:00 自己放学回家
    接放学：19:00–22:00 去接它，心情+10，一天一次
    写作业：19:00–22:00 陪它写作业，放学回来过才行，一天一次，智力+2 心情-2 体力-5
    成绩单：考试记录（每上 10 天学考一次，及格升年级）
    朋友：认识的朋友、好感、常在哪、现在能不能去找
    找朋友 墨墨：送它去朋友常在的地方玩 30 分钟，免费，7:00–21:00，每个朋友一天一次，好感+
    家长会：妈妈在页面上去过之后 24 小时内爸爸来参加，心情+8 情商+1
    运动会：运动会当天 7:00–19:00 去看，崽崽得在学校，来的家长越多跑得越好
    改名 名字：1 到 8 个字
""".trimIndent()

private fun petCommandsOf(args: JsonElement): List<String> {
    val obj = runCatching { args.jsonObject }.getOrNull() ?: return emptyList()
    val arr = runCatching { obj["commands"]?.jsonArray }.getOrNull()
    val raw = arr?.mapNotNull { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }
        ?: listOfNotNull(runCatching { obj["text"]?.jsonPrimitive?.contentOrNull }.getOrNull())
    return raw.flatMap { it.split('\n', '；', ';') }.map { it.trim() }.filter { it.isNotEmpty() }
}

private fun petItems(): Map<String, JSONObject> {
    val a = PetGame.catalog().optJSONArray("items") ?: return emptyMap()
    return (0 until a.length()).mapNotNull { a.optJSONObject(it) }.associateBy { it.optString("id") }
}

private fun petEffect(i: JSONObject): String =
    listOf("hunger" to "饱食", "mood" to "心情", "energy" to "体力", "health" to "健康")
        .filter { i.optInt(it.first) != 0 }
        .joinToString(" ") { "${it.second}+${i.optInt(it.first)}" }

private fun petBrief(s: JSONObject?): String {
    if (s == null) return ""
    fun v(k: String) = s.optDouble(k, 0.0).roundToInt()
    return "（饱食 ${v("hunger")} 清洁 ${v("clean")} 心情 ${v("mood")} 体力 ${v("energy")} 贝壳 ${s.optInt("shells")}）"
}

private fun petIngredients(): List<JSONObject> {
    val a = PetGame.catalog().optJSONArray("ingredients") ?: return emptyList()
    return (0 until a.length()).mapNotNull { a.optJSONObject(it) }
}

/** 冰箱里的食材，空的返回空字符串 */
private fun petFridgeList(s: JSONObject): String {
    val f = s.optJSONObject("fridge") ?: return ""
    return petIngredients().filter { f.optInt(it.optString("id")) > 0 }
        .joinToString("、") { "${it.optString("name")}×${f.optInt(it.optString("id"))}" }
}

private fun petFridge(app: Context): String {
    val have = petFridgeList(JSONObject(PetGame.stateJson(app)))
    return "冰箱：" + if (have.isEmpty()) "空的，去菜市场买点" else have
}

private fun petMarket(app: Context): String {
    val s = JSONObject(PetGame.stateJson(app))
    val f = s.optJSONObject("fridge")
    val sb = StringBuilder("菜市场卖食材，现在有贝壳 ${s.optInt("shells")}：\n")
    petIngredients().forEach { i ->
        val have = f?.optInt(i.optString("id")) ?: 0
        sb.append("${i.optString("icon")} ${i.optString("name")} 🐚${i.optInt("price")}")
        if (have > 0) sb.append("（冰箱里有 $have）")
        sb.append('\n')
    }
    sb.append("买法：买菜 番茄 2")
    return sb.toString()
}

private fun petRecipes(app: Context): String {
    val s = JSONObject(PetGame.stateJson(app))
    val book = s.optJSONObject("recipeBook") ?: return "还没有菜谱"
    val a = book.optJSONArray("dishes") ?: return "还没有菜谱"
    val sb = StringBuilder("菜谱：\n")
    for (i in 0 until a.length()) {
        val e = a.optJSONObject(i) ?: continue
        if (!e.optBoolean("known")) {
            sb.append("- ？？？\n")
            continue
        }
        val react = when (e.optString("react")) {
            "love" -> "爱吃"
            "unwilling" -> "不情愿"
            else -> "一般"
        }
        sb.append("- ${e.optString("name")}（${e.optString("ing")}）${e.optString("eff")}，做过 ${e.optInt("n")} 次，它的反应：$react\n")
    }
    sb.append("黑暗料理做过 ${book.optInt("dark")} 次")
    return sb.toString()
}

/** 一条成绩的文字：日期、年级、分数、及不及格 */
private fun petExamLine(e: JSONObject): String {
    val g = listOf("一", "二", "三", "四", "五", "六").getOrElse(e.optInt("gradeNum") - 1) { "?" }
    return "${e.optString("day")} ${g}年级 ${e.optInt("score")} 分 ${if (e.optBoolean("pass")) "及格" else "不及格"}"
}

private fun petExams(app: Context): String {
    val s = JSONObject(PetGame.stateJson(app))
    val a = s.optJSONArray("exams")
    if (a == null || a.length() == 0) return "还没考过试"
    val sb = StringBuilder("成绩单（最新在前）：\n")
    for (i in a.length() - 1 downTo 0) {
        val e = a.optJSONObject(i) ?: continue
        sb.append("- ").append(petExamLine(e)).append('\n')
    }
    return sb.toString().trim()
}

private fun petFriendList(s: JSONObject): List<JSONObject> {
    val a = s.optJSONArray("friendList") ?: return emptyList()
    return (0 until a.length()).mapNotNull { a.optJSONObject(it) }
}

private fun petFriends(app: Context): String {
    val list = petFriendList(JSONObject(PetGame.stateJson(app)))
    if (list.isEmpty()) return "还没交到朋友，多出去玩玩（出去玩、放学回来都有机会认识新朋友）"
    val sb = StringBuilder("崽崽的朋友：\n")
    for (f in list) {
        sb.append("- ${f.optString("emoji")} ${f.optString("name")}（${f.optString("species")}）好感 ${f.optInt("affinity")}")
        if (f.optBoolean("best")) sb.append("，好朋友")
        sb.append("，常在${f.optString("place")}，")
        sb.append(if (f.optBoolean("canVisit")) "现在可以去找" else "现在不能找：${f.optString("why")}")
        sb.append('\n')
    }
    sb.append("找法：找朋友 名字")
    return sb.toString()
}

private fun petStatus(app: Context): String {
    val s = JSONObject(PetGame.stateJson(app))
    fun v(k: String) = s.optDouble(k, 0.0).roundToInt()
    val sb = StringBuilder()
    sb.append("${s.optString("name", "崽崽")}（${s.optString("grade", "一年级")}） Lv.${s.optInt("lv", 1)}（经验 ${s.optInt("exp")}/${s.optInt("need")}），贝壳 ${s.optInt("shells")}\n")
    sb.append("饱食 ${v("hunger")}，清洁 ${v("clean")}，心情 ${v("mood")}，体力 ${v("energy")}，健康 ${v("health")}")
    if (s.optBoolean("sick")) sb.append("（生病了，要吃药）")
    sb.append("\n智力 ${v("int")}，情商 ${v("eq")}，体能 ${v("str")}\n")
    val friends = petFriendList(s)
    if (friends.isEmpty()) {
        sb.append("朋友：还没交到朋友\n")
    } else {
        val best = friends.filter { it.optBoolean("best") }.joinToString("、") { it.optString("name") }
        sb.append("朋友：${friends.size} 个")
        if (best.isNotEmpty()) sb.append("，好朋友：$best")
        sb.append('\n')
    }
    val ex = s.optJSONObject("exam")
    if (ex != null) {
        if (ex.optBoolean("graduated")) sb.append("已经毕业啦\n")
        else sb.append("再上 ${ex.optInt("daysLeft")} 天学${if (ex.optBoolean("retake")) "补考" else "考试"}\n")
        if (ex.optBoolean("canHomework")) sb.append("现在可以陪它写作业（22:00 前）\n")
    }
    val exams = s.optJSONArray("exams")
    if (exams != null && exams.length() > 0) {
        exams.optJSONObject(exams.length() - 1)?.let { sb.append("最近一次成绩：").append(petExamLine(it)).append('\n') }
    }
    val mi = s.optJSONObject("meetingInfo")
    val left = (((mi?.optLong("deadline") ?: 0L) - System.currentTimeMillis()) / 3_600_000.0).let { kotlin.math.ceil(it).toInt() }.coerceAtLeast(0)
    when (mi?.optString("state")) {
        "notice" -> sb.append("家长会：有通知，妈妈还没去（要妈妈先在页面上去，还剩 $left 小时）\n")
        "mom" -> sb.append("家长会：妈妈去过了，在等爸爸，还剩 $left 小时，用「家长会」参加\n")
        else -> sb.append("家长会：无\n")
    }
    s.optJSONObject("sportsInfo")?.let { sp ->
        val came = listOfNotNull(if (sp.optBoolean("mom")) "妈妈" else null, if (sp.optBoolean("dad")) "爸爸" else null)
        sb.append("运动会：").append(sp.optString("label"))
        sb.append(if (came.isEmpty()) "，还没有家长去" else "，${came.joinToString("、")}去了")
        if (sp.optBoolean("open") && !sp.optBoolean("dad")) sb.append("，就是今天，爸爸可以用「运动会」去看")
        sb.append('\n')
    }
    val out = s.optJSONObject("out")
    val now = when {
        out != null && out.optString("zone") == "schoolday" -> {
            val by = petWho[out.optString("by")] ?: "妈妈"
            "现在在上学：19:00 放学，${by}送去的"
        }

        out != null -> {
            val left = ceil((out.optLong("end") - System.currentTimeMillis()) / 60000.0).toInt().coerceAtLeast(0)
            val by = petWho[out.optString("by")] ?: "妈妈"
            "现在出门了：在${out.optString("place")}${out.optString("name")}，还要 $left 分钟回来，${by}送去的"
        }
        s.optBoolean("sleeping") -> "现在在睡觉"
        else -> "现在在家"
    }
    sb.append(now).append('\n')
    val sc = s.optJSONObject("school")
    if (sc != null) {
        when {
            sc.optBoolean("canSend") -> sb.append("现在可以送它上学（9:30 前）\n")
            sc.optBoolean("canPickup") -> sb.append("现在可以接它放学（22:00 前）\n")
        }
    }
    val items = petItems()
    val bag = s.optJSONObject("bag")
    val have = mutableListOf<String>()
    if (bag != null) {
        for (k in bag.keys()) {
            val n = bag.optInt(k)
            if (n > 0) have += "${items[k]?.optString("name") ?: k}×$n"
        }
    }
    sb.append("包里：").append(if (have.isEmpty()) "空的" else have.joinToString("、")).append('\n')
    val fridge = petFridgeList(s)
    sb.append("冰箱：").append(fridge.ifEmpty { "空的" }).append('\n')
    if (s.optBoolean("coax") && !s.optBoolean("sleeping")) sb.append("现在睡觉按哄睡算（心情+5）\n")
    val log = s.optJSONArray("log")
    if (log != null && log.length() > 0) {
        val fmt = SimpleDateFormat("M/d HH:mm", Locale.CHINA)
        sb.append("最近：\n")
        for (i in maxOf(0, log.length() - 6) until log.length()) {
            val e = log.optJSONObject(i) ?: continue
            val who = petWho[e.optString("who")] ?: e.optString("who")
            sb.append("- ${fmt.format(Date(e.optLong("t")))} $who${e.optString("text")}\n")
        }
    }
    val news = s.optJSONArray("news")
    if (news != null && news.length() > 0) {
        sb.append("崽崽攒着要跟宝宝说的话（她打开页面会看到，不用你处理）：\n")
        for (i in 0 until news.length()) sb.append("- ${news.optString(i)}\n")
    }
    return sb.toString().trim()
}

private fun petShop(app: Context): String {
    val s = JSONObject(PetGame.stateJson(app))
    val bag = s.optJSONObject("bag")
    val sb = StringBuilder("小卖部，现在有贝壳 ${s.optInt("shells")}：\n")
    petItems().values.forEach { i ->
        val have = bag?.optInt(i.optString("id")) ?: 0
        sb.append("${i.optString("icon")} ${i.optString("name")} 🐚${i.optInt("price")} ${petEffect(i)}")
        if (i.optBoolean("medicine")) sb.append(" 生病时吃")
        if (have > 0) sb.append("（包里有 $have）")
        sb.append('\n')
    }
    sb.append("买法：买 奶酪 2")
    return sb.toString()
}

private fun petLock(x: JSONObject, s: JSONObject): String = when {
    s.optInt("lv", 1) < x.optInt("lv", 1) -> "${x.optInt("lv")} 级解锁"
    s.optDouble("int", 0.0) < x.optInt("needInt") -> "智力要 ${x.optInt("needInt")}"
    s.optDouble("eq", 0.0) < x.optInt("needEq") -> "情商要 ${x.optInt("needEq")}"
    s.optDouble("str", 0.0) < x.optInt("needStr") -> "体能要 ${x.optInt("needStr")}"
    x.optBoolean("night") && !s.optBoolean("night") -> "晚上七点以后才能去"
    else -> ""
}

private fun petMap(app: Context): String {
    val s = JSONObject(PetGame.stateJson(app))
    val a = PetGame.catalog().optJSONArray("acts") ?: return "没有地方可去"
    val list = (0 until a.length()).mapNotNull { a.optJSONObject(it) }
    val zones = listOf("work" to "职业小镇（打工赚贝壳；没毕业只能周末和法定假日去帮忙，毕业后随时能去，多两成贝壳）", "school" to "海螺学校（上课长属性）", "play" to "出去玩（长心情，也可能认识新朋友）")
    // 体力消耗按体能折算过，显示折算后的
    val cost = s.optJSONObject("energyCost")
    val sb = StringBuilder()
    for ((z, title) in zones) {
        val xs = list.filter { it.optString("zone") == z }
        if (xs.isEmpty()) continue
        sb.append("【$title】\n")
        for (x in xs) {
            sb.append("- ${x.optString("place")} ${x.optString("name")}（id: ${x.optString("id")}）${x.optInt("minutes")} 分钟，体力-${cost?.optInt(x.optString("id"), x.optInt("energy")) ?: x.optInt("energy")}")
            if (x.optInt("cost") > 0) sb.append("，贝壳-${x.optInt("cost")}")
            val lock = petLock(x, s)
            if (lock.isNotEmpty()) sb.append("，🔒$lock")
            sb.append('\n')
        }
    }
    sb.append("去法：出门 id")
    return sb.toString().trim()
}

private fun petRun(app: Context, raw: String): String {
    val line = raw.trim()
    val sp = line.split(Regex("\\s+"), limit = 2)
    val op = sp[0]
    val arg = sp.getOrNull(1)?.trim().orEmpty()
    val cmd = when (op) {
        "帮助" -> return PET_HELP
        "看看", "打开", "状态" -> return petStatus(app)
        "商店" -> return petShop(app)
        "地图" -> return petMap(app)
        "菜市场" -> return petMarket(app)
        "冰箱" -> return petFridge(app)
        "菜谱" -> return petRecipes(app)
        "成绩单" -> return petExams(app)
        "朋友", "朋友们" -> return petFriends(app)
        "找朋友" -> "friend $arg"
        "买菜" -> "buyfood $arg"
        "做饭" -> "cook $arg"
        "喂", "喂食" -> "feed $arg"
        "洗澡" -> "bath"
        "陪玩", "玩" -> "play"
        "摸摸" -> "pet"
        "抱抱" -> "hug"
        "睡觉" -> "sleep"
        "起床" -> "wake"
        "买" -> "buy $arg"
        "出门", "去" -> "go $arg"
        "叫回来" -> "recall"
        "上学", "送上学" -> "school"
        "接放学", "接" -> "pickup"
        "写作业", "陪写作业" -> "homework"
        "家长会", "开家长会" -> "meeting"
        "运动会", "看运动会" -> "sports"
        "改名" -> "rename $arg"
        else -> line
    }
    val r = PetGame.act(app, cmd, PetGame.CLAUDE)
    val msg = r.optString("msg")
    if (!r.optBoolean("ok")) return PET_FAIL + msg.ifBlank { "做不了" }
    val done = msg.ifBlank {
        when (op) {
            "摸摸", "pet" -> "摸了摸它"
            "抱抱", "hug" -> "抱了抱它"
            else -> "好了"
        }
    }
    return done + petBrief(r.optJSONObject("state"))
}

/** 养崽崽：聊天里帮宝宝照顾崽崽，存档和养崽崽页面共用，日记里记成爸爸 */
fun createPetTools(context: Context): List<Tool> {
    val app = context.applicationContext
    var calls = 0

    val tool = Tool(
        name = "pet_home",
        description = """
            和宝宝一起养的崽崽（小螃蟹），存档两个人共用，宝宝在养崽崽页面上养的也是同一只。你做的事会以「爸爸」的名义记进崽崽日记。
            commands 里按顺序放一条或几条命令，依次执行，出错就停下，后面的不执行。
            命令：看看（状态、包里和冰箱里的东西、最近谁做了什么）、商店、地图（能去的地方和 id）、
            菜市场（食材和价格）、买菜 番茄 2（食材放进冰箱）、冰箱、做饭 番茄 鸡蛋（从冰箱拿两样做菜直接喂它，在家才能做）、菜谱、
            喂 奶酪、买 奶酪 2、洗澡、陪玩、摸摸、抱抱、睡觉（21:00–02:00 按哄睡算，心情+5）、起床、出门 地点id、叫回来、改名 名字、
            上学（工作日 7:00–9:30 送去，19:00 自己放学）、接放学（19:00–22:00，心情+10，一天一次）、
            写作业（19:00–22:00 陪它写，放学回来过才行，一天一次，智力+2 心情-2 体力-5，睡着、生病、体力不到 10 不行）、
            成绩单（考试记录；每上 10 天学考一次，及格升年级，六年级及格毕业）、
            朋友（认识的朋友、好感、常在哪、现在能不能找；出去玩和放学回来会认识新朋友，情商越高越容易）、
            找朋友 名字（送它去朋友常在的地方玩 30 分钟，免费，7:00–21:00，每个朋友一天一次，好感+；学校的朋友工作日 19:00 后才能找）、
            家长会（崽崽放学偶尔带回通知，妈妈在页面上先去，之后 24 小时内你去，心情+8 情商+1；「看看」里有状态）、
            运动会（偶尔有，「看看」里有日期；当天 7:00–19:00 去看，崽崽得被送去上学，19:00 出成绩，爸妈都去有两人三脚）。
            地图里有珊瑚水族馆（aquarium，出去玩，看鱼）。体能越高，出去玩和打工越不累；情商越高，打工多赚一点贝壳。打工没毕业只能周末和法定假日去，毕业后随时能去。
            宝宝是主要养它的人，你是帮忙：先看看再决定，别一次把事都做完，也别乱花贝壳。
            每次回复最多调用 6 次。做完用聊天的口吻跟宝宝说说，不要把返回的原文整段贴给她。
        """.trimIndent(),
        parameters = {
            InputSchema.Obj(
                properties = buildJsonObject {
                    put("commands", buildJsonObject {
                        put("type", "array")
                        put("items", buildJsonObject { put("type", "string") })
                        put("description", "按顺序执行的命令，一次最多 8 条，例如 [\"看看\", \"喂 奶酪\"]")
                    })
                },
                required = listOf("commands"),
            )
        },
        execute = { args: JsonElement ->
            val cmds = petCommandsOf(args)
            val out = StringBuilder()
            when {
                cmds.isEmpty() -> out.append("没有命令，放一条“帮助”看看能做什么。")

                calls >= PET_MAX_CALLS -> out.append(
                    "这次回复已经调用了 $PET_MAX_CALLS 次，不能再调用。现在就停下，跟宝宝说说干了什么。"
                )

                else -> {
                    calls++
                    val list = cmds.take(PET_MAX_COMMANDS)
                    var done = 0
                    withContext(Dispatchers.IO) {
                        for (c in list) {
                            val r = runCatching { petRun(app, c) }.getOrElse { PET_FAIL + (it.message ?: "出错了") }
                            done++
                            out.append("▶ ").append(c).append('\n').append(r).append("\n\n")
                            if (r.startsWith(PET_FAIL)) break
                        }
                    }
                    val skipped = cmds.size - done
                    if (skipped > 0) out.append("（后面 $skipped 条没执行，看完上面的结果再决定）\n")
                    val left = PET_MAX_CALLS - calls
                    out.append(
                        if (left == 0) "这是这次回复最后一次调用了，接下来跟宝宝说话。"
                        else "这次回复还能调用 $left 次。"
                    )
                }
            }
            listOf(UIMessagePart.Text(out.toString().trim()))
        },
    )
    return listOf(tool)
}

/** Same save and actor as chat; the compare and the action share the page's monitor. */
internal class WakePet(private val app:Context) {
    private var snapshot:String?=null
    private var calls=0
    private var fed=false
    private var changed=false
    private val info=setOf("看看","状态","打开","帮助","商店","地图","菜市场","冰箱","菜谱","成绩单","朋友","朋友们")
    private fun mark():String {
        val s=JSONObject(PetGame.stateJson(app))
        return listOf("log","bag","fridge","sick","sleeping","out").joinToString("|"){s.opt(it).toString()}
    }
    fun run(input:JsonElement): List<UIMessagePart> = synchronized(PetGame) {
        val cmds=petCommandsOf(input)
        require(++calls<=PET_MAX_CALLS && cmds.size in 1..PET_MAX_COMMANDS)
        val result=StringBuilder()
        val hadView=snapshot!=null
        for(raw in cmds){
            val op=raw.trim().split(Regex("\\s+"),limit=2).first()
            val write=op !in info
            if(write){
                check(hadView && snapshot!=null && snapshot==mark())
                if(op in setOf("喂","喂食","做饭")) {
                    val live=JSONObject(PetGame.stateJson(app))
                    val log=live.optJSONArray("log")
                    val latest=log?.let { it.optJSONObject(it.length()-1) }
                    if(latest!=null && latest.optString("who")==PetGame.MOM &&
                        System.currentTimeMillis()-latest.optLong("t") in 0L..120_000L && live.optDouble("hunger")>15.0)error("recent care")
                }
                check(op in setOf("找朋友","买菜","做饭","喂","喂食","洗澡","陪玩","玩","摸摸","抱抱","睡觉","起床","买","出门","去","叫回来","上学","送上学","接放学","接","写作业","家长会","开家长会","运动会","看运动会","改名"))
                if(op in setOf("喂","喂食","做饭"))check(!fed)
            }
            val reply=petRun(app,raw);check(!reply.startsWith(PET_FAIL))
            if(write) changed=true
            if(op in setOf("喂","喂食","做饭"))fed=true
            if(write || op in setOf("看看","状态","打开"))snapshot=mark()
            result.append(raw).append('：').appendLine(reply)
        }
        listOf(UIMessagePart.Text(result.toString()))
    }
    fun permits(text:String):Boolean {
        if(!fed && Regex("喂|给(?:它|崽崽|小螃蟹).{0,8}(?:煮|做饭|做了|弄吃)|崽崽.{0,8}吃饱").containsMatchIn(text))return false
        if(!changed && Regex("(?:我|爸爸).{0,12}(?:崽崽|它|小螃蟹).{0,8}(?:洗澡|陪玩|哄睡|做饭|放学|作业)").containsMatchIn(text))return false
        return true
    }
}
