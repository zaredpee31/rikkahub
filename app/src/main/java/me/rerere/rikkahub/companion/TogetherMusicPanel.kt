package me.rerere.rikkahub.companion

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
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
    val background = if (bear) Color(0xFFFFF8E6) else MaterialTheme.colorScheme.surfaceContainerHigh
    val ink = if (bear) Color(0xFF895F48) else MaterialTheme.colorScheme.onSurface
    val active = state.enabled && TogetherMusic.owner == owner
    val song = if (active) state.song else null
    Surface(color = background, contentColor = ink, shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clickable { TogetherMusic.enable(owner); expanded = true }, contentAlignment = Alignment.Center) {
                if (song != null) AsyncImage(model = song.cover, contentDescription = "打开播放器", modifier = Modifier.size(34.dp).clip(CircleShape))
                else Text("♫", color = ink, fontSize = 22.sp)
            }
            Column(Modifier.weight(1f).clickable { TogetherMusic.enable(owner); expanded = true }) {
                Text(if (active) song?.name ?: "一起听 · 点歌" else "一起听", maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
                if (active) Text(TogetherMusic.lyricLine().ifBlank { state.error ?: if (state.loading) "正在加载…" else song?.artist ?: "导入网易云歌单" }, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (active) {
                TextButton(onClick = { TogetherMusic.next(-1) }, contentPadding = PaddingValues(0.dp), modifier = Modifier.width(36.dp)) { Text("Ⅰ◀", color = ink) }
                TextButton(onClick = { TogetherMusic.toggle() }, contentPadding = PaddingValues(0.dp), modifier = Modifier.width(36.dp)) { Text(if (state.playing || state.loading) "Ⅱ" else "▶", color = ink) }
                TextButton(onClick = { TogetherMusic.next(1) }, contentPadding = PaddingValues(0.dp), modifier = Modifier.width(36.dp)) { Text("▶Ⅰ", color = ink) }
                TextButton(onClick = { TogetherMusic.close() }, contentPadding = PaddingValues(0.dp), modifier = Modifier.width(30.dp)) { Text("×", color = ink) }
            }
        }
    }
    if (expanded) ModalBottomSheet(onDismissRequest = { expanded = false }, containerColor = background, contentColor = ink) {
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
