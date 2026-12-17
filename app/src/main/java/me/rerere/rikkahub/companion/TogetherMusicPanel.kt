package me.rerere.rikkahub.companion

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import me.rerere.rikkahub.companion.LocalChatSkin
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TogetherMusicPanel(owner: String, share: ((String,String)->Unit)?) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { TogetherMusic.init(context) }
    val state by TogetherMusic.state.collectAsState()
    var expanded by remember { mutableStateOf(false) }
    val bear = LocalChatSkin.current?.input?.layout == "bear"
    val active = state.enabled && TogetherMusic.owner == owner
    val song = if (active) state.song else null
    val background = if (bear) BearCream else MaterialTheme.colorScheme.surfaceContainerHigh
    val ink = if (bear) BearInk else MaterialTheme.colorScheme.onSurface
    val sub = if (bear) BearSub else MaterialTheme.colorScheme.onSurfaceVariant
    if (bear) {
        BearDeck(active,song,state) { TogetherMusic.enable(owner); expanded=true }
    } else Surface(color = background, contentColor = ink, shape = RoundedCornerShape(18.dp), modifier = Modifier.widthIn(max = 190.dp).height(34.dp)) {
        Row(Modifier.fillMaxWidth().height(34.dp).clickable { TogetherMusic.enable(owner); expanded = true }.padding(horizontal = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            if (song?.cover?.isNotBlank() == true) AsyncImage(model = song.cover, contentDescription = "一起听", modifier = Modifier.size(25.dp).clip(CircleShape))
            else Canvas(Modifier.size(25.dp)) {
                drawCircle(BearOatDeep); drawCircle(BearLine, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                drawCircle(BearLine, radius = size.minDimension * .10f)
            }
            Column(Modifier.weight(1f).padding(horizontal = 5.dp)) {
                Text(if (active) song?.name ?: "一起听" else "一起听", maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 10.sp, color = ink)
                Text(if (!active) "网易云歌单" else TogetherMusic.lyricLine().ifBlank { song?.artist ?: "点歌" }, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 8.sp, color = sub)
            }
            if (active) {
                TextButton(onClick = { TogetherMusic.toggle() }, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(26.dp)) { Text(if (state.playing) "Ⅱ" else "▶", fontSize = 11.sp, color = ink) }
            } else Text("♫", modifier = Modifier.padding(horizontal = 3.dp), fontSize = 15.sp, color = sub)
        }
    }
    val scope = rememberCoroutineScope()
    val providers = me.rerere.rikkahub.ui.context.LocalSettings.current.providers
    val options = remember(providers) { MusicShare.candidates(providers) }
    val prefs = remember { context.getSharedPreferences("music_share_choice",0) }
    var choice by remember { mutableStateOf(prefs.getString("provider", null)) }
    val selected = options.firstOrNull { it.id.toString() == choice } ?: options.singleOrNull()
    var choose by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<MusicShare.Failure?>(null) }
    val currentShare by rememberUpdatedState(share)
    var busy by remember { mutableStateOf(false) }
    if (expanded && active) MusicCard(state, busy, if (share == null) null else ({
        val session = TogetherMusic.session
        val tapped = TogetherMusic.state.value
        if (selected == null && options.size > 1) {
            choose = true
        } else if (!busy) {
            busy = true
            scope.launch {
                try {
                    val (label,id) = MusicShare.share(context.applicationContext,tapped,selected)
                    if (TogetherMusic.session == session && TogetherMusic.owner == owner && TogetherMusic.state.value.enabled) {
                        val send = currentShare
                        if (send != null) { send(label,id); expanded = false }
                        else android.widget.Toast.makeText(context,"片段已缓存，等回复结束再分享",android.widget.Toast.LENGTH_SHORT).show()
                    }
                } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (e: Exception) {
                    if (e is MusicShare.Failure) {
                        failure = e
                        choose = true
                        return@launch
                    }
                    val msg = when {
                        e.message == "provider" -> "未找到已启用的星辰供应商"
                        e.message.orEmpty().matches(Regex("HTTP [0-9]{3}")) -> "星辰 ${e.message}，未自动重试"
                        else -> "片段读取或分析失败，未分享"
                    }
                    android.widget.Toast.makeText(context,msg,android.widget.Toast.LENGTH_LONG).show()
                } finally { busy = false }
            }
        }
        Unit
    })) { expanded = false }
    if (choose && active) AlertDialog(
        onDismissRequest = { choose = false; failure = null },
        title = { Text(failure?.let { "星辰 · HTTP ${it.status}" } ?: "选择音乐分析用的星辰配置") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(failure?.let { "配置：${selected?.name}\n${it.reason}。未自动重试。" } ?: "请选择之前测试 Gemini 成功的配置。")
                Text("只发给星辰 3.8 Flash。选择后再点分享，不会自动重试。")
                options.forEachIndexed { i, p ->
                    TextButton(onClick = {
                        choice = p.id.toString()
                        prefs.edit().putString("provider",choice).apply()
                        choose = false; failure = null
                    }) { Text("${i+1}. ${p.name}" + if (p == selected) "（当前）" else "") }
                }
            }
        },
        confirmButton = { TextButton(onClick = { choose = false; failure = null }) { Text("关闭") } }
    )
}

@Composable
fun MusicVolumeTarget(window: android.view.Window) {
    val state by TogetherMusic.state.collectAsState()
    DisposableEffect(window, state.enabled) {
        val old = window.volumeControlStream
        if (state.enabled) window.volumeControlStream = android.media.AudioManager.STREAM_MUSIC
        onDispose { if (state.enabled) window.volumeControlStream = old }
    }
}

private val coal = Color(0xFF17171A)
private val mist = Color(0xFFF4F4F7)
private val muted = Color(0xFF73737A)
private fun stamp(ms: Int) = "${ms / 60000}:${(ms / 1000 % 60).toString().padStart(2, '0')}"

@Composable
private fun MusicCard(s: TogetherState, busy: Boolean, share: (() -> Unit)?, dismiss: () -> Unit) {
    var library by remember { mutableStateOf(false) }
    fun back() { if (library) library = false else dismiss() }
    Dialog(onDismissRequest = { back() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        (LocalView.current.parent as? DialogWindowProvider)?.window?.let { w ->
            MusicVolumeTarget(w)
            SideEffect { w.setDimAmount(.08f) }
        }
        BoxWithConstraints(Modifier.fillMaxSize().imePadding().navigationBarsPadding().statusBarsPadding().clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) { dismiss() }, contentAlignment = Alignment.BottomCenter) {
            val bottom = if (maxHeight > 610.dp) 100.dp else 8.dp
            val h = minOf(490.dp, maxHeight - bottom - 4.dp).coerceAtLeast(1.dp)
            Surface(Modifier.padding(bottom = bottom).widthIn(max = 420.dp).fillMaxWidth(.94f).height(h), shape = RoundedCornerShape(26.dp), color = Color.White, contentColor = coal, shadowElevation = 9.dp) {
                Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.padding(top = 9.dp).size(32.dp, 4.dp).background(Color(0xFFD4D4D9), CircleShape))
                    Box(Modifier.fillMaxWidth().height(43.dp), contentAlignment = Alignment.Center) {
                        if (library) Box(Modifier.align(Alignment.CenterStart)) { Glyph("返回") { library = false } }
                        Text(if (library) "PLAYLIST" else "PLAYER", fontSize = 12.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
                        Box(Modifier.align(Alignment.CenterEnd)) { Glyph("收起", dismiss) }
                    }
                    if (library) MusicLibrary(s) { library = false } else {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Record(s) { library = true } }
                        Text(s.song?.name ?: "选择歌曲", Modifier.basicMarquee(), fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1)
                        Text(s.song?.artist?.ifBlank { "本地音频" } ?: s.shelf, fontSize = 12.sp, color = muted, maxLines = 1)
                        Text(s.error ?: if (s.loading) "正在加载…" else if (s.song == null) "点唱片打开歌单" else TogetherMusic.lyricLine(), Modifier.padding(top = 5.dp).basicMarquee(), fontSize = 12.sp, maxLines = 1, color = if (s.error == null) muted else Color(0xFFAB453D))
                        var drag by remember(s.song) { mutableStateOf<Float?>(null) }
                        val fraction = drag ?: (s.position.toFloat() / s.duration.coerceAtLeast(1)).coerceIn(0f,1f)
                        Box(Modifier.fillMaxWidth().height(34.dp), contentAlignment = Alignment.CenterStart) {
                            Box(Modifier.fillMaxWidth().height(3.dp).background(mist, CircleShape))
                            Box(Modifier.fillMaxWidth(fraction).height(3.dp).background(coal, CircleShape))
                            Slider(value = fraction, onValueChange = { drag = it }, onValueChangeFinished = { drag?.let { TogetherMusic.seek((it * s.duration).toInt()) }; drag = null }, enabled = s.duration > 0, modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0f })
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(stamp((fraction * s.duration).toInt()), fontSize = 10.sp, color = muted)
                            Text(stamp(s.duration), fontSize = 10.sp, color = muted)
                        }
                        Row(Modifier.fillMaxWidth().height(59.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Glyph(listOf("列表循环", "单曲循环", "随机")[s.mode]) { TogetherMusic.cycleMode() }
                            Glyph("上一首") { TogetherMusic.next(-1) }
                            Glyph(if (s.playing || s.loading) "暂停" else "播放") { if (s.songs.isEmpty()) library = true else TogetherMusic.toggle() }
                            Glyph("下一首") { TogetherMusic.next(1) }
                            Glyph("歌单") { library = true }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                            val ready = share != null && !busy && !s.loading && s.song != null && s.duration > 0
                            Text(if (busy) "分析中…" else "分享给阿辞 · 15秒", Modifier.clickable(enabled = ready) { share?.invoke() }.padding(7.dp), color = if (ready) coal else muted, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text("结束一起听", Modifier.clickable { TogetherMusic.close(); dismiss() }.padding(7.dp), color = muted, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Record(s: TogetherState, open: () -> Unit) {
    var angle by remember(s.song) { mutableFloatStateOf(0f) }
    LaunchedEffect(s.playing, s.song) {
        if (s.playing) {
            var last = withFrameNanos { it }
            while (true) withFrameNanos { now -> angle = (angle + (now - last) / 50000000f) % 360f; last = now }
        }
    }
    Box(Modifier.fillMaxHeight(.95f).aspectRatio(1f).clickable(onClickLabel = "打开歌单", onClick = open), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(Color(0xFFE6E6EA), size.width * .46f, style = Stroke(.8.dp.toPx()))
            drawCircle(Color(0xFFE6E6EA), size.width * .47f, style = Stroke(.6.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4f,4f))))
            drawCircle(coal, 2.dp.toPx(), Offset(center.x, size.height * .04f))
            drawCircle(muted, 1.7.dp.toPx(), Offset(size.width * .27f, size.height * .9f))
            drawCircle(coal, size.width * .39f)
            repeat(19) { drawCircle(Color(0x28FFFFFF), size.width * (.19f + it * .01f), style = Stroke(1f)) }
            drawCircle(muted, size.width * .16f)
        }
        if (!s.song?.cover.isNullOrBlank()) AsyncImage(model = s.song?.cover, contentDescription = "唱片封面", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(.78f).graphicsLayer { rotationZ = angle }.clip(CircleShape))
        Box(Modifier.size(15.dp).background(Color.White, CircleShape).border(2.dp, muted, CircleShape))
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val pin = Offset(.86f*w, .08f*w)
            drawCircle(muted, .029f*w, pin, style = Stroke(1.3.dp.toPx()))
            drawCircle(coal, .009f*w, pin)
            val elbow = Offset((if (s.playing) .88f else .96f)*w,.32f*w)
            val tip = Offset((if (s.playing) .83f else .93f)*w,.41f*w)
            drawLine(coal,pin,elbow,1.4.dp.toPx()); drawLine(coal,elbow,tip,1.4.dp.toPx())
            drawLine(coal,tip,tip + (elbow-tip)*.27f,3.dp.toPx())
        }
    }
}

@Composable
private fun Glyph(label: String, click: () -> Unit) {
    val big = label == "播放" || label == "暂停"
    val c = if (big) Color.White else coal
    Box(Modifier.size(if (big) 46.dp else 38.dp).clip(CircleShape).background(if (big) coal else Color.Transparent).clickable(onClick = click).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(19.dp)) {
            val k = size.width / 24f
            fun line(x:Int,y:Int,a:Int,b:Int,weight:Float=1.8f) = drawLine(c,Offset(x*k,y*k),Offset(a*k,b*k),weight*k,androidx.compose.ui.graphics.StrokeCap.Round)
            when(label) {
                "暂停" -> { line(9,6,9,18,4f); line(15,6,15,18,4f) }
                "播放", "上一首", "下一首" -> {
                    val d = if (label == "上一首") -1 else 1
                    val x = if (big) 12 else 12-d
                    drawPath(androidx.compose.ui.graphics.Path().apply { moveTo((x-5*d)*k,5*k); lineTo((x+6*d)*k,12*k); lineTo((x-5*d)*k,19*k); close() },c)
                    if (!big) line(12+7*d,6,12+7*d,18,2.7f)
                }
                "歌单" -> for (y in listOf(6,12,18)) { line(9,y,20,y); drawCircle(c,1.5f*k,Offset(4*k,y*k)) }
                "随机" -> { line(3,6,7,6); line(7,6,16,18); line(16,18,21,18); line(3,18,7,18); line(7,18,16,6); line(16,6,21,6); for(y in listOf(6,18)) { line(18,y-3,21,y); line(18,y+3,21,y) } }
                "返回" -> { line(15,5,8,12); line(8,12,15,19) }
                "收起", "移除歌曲" -> { line(6,6,18,18); line(6,18,18,6) }
                else -> { line(4,11,4,6); line(4,6,20,6); line(17,3,20,6); line(17,9,20,6); line(20,13,20,18); line(20,18,4,18); line(7,15,4,18); line(7,21,4,18); if (label == "单曲循环") { line(12,9,12,15); line(10,11,12,9) } }
            }
        }
    }
}

@Composable
private fun MusicField(value: String, hint: String, edit: (String) -> Unit) {
    androidx.compose.foundation.text.BasicTextField(value = value, onValueChange = edit, singleLine = true,
        modifier = Modifier.fillMaxWidth().background(mist, RoundedCornerShape(15.dp)).padding(12.dp),
        textStyle = androidx.compose.ui.text.TextStyle(color = coal, fontSize = 13.sp),
        decorationBox = { input -> Box { if (value.isEmpty()) Text(hint, fontSize = 12.sp, color = muted, maxLines = 1); input() } })
}

@Composable
private fun MusicLibrary(s: TogetherState, player: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var query by remember(tab,s.shelf) { mutableStateOf("") }
    var results by remember { mutableStateOf<List<TogetherSong>>(emptyList()) }
    var menu by remember { mutableStateOf(false) }
    var edit by remember(tab,s.shelf) { mutableStateOf("") }
    var title by remember(edit,tab) { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var multi by remember(tab,s.shelf) { mutableStateOf(false) }
    var selected by remember(s.songs,multi) { mutableStateOf(setOf<Int>()) }
    fun runTask(block: suspend () -> Unit) {
        if (busy) return
        scope.launch {
            busy = true; message = ""
            try { block() } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { message = if (e is IllegalArgumentException || e is IllegalStateException) e.message ?: "操作失败" else "暂时无法读取，请稍后重试" }
            finally { busy = false }
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { files ->
        if (files.isNotEmpty()) runTask {
            val tracks = withContext(Dispatchers.IO) {
                val cr = context.contentResolver
                files.mapNotNull { uri -> runCatching {
                    cr.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    val name = cr.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null } ?: "本地音频"
                    TogetherSong("local", name.substringBeforeLast('.'), "本地音频", "", uri.toString(), "")
                }.getOrNull() }
            }
            TogetherMusic.appendTracks(tracks)
            message = "已加入 ${tracks.size} / ${files.size} 首"; tab = 0
        }
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().background(mist,CircleShape).padding(3.dp)) {
            listOf("播放列表","在线搜歌","导入音频").forEachIndexed { i, label ->
                Box(Modifier.weight(1f).clip(CircleShape).background(if (tab == i) Color.White else mist).clickable(enabled = !busy) { tab = i; message = "" }.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                    Text(label, color = if (tab == i) coal else muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp), contentPadding = PaddingValues(bottom = 14.dp)) {
            if (tab == 0) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            Text(s.shelf + "  ﹀", Modifier.fillMaxWidth().background(mist, RoundedCornerShape(14.dp)).clickable { menu = true }.padding(11.dp), fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                s.shelves.forEach { name -> DropdownMenuItem(text = { Text(name) }, onClick = { menu = false; TogetherMusic.selectShelf(name); message = "" }) }
                            }
                        }
                        TextButton(onClick = { edit = "新建" }) { Text("＋", color = coal) }
                        TextButton(onClick = { edit = "改名" }) { Text("编辑", color = coal) }
                    }
                }
                if (edit.isNotEmpty()) item {
                    Column {
                        if (edit != "删除") MusicField(title, "${edit}歌单 · 输入名称") { title = it }
                        Row {
                            TextButton(onClick = { runTask {
                                when (edit) {
                                    "删除" -> TogetherMusic.deleteShelf()
                                    "新建" -> TogetherMusic.newShelf(title.trim())
                                    else -> TogetherMusic.renameShelf(title.trim())
                                }
                                edit = ""
                            } }) { Text(if (edit == "删除") "确认删除歌单" else edit) }
                            if (edit == "改名" && s.shelves.size > 1) TextButton(onClick = { edit = "删除" }) { Text("删除歌单") }
                            TextButton(onClick = { edit = "" }) { Text("取消") }
                        }
                    }
                }
                item { MusicField(query, "搜索歌单内歌曲或歌手…") { query = it } }
            } else if (tab == 1) {
                item { MusicField(query,"输入歌曲名或歌手…") { query = it } }
                item { TextButton(enabled = !busy && query.isNotBlank(), onClick = { runTask { results = emptyList(); results = TogetherMusic.catalog("search",query) } }) { Text("搜索") } }
            } else {
                item { Text("网易云歌单", fontWeight = FontWeight.Bold, fontSize = 14.sp) }
                item { MusicField(title,"新歌单名称（可选）") { title = it } }
                item { MusicField(query,"粘贴公开歌单分享链接或 ID") { query = it } }
                item { TextButton(enabled = !busy && query.isNotBlank(), onClick = { runTask {
                    val name = title.trim().ifBlank { generateSequence(1) { it + 1 }.map { "网易云歌单 $it" }.first { it !in s.shelves } }
                    val rows = TogetherMusic.catalog("playlist", query)
                    TogetherMusic.newShelf(name, rows); tab = 0; title = ""; message = "已导入 ${rows.size} 首"
                } }) { Text("导入为新歌单") } }
                item { TextButton(enabled = !busy, onClick = { pick.launch(arrayOf("audio/*")) }) { Text("从手机选择音频 · 加入${s.shelf}") } }
            }
            if (busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            if (message.isNotBlank()) item { Text(message, color = muted, fontSize = 12.sp) }
            if (tab != 2) {
                val rows = (if (tab == 0) s.songs else results).withIndex().filter { tab == 1 || it.value.name.contains(query,true) || it.value.artist.contains(query,true) }
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("共 ${rows.size} 首", Modifier.weight(1f), color = muted, fontSize = 12.sp)
                        if (multi) TextButton(enabled = selected.isNotEmpty(), onClick = { TogetherMusic.removeTracks(selected); multi = false }) { Text("移除 ${selected.size}") }
                        if (tab == 0) TextButton(onClick = { multi = !multi }) { Text(if (multi) "取消" else "多选", color = coal) }
                    }
                }
                itemsIndexed(rows) { _, row ->
                    val n = row.index
                    val song = row.value
                    val marked = if (multi) n in selected else tab == 0 && n == s.index
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(if (marked) Color(0xFFE0E2EB) else mist).clickable {
                        if (multi) selected = if (n in selected) selected - n else selected + n
                        else { if (tab == 0) TogetherMusic.play(n) else TogetherMusic.addAndPlay(song); player() }
                    }.padding(start = 11.dp).heightIn(min = 42.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text((n+1).toString().padStart(2,'0'), Modifier.width(30.dp), color = muted, fontSize = 11.sp)
                        Text(song.name + " · " + song.artist, Modifier.weight(1f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (!multi && tab == 0) Glyph("移除歌曲") { TogetherMusic.removeTracks(setOf(n)) }
                        if (tab == 1) TextButton(onClick = { TogetherMusic.appendTracks(listOf(song)); message = "已加入 ${s.shelf}" }) { Text("＋", color = coal) }
                    }
                }
            }
        }
    }
}
