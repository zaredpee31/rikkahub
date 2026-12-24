package me.rerere.rikkahub.companion

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.*
import me.rerere.rikkahub.R
import java.util.UUID

private val pondInk=Color(0xFF584C65)
private val pondRose=Color(0xFF924B6A)
private val pondTint=Color(0xFFF6DFEB)
private val paperP=Color(0xFFFFFAFC)
internal fun JsonObject.strP(k:String)=(this[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
internal fun JsonObject.num(k:String)=strP(k).toIntOrNull()?:0
internal fun JsonObject.rowsP(k:String)=(this[k] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
internal fun JsonObject.rowsText(k:String)=(this[k] as? JsonArray)?.mapNotNull{(it as? JsonPrimitive)?.contentOrNull}.orEmpty()
internal fun JsonObject.obj(k:String)=this[k] as? JsonObject ?: JsonObject(emptyMap())
internal fun JsonObject.population()=rowsP("populations").flatMap { it.rowsP("species") }.filter { it.num("count")>0 }.associate { it.strP("name") to it.num("count") }
private suspend fun pondCall(body:JsonObject)=StashApi.call("POST","pond",body)

@Composable
private fun LineP(label:String, strong:Boolean=false) {
    Text(label,color=if(strong) pondRose else pondInk,fontSize=14.sp,lineHeight=21.sp,
        fontWeight=if(strong) FontWeight.SemiBold else FontWeight.Normal,modifier=Modifier.padding(vertical=4.dp))
}
@Composable
private fun ActionP(label:String,modifier:Modifier=Modifier,active:Boolean=false,enabled:Boolean=true,tap:()->Unit) {
    val shape=RoundedCornerShape(12.dp)
    Box(modifier.clip(shape).background(if(active) pondTint else Color.Transparent)
        .clickable(enabled=enabled,role=Role.Button,onClick=tap).heightIn(min=44.dp).padding(horizontal=6.dp),contentAlignment=Alignment.Center){
        Text(label,color=if(!enabled) Color.Gray else if(active) pondRose else pondInk,fontSize=14.sp)
    }
}
@Composable
private fun TabsP(list:List<String>,sel:Int,set:(Int)->Unit) {
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(3.dp)) {
        list.forEachIndexed { i,title -> ActionP(title,Modifier.weight(1f),sel==i){set(i)} }
    }
}
@Composable
private fun PondAbout() {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(
            "关于瓶中生态", fontSize = 12.sp, color = pondInk.copy(alpha = 0.76f),
            modifier = Modifier.clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button) { open = true }
                .padding(horizontal = 14.dp, vertical = 14.dp)
        )
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            containerColor = paperP,
            title = { Text("关于瓶中生态", color = pondInk, fontSize = 18.sp) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("生态引擎原作 · 南山君", color = pondRose, fontSize = 14.sp)
                    Spacer(Modifier.height(12.dp))
                    Text("Required Notice: Copyright (c) 2026 南山君 (https://github.com/Zizuixixiang/cedareco)\nhttps://polyformproject.org/licenses/noncommercial/1.0.0", color = pondInk, fontSize = 12.sp, lineHeight = 19.sp)
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text("关闭", color = pondRose) } }
        )
    }
}

@Composable
internal fun PondPanel(close:()->Unit) {
    val atlas=ImageBitmap.imageResource(R.drawable.pond_fauna)
    var response by remember { mutableStateOf<JsonObject?>(null) }
    var view by rememberSaveable { mutableIntStateOf(0) }
    var section by rememberSaveable { mutableIntStateOf(0) }
    var play by rememberSaveable { mutableStateOf(true) }
    var action by remember { mutableStateOf("") }
    var request by rememberSaveable { mutableStateOf("") }
    var serial by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(true) }
    var status by rememberSaveable { mutableStateOf("") }
    var problem by remember { mutableStateOf("") }
    var history by remember { mutableStateOf(listOf<String>()) }
    var page by remember { mutableIntStateOf(0) }
    var more by remember { mutableStateOf(false) }
    LaunchedEffect(serial) {
        busy=true;problem=""
        try {
            if(request.isNotEmpty()) {
                val r=pondCall(Json.parseToJsonElement(request).jsonObject)
                status=when {
                    r.strP("conflict")=="true" || r.strP("denied")=="true" -> "池塘已经有变化，先看看最新情况。"
                    r.strP("inactive")=="true" -> error("inactive")
                    r.obj("result").strP("ok")=="true" -> r.obj("result").strP("message")
                    else -> error("unknown")
                }
                action="";request="";response=null
            }
            if(more) {
                val r=pondCall(buildJsonObject {put("op","older");put("page",page+1)})
                if(r.strP("revision")==response?.strP("revision")) {
                    history=r.obj("data").rowsText("timeline")+history;page++
                    return@LaunchedEffect
                }
                status="年鉴更新了，已返回最新的一页。"
            }
            val fresh=pondCall(buildJsonObject{put("op","overview")})
            if(fresh.strP("inactive")=="true") {response=null;problem="池塘还没有开池。"}
            else {
                check(fresh.strP("revision").isNotEmpty() && "day" in fresh.obj("data"))
                response=fresh;history=fresh.obj("data").obj("annals").rowsText("timeline");page=0
            }
        } catch(e:CancellationException){throw e}
        catch(_:Exception){problem=if(request.isEmpty()) "暂时连不上池塘，请刷新。" else "还没收到回执，请重试确认。"}
        finally {busy=false;more=false}
    }
    fun back(){if(action.isNotEmpty() && request.isEmpty())action="" else close()}
    Dialog(onDismissRequest={back()},properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Column(Modifier.widthIn(max=500.dp).fillMaxWidth().fillMaxHeight(.9f).padding(horizontal=12.dp)
            .clip(RoundedCornerShape(20.dp)).background(paperP).border(1.dp,Color(0xFFAC91AB),RoundedCornerShape(20.dp)).padding(12.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text("小葵的池塘",Modifier.weight(1f),color=pondInk,fontWeight=FontWeight.Bold,fontSize=18.sp)
                if(action.isEmpty() || request.isNotEmpty()) ActionP(if(request.isEmpty()) "刷新" else "重试确认",enabled=!busy){serial++}
                ActionP("关闭"){close()}
            }
            if(busy)LineP(if(request.isEmpty()) "正在读池塘…" else "正在确认协作…")
            if(problem.isNotBlank())LineP(problem,true)
            if(status.isNotBlank())LineP(status,true)
            val pack=response
            if(pack!=null){
                val s=pack.obj("data")
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    if(action.isEmpty() && request.isEmpty()) {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)){ LineP("${s.strP("season")} · 第 ${s.num("day")} 天　${s.strP("weather")}  ${s.obj("environment").strP("water_temp")} ℃") }
                            ActionP(if(play) "暂停" else "播放"){play=!play}
                        }
                        PondScene(s,view,atlas,play)
                        TabsP(listOf("水下","水面","岸边"),view){view=it}
                        if(s.strP("pending_choice").isNotBlank())LineP(s.strP("pending_choice"),true)
                        s.rowsText("available_human_actions").forEach { id ->
                            val name=missions[id]?.label ?: return@forEach
                            ActionP("一起帮忙 · $name",Modifier.fillMaxWidth(),true,!busy && problem.isBlank()){status="";action=id}
                        }
                        Spacer(Modifier.height(8.dp))
                        TabsP(listOf("种群","图鉴","访客","年鉴"),section){section=it}
                        PondBook(s,section,atlas,history)
                        if(section==3 && history.size<s.obj("annals").num("total"))ActionP("更早的年鉴",enabled=!busy){more=true;serial++}
                        LineP("画面按种群抽样，数量以记录为准。")
                        PondAbout()
                    } else if(request.isEmpty()) {
                        key(pack.strP("revision"),action) {
                            PondAssist(s,action,atlas,{action=""}) { payload ->
                                if(!busy && request.isEmpty()) {
                                    request=buildJsonObject {
                                        put("op","assist");put("revision",pack.strP("revision"));put("id",UUID.randomUUID().toString())
                                        put("action",action);put("payload",payload)
                                    }.toString();serial++
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PondBook(s:JsonObject,page:Int,atlas:ImageBitmap,history:List<String>) {
    val pop=s.population();val folio=s.obj("folio");val codex=s.obj("codex")
    var picked by remember(page,s) { mutableStateOf("") }
    when(page){
        0,1 -> {
            val entries=folio.rowsP("species");val items=if(page==0) pop.keys.toList() else entries.map { it.strP("name") }
            LineP(if(page==0) "池里有 ${items.size} 种 · 点图看记录" else "常住图鉴 ${items.size} / ${codex.obj("species_count").num("total")}",true)
            items.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { n ->
                        Column(Modifier.weight(1f).padding(2.dp).clip(RoundedCornerShape(10.dp)).background(if(picked==n) pondTint else Color(0xFFF3F0F8))
                            .clickable(role=Role.Button){picked=if(picked==n) "" else n},horizontalAlignment=Alignment.CenterHorizontally) {
                            PondArt(n,atlas,Modifier.size(50.dp,36.dp));LineP(if(n in pop) "$n × ${pop[n]}" else "$n · 曾见")
                        }
                    }
                    repeat(3-row.size){Spacer(Modifier.weight(1f))}
                }
                if(picked in row) entries.firstOrNull{it.strP("name")==picked}?.let { rec ->
                    LineP("$picked · ${rec.strP("unlock_text")} · 最高 ${rec.num("historical_peak")} · 归零 ${rec.num("extinct_count")} 次",true)
                }
            }
            if(items.isEmpty())LineP("清水一池，还在等第一个住客。")
            if(page==0){
                val env=s.obj("environment");LineP("溶氧 ${env.obj("dissolved_oxygen").strP("value")}　营养盐 ${env.obj("nutrients").strP("value")}　浑浊度 ${env.strP("turbidity")}")
                s.rowsP("settlers").forEach {LineP("${it.strP("label")} · ${it.strP("status")} · ${it.strP("health")} · 已住 ${it.num("days_alive")} 天")}
            } else {
                val unlocked=folio.rowsText("creation_roster");if(unlocked.isNotEmpty())LineP("已解锁，尚未出现："+unlocked.joinToString("、"))
                folio.rowsP("undiscovered_clues").forEach {LineP("线索 · "+it.strP("clue"))}
                LineP("已获得的成就",true);codex.rowsP("achievements").filter{it.strP("unlocked")=="true"}.forEach{LineP(it.strP("name"))}
            }
        }
        2 -> {
            val v=codex.obj("visitors");val now=s.strP("present_visitor")
            if(now.isNotEmpty())LineP("来访中 · $now",true)
            LineP("访客记录 ${v.num("recorded_count")} / ${v.num("total")}",true)
            v.rowsText("recorded").forEach { n ->
                Row(verticalAlignment=Alignment.CenterVertically){PondArt(n,atlas,Modifier.size(52.dp,38.dp));LineP("$n · 曾来过")}
            }
            v.rowsText("rumors").forEach {LineP("传闻 · $it")}
        }
        3 -> {LineP("今天",true);LineP(s.strP("observe_text"));LineP("年鉴 · ${s.obj("annals").num("total")} 条",true);history.asReversed().forEach{LineP(it)}}
    }
}

private data class Mission(val label:String,val target:String,val other:String,val goal:Int,val field:String="")
private val missions=mapOf(
    "expel_turtle" to Mission("引走巴西龟","巴西龟","·",4),
    "catch_snail" to Mission("清理福寿螺","福寿螺","田螺",6,"count"),
    "pull_hyacinth" to Mission("拔出水葫芦","水葫芦","浮萍",7,"stalks"),
    "hunt_rat" to Mission("守住芦苇","田鼠","○",6,"count"),
    "skim_algae" to Mission("捞起绿潮","水藻","鲫鱼",5,"amount"),
    "crack_ice" to Mission("给池塘透口气","冰裂","·",3),
)

@Composable
private fun PondAssist(s:JsonObject,id:String,atlas:ImageBitmap,cancel:()->Unit,submit:(JsonObject)->Unit) {
    val spec=missions[id] ?: return
    val snail=s.obj("flags").obj("apple_snail");val eggs=id=="catch_snail" && snail.strP("status")=="incubating"
    val target=if(eggs) "卵块" else spec.target
    val max=when(id){
        "catch_snail"->if(eggs) 1 else snail.num("count").coerceIn(1,12)
        "hunt_rat"->(s.population()["田鼠"] ?: 6).coerceIn(1,12)
        "pull_hyacinth"->kotlin.math.ceil((s.obj("disasters").strP("water_hyacinth_cover").toDoubleOrNull()?:.14)/.02).toInt().coerceIn(1,7)
        else->spec.goal
    }
    val count=maxOf(6,max+2);val sequential=id in setOf("crack_ice","expel_turtle","hunt_rat")
    val order=remember(id,count){when(id){"crack_ice"->listOf(0,4,5);"expel_turtle"->listOf(3,1,2,5);else->(0 until count).shuffled().take(max)}}
    var done by remember {mutableStateOf(setOf<Int>())};var missed by remember {mutableStateOf(false)}
    LineP(if(eggs) "清理卵块" else spec.label,true)
    LineP(when {missed->"这个留在池塘里。";sequential->"跟着粉色标记，依次点亮。";else->"找出$target，别碰${spec.other}。"})
    (0 until count).chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth()) {
            row.forEach { i ->
                val right=if(sequential) order.getOrNull(done.size)==i else i in order
                val n=if(i in done) "✓" else if(right) target else spec.other
                Box(Modifier.weight(1f).padding(3.dp).height(58.dp).clip(RoundedCornerShape(10.dp))
                    .background(if(sequential && right) pondTint else Color(0xFFEEEDF8))
                    .clickable(enabled=i !in done && done.size<max,role=Role.Button,onClickLabel=n){missed=!right;if(right)done=done+i},contentAlignment=Alignment.Center){
                    if(n in pondRows)PondArt(n,atlas,Modifier.size(52.dp,38.dp)) else LineP(n,true)
                }
            }
            repeat(3-row.size){Spacer(Modifier.weight(1f))}
        }
    }
    LineP("${done.size} / $max")
    ActionP(if(done.size==max) "完成协作" else "就帮到这里",Modifier.fillMaxWidth(),true,done.size==max || (spec.field.isNotEmpty() && done.isNotEmpty())) {
        submit(buildJsonObject {if(spec.field.isNotEmpty())put(spec.field,if(id=="skim_algae")done.size*10 else done.size)})
    }
    ActionP("先不动",Modifier.fillMaxWidth(),tap=cancel)
}
