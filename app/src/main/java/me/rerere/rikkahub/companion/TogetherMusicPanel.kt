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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TogetherMusicPanel(owner: String) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { TogetherMusic.init(context) }
    val state by TogetherMusic.state.collectAsState()
    var expanded by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<TogetherSong>>(emptyList()) }
    val scope = rememberCoroutineScope()
    val bear = LocalChatSkin.current?.input?.layout == "bear"
    val active = state.enabled && TogetherMusic.owner == owner
    val song = if (active) state.song else null
    val background = if (bear) BearCream else MaterialTheme.colorScheme.surfaceContainerHigh
    val ink = if (bear) BearInk else MaterialTheme.colorScheme.onSurface
    val sub = if (bear) BearSub else MaterialTheme.colorScheme.onSurfaceVariant
    val cream = if (bear) BearMilk else MaterialTheme.colorScheme.surface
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
    if (expanded) ModalBottomSheet(onDismissRequest = { expanded = false }, containerColor = cream, contentColor = ink) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("一起听", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = { TogetherMusic.close(); expanded = false }) { Text("结束一起听", color = ink) }
            }
            if (song != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(model = song.cover, contentDescription = "专辑封面", modifier = Modifier.size(72.dp).clip(CircleShape))
                    Column(Modifier.padding(start = 16.dp).weight(1f)) {
                        Text(song.name, maxLines = 2); Text(song.artist, fontSize = 12.sp)
                        Text(TogetherMusic.lyricLine(), maxLines = 2, fontSize = 12.sp)
                    }
                }
                Slider(value = state.position.toFloat().coerceIn(0f, state.duration.coerceAtLeast(1).toFloat()), onValueChange = { TogetherMusic.seek(it.toInt()) }, valueRange = 0f..state.duration.coerceAtLeast(1).toFloat(), enabled = state.duration > 0)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${state.position / 60000}:${(state.position / 1000 % 60).toString().padStart(2, '0')}", fontSize = 11.sp)
                    Text("${state.duration / 60000}:${(state.duration / 1000 % 60).toString().padStart(2, '0')}", fontSize = 11.sp)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    TextButton(onClick = { TogetherMusic.next(-1) }) { Text("上一首") }
                    TextButton(onClick = { TogetherMusic.toggle() }) { Text(if (state.playing || state.loading) "暂停" else "播放") }
                    TextButton(onClick = { TogetherMusic.next(1) }) { Text("下一首") }
                }
            }
            OutlinedTextField(value = input, onValueChange = { input = it }, label = { Text("歌单分享链接 / ID，或搜索歌名") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Row {
                TextButton(enabled = !busy && input.isNotBlank(), onClick = {
                    busy = true
                    scope.launch {
                        try { message = "已导入 ${TogetherMusic.importPlaylist(input)} 首"; results = emptyList() }
                        catch (e: kotlinx.coroutines.CancellationException) { throw e }
                        catch (e: Exception) { message = e.message ?: "导入失败" }
                        finally { busy = false }
                    }
                }) { Text("导入歌单") }
                TextButton(enabled = !busy && input.isNotBlank(), onClick = {
                    busy = true
                    scope.launch {
                        try { results = TogetherMusic.catalog("search", input); message = "搜索结果 · 点歌曲播放" }
                        catch (e: kotlinx.coroutines.CancellationException) { throw e }
                        catch (e: Exception) { message = e.message ?: "搜索失败" }
                        finally { busy = false }
                    }
                }) { Text("在线搜歌") }
                var shuffle by remember { mutableStateOf(false) }
                TextButton(onClick = { shuffle = !shuffle; TogetherMusic.setShuffle(shuffle) }) { Text(if (shuffle) "随机" else "顺序") }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(state.error ?: message, fontSize = 11.sp)
            Text(if (results.isEmpty()) "播放列表 · ${state.songs.size} 首" else "搜索结果", fontSize = 12.sp)
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 280.dp)) {
                itemsIndexed(if (results.isEmpty()) state.songs else results) { index, item ->
                    Row(Modifier.fillMaxWidth().clickable { if (results.isEmpty()) TogetherMusic.play(index) else { TogetherMusic.addAndPlay(item); results = emptyList() } }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${index + 1}".padStart(2, '0'), fontSize = 11.sp, modifier = Modifier.width(32.dp))
                        Column(Modifier.weight(1f)) { Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp); Text(item.artist, maxLines = 1, fontSize = 11.sp) }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
