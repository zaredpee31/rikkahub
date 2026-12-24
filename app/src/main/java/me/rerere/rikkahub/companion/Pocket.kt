package me.rerere.rikkahub.companion

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import me.rerere.rikkahub.R
import java.time.LocalDate
import java.util.UUID

private val paper = Color(0xFFFCF5EC)
private val brown = Color(0xFF563B30)
private val berry = Color(0xFF994D36)
private val denim = Color(0xFF354F70)
private val script = FontFamily(Font(R.font.pocket_xiaolai))
private fun JsonObject.s(key:String) = (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()
private fun JsonObject.rows(key:String="rows") = (this[key] as? JsonArray)?.map { it.jsonObject }.orEmpty()
private suspend fun callBook(op:String, values:Map<String,String> = emptyMap()) =
    StashApi.call("POST","pocket",buildJsonObject { put("op",op); values.forEach { (k,v) -> put(k,v) } })

internal object PocketBadge {
    var revision by mutableStateOf(0L)
        private set
    private var seen by mutableStateOf(0L)
    val unread get() = revision > seen
    @Synchronized fun sync(obj:JsonObject) {
        revision = maxOf(revision,obj.s("rev").toLongOrNull() ?: 0L)
        seen = maxOf(seen,obj.s("seen").toLongOrNull() ?: 0L)
    }
}

@Composable internal fun PocketNew(modifier:Modifier) {
    Box(modifier.background(Color(0xFFB95042),RoundedCornerShape(50)),contentAlignment=Alignment.Center) {
        Text("new", color=Color.White, fontSize=9.sp, lineHeight=10.sp, maxLines=1)
    }
}

@Composable private fun Art(row:JsonObject,mod:Modifier) {
    val id=row.s("id"); val job=row.s("job")
    var tries by remember(id) { mutableIntStateOf(0) }
    var failed by remember(id,job) { mutableStateOf(false) }
    val img by produceState<ImageBitmap?>(null,id,job,tries) {
        value=null;failed=false
        if(job=="done") try {
            value=withContext(Dispatchers.IO) {
                val b=Base64.decode(callBook("art",mapOf("id" to id)).s("image"),Base64.DEFAULT)
                requireNotNull(BitmapFactory.decodeByteArray(b,0,b.size)).asImageBitmap()
            }
        } catch(e:CancellationException){throw e} catch(_:Exception){failed=true}
    }
    val pic=img
    if(pic!=null) Image(pic,row.s("title"),mod,contentScale=ContentScale.Crop)
    else Box(mod,contentAlignment=Alignment.Center) {
        Text(when {failed->"重新载入"; job=="failed"->"已收好原文"; job=="done"->"翻找中…"; else->"正在画…"},
            if(failed) Modifier.clickable{tries++} else Modifier,color=denim,fontFamily=script,fontSize=12.sp,lineHeight=17.sp)
    }
}

@Composable private fun Spread(book:JsonObject, open:(String)->Unit) {
    val rows=book.rows();val note=rows.firstOrNull {it.s("kind")=="note"}
    val gifts=rows.filter {it.s("kind")=="gift"};val lines=rows.filter {it.s("kind")=="life"}.take(6).reversed()
    val today=book.s("today");val date=note?.s("date") ?: book.s("start")
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(948f/1659f)) {
        val u=maxWidth/948f
        val density=LocalDensity.current
        fun pos(x:Int,y:Int,w:Int,h:Int)=Modifier.offset(x=u*x.toFloat(),y=u*y.toFloat()).size(u*w.toFloat(),u*h.toFloat())
        @Composable fun ink(t:String,x:Int,y:Int,w:Int,h:Int,sz:Int,c:Color=brown,center:Boolean=false,n:Int=1) {
            val size=with(density){(u*sz.toFloat()).toSp()}
            Box(pos(x,y,w,h),contentAlignment=if(center) Alignment.Center else Alignment.CenterStart) {
                Text(t,Modifier.fillMaxWidth(),color=c,fontFamily=script,fontSize=size,lineHeight=size*1.23f,
                    textAlign=if(center) TextAlign.Center else TextAlign.Start,maxLines=n,overflow=TextOverflow.Ellipsis)
            }
        }
        fun tap(x:Int,y:Int,w:Int,h:Int,label:String,dest:String)=pos(x,y,w,h).clickable(onClickLabel=label){open(dest)}
        Image(painterResource(R.drawable.pocket_page),null,Modifier.fillMaxSize(),contentScale=ContentScale.FillBounds)
        ink("口袋手帐",110,46,292,90,48)
        ink("小葵，",144,204,139,68,36,berry)
        ink(date.drop(5).replace('-','.'),273,208,107,60,29,brown,true)
        val preview=note?.s("body")?.trim()?.removePrefix("小葵，")?.removeSuffix("阿辞")
            ?.lineSequence()?.map { it.trim() }?.filter { it.isNotEmpty() }?.joinToString("")
        ink(preview?.ifEmpty { "翻开便签" } ?: "这里还空着",144,280,237,342,32,n=8)
        if(note!=null)ink("阿辞",265,650,111,78,36,berry,true)
        Box(tap(124,166,276,613,"翻开便签",note?.s("id") ?: "note"))
        ink("带回物",452,169,163,85,38,denim,true)
        Box(tap(422,121,420,145,"全部带回物","gift"))
        val first=gifts.firstOrNull()
        if(first!=null) {
            Box(tap(465,302,320,249,first.s("title"),first.s("id")).rotate(-4f)) {
                Image(painterResource(R.drawable.pocket_frame),null,Modifier.fillMaxSize(),contentScale=ContentScale.FillBounds)
                Art(first,pos(14,27,292,171))
                ink(first.s("title"),15,199,290,46,33,denim,true)
            }
        } else {
            ink("等一件惊喜",468,363,325,75,33,denim,true)
            Box(tap(447,285,375,300,"带回物","gift"))
        }
        gifts.getOrNull(1)?.let { g ->
            Box(tap(468,641,348,114,g.s("title"),g.s("id")).rotate(4f)) {
                Image(painterResource(R.drawable.pocket_ticket),null,Modifier.fillMaxSize(),contentScale=ContentScale.FillBounds)
                if(g.s("job")=="done") Art(g,pos(25,14,99,85))
                ink(g.s("title"),127,12,200,90,34,berry,true,2)
            }
        }
        ink("这几天",145,859,218,76,44,brown,true)
        Box(tap(95,826,305,118,"全部生活记录","life"))
        val xs=listOf(518,566,614,661,709,757,805)
        val start=LocalDate.parse(book.s("start"))
        xs.forEachIndexed { i,x -> ink("一二三四五六日"[i].toString(),x-23,908,46,60,31,if(start.plusDays(i.toLong()).toString()==today) berry else denim,true) }
        lines.forEachIndexed { i,r ->
            val y=993+64*i
            ink(r.s("title"),130,y-39,359,55,32)
            val x=xs[r.s("day").toInt().coerceIn(0,6)]
            Image(painterResource(listOf(R.drawable.pocket_blue,R.drawable.pocket_orange,R.drawable.pocket_sage)[i%3]),null,pos(x-13,y-13,27,27))
            Box(tap(116,y-42,718,64,r.s("title"),r.s("id")))
        }
        ink("翻翻以前的日子",295,1486,514,95,38,brown,true)
        Box(tap(261,1470,607,128,"翻翻以前的日子","archive"))
    }
}

@Composable private fun Entry(row:JsonObject,book:JsonObject,busy:Boolean,save:(String,Map<String,String>)->Unit) {
    val id=row.s("id");val gift=row.s("kind")=="gift";val uri=LocalUriHandler.current
    var draft by remember(id) { mutableStateOf("") }; var moving by remember(id){mutableStateOf(false)}
    val nonce=remember(id,draft){UUID.randomUUID().toString()}
    val comments=row.rows("replies")
    LaunchedEffect(id,comments.size){if(comments.lastOrNull()?.s("body")==draft.trim())draft=""}
    Column(Modifier.fillMaxWidth().padding(horizontal=18.dp,vertical=10.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Text(row.s("date")+"   "+row.s("time"),color=berry,fontFamily=script,fontSize=12.sp,lineHeight=17.sp)
        Text(row.s("title"),color=brown,fontSize=18.sp,lineHeight=24.sp,fontFamily=script)
        if(gift) {
            Art(row,Modifier.fillMaxWidth().aspectRatio(1.6f))
            Text("原出处："+row.s("body"),color=denim,fontSize=12.sp,lineHeight=18.sp)
            Text(row.s("content"),color=brown,fontFamily=script,fontSize=15.sp,lineHeight=23.sp)
            val link=row.s("url")
            if(link.startsWith("https://")||link.startsWith("http://"))TextButton(onClick={runCatching{uri.openUri(link)}}){Text("看原文",color=denim)}
            val folders=book.rows("folders")
            TextButton(onClick={moving=!moving},enabled=!busy){Text("归仓 · "+(folders.find{it.s("id")==row.s("folder")}?.s("path") ?: "待归仓"),color=berry)}
            if(moving){
                TextButton(onClick={moving=false;save("move",mapOf("id" to id,"folder" to ""))}){Text("待归仓",color=brown)}
                folders.forEach { f -> TextButton(onClick={moving=false;save("move",mapOf("id" to id,"folder" to f.s("id")))}){Text(f.s("path"),color=brown)} }
            }
        } else Text(row.s("body"),fontFamily=script,color=brown,fontSize=16.sp,lineHeight=25.sp)
        comments.forEach { m -> Text((if(m.s("who")=="ai") "阿辞：" else "小葵：")+m.s("body"),color=brown,fontFamily=script,fontSize=14.sp,lineHeight=21.sp) }
        if(row.s("kind")!="life") {
            OutlinedTextField(draft,{if(it.length<=1000)draft=it},Modifier.fillMaxWidth(),enabled=!busy,placeholder={Text("留句话…",color=brown)},textStyle=androidx.compose.material3.LocalTextStyle.current.copy(color=brown,fontFamily=script))
            TextButton(enabled=!busy&&draft.isNotBlank(),onClick={save("reply",mapOf("id" to id,"body" to draft.trim(),"nonce" to nonce))}){Text("夹进这一页",color=berry)}
        }
    }
}

@Composable internal fun PocketDialog(close:()->Unit) {
    var week by remember{mutableStateOf("")};var page by remember{mutableStateOf("")};var from by remember{mutableStateOf("")}
    var book by remember{mutableStateOf<JsonObject?>(null)}; var busy by remember{mutableStateOf(false)}
    var err by remember{mutableStateOf("")};var refresh by remember{mutableIntStateOf(0)}
    val scope=rememberCoroutineScope()
    fun back(){when {page.isNotEmpty()->{page=from;from=""};week.isNotEmpty()->{week="";book=null};else->close()}}
    fun open(dest:String){from=page;page=dest}
    fun jump(date:String){week=date;book=null;page="";from=""}
    val rev=PocketBadge.revision
    LaunchedEffect(week,refresh,rev){
        try {
            err=""; val pageData=callBook("page",mapOf("date" to week));book=pageData
            PocketBadge.sync(pageData)
        }catch(e:CancellationException){throw e}catch(_:Exception){err="没能翻到这一页，点这里重试"}
    }
    val cur=book
    LaunchedEffect(cur,week,page,refresh,rev){
        if(cur!=null&&week.isEmpty()&&page.isEmpty()&&cur.s("rev")!=cur.s("seen")&&cur.s("rev").toLongOrNull()==PocketBadge.revision){
            withFrameNanos { };withFrameNanos { }
            try{PocketBadge.sync(callBook("seen",mapOf("rev" to cur.s("rev"))))}
            catch(e:CancellationException){throw e}catch(_:Exception){err="未同步已读，点这里重试"}
        }
    }
    Dialog(onDismissRequest={back()},properties=DialogProperties(usePlatformDefaultWidth=false)) {
        val cover = RoundedCornerShape(20.dp)
        Column(
            Modifier.widthIn(max = 436.dp).fillMaxWidth().imePadding()
                .padding(horizontal = 12.dp, vertical = 20.dp)
                .clip(cover).background(paper).border(1.dp, Color(0xFFBEAB9D), cover)
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                val side = Modifier.width(56.dp).heightIn(min = 42.dp)
                Box(side.clickable { back() }, contentAlignment = Alignment.Center) {
                    Text(if (page.isEmpty() && week.isEmpty()) "关闭" else "返回", color = brown,
                        fontSize = 12.sp, lineHeight = 17.sp)
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    if (cur != null) {
                        val start = LocalDate.parse(cur.s("start"))
                        val range = listOf(start, start.plusDays(6)).joinToString(" — ") {
                            it.toString().drop(5).replace('-', '.')
                        }
                        Text(range, color = denim, fontFamily = script, fontSize = 15.sp,
                            lineHeight = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Box(side.clickable { refresh++ }, contentAlignment = Alignment.Center) {
                    Text("刷新", color = denim, fontSize = 12.sp, lineHeight = 17.sp)
                }
            }
            if(err.isNotBlank())TextButton(onClick={refresh++}){Text(err,color=berry)}
            if(cur==null){if(err.isBlank())LinearProgressIndicator(Modifier.fillMaxWidth())}
            else key(page,week){
                Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment=Alignment.CenterHorizontally){
                    if(page.isEmpty()) {
                        Spread(cur,::open)
                        if(cur.s("previous").isNotBlank() && cur.rows().isEmpty()) {
                            TextButton(onClick={jump(cur.s("previous"))}){Text("去上一周看看",color=berry)}
                        }
                    }
                    else if(page in listOf("note","gift","life","archive")) {
                        val rows=cur.rows().filter{page=="archive"||it.s("kind")==page}
                        Text(when(page){"note"->"便签";"gift"->"带回物";"life"->"这几天";else->"这一周"},modifier=Modifier.padding(vertical=8.dp),fontFamily=script,fontSize=18.sp,lineHeight=24.sp,color=brown)
                        if(rows.isEmpty())Text("这一页还空着",Modifier.padding(20.dp),color=denim)
                        rows.forEach { r -> Text(r.s("date").drop(5)+"   "+(if(r.s("kind")=="note")r.s("body").take(22) else r.s("title")),Modifier.fillMaxWidth().clickable{open(r.s("id"))}.padding(horizontal=18.dp,vertical=10.dp),fontFamily=script,fontSize=15.sp,lineHeight=22.sp,color=brown) }
                        if(page=="archive") {
                            if(cur.s("previous").isNotBlank())TextButton(onClick={jump(cur.s("previous"))}){Text("往前一周",color=berry)}
                            if(week.isNotEmpty()) {
                                val next=LocalDate.parse(cur.s("start")).plusDays(7)
                                TextButton(onClick={jump(if(next.plusDays(7).isAfter(LocalDate.parse(cur.s("today")))) "" else next.toString())}){Text("往后一周",color=berry)}
                                TextButton(onClick={jump("")}){Text("回到本周",color=berry)}
                            }
                        }
                    } else {
                        val r=cur.rows().find{it.s("id")==page}
                        if(r==null)Text("这一页已收起",color=brown)
                        else Entry(r,cur,busy){op,body->
                            if(!busy){busy=true;scope.launch {
                                try{callBook(op,body);refresh++}
                                catch(e:CancellationException){throw e}catch(_:Exception){err="没能确认保存，请刷新核对"}
                                finally{busy=false}
                            }}
                        }
                    }
                }
            }
        }
    }
}
