package me.rerere.rikkahub.companion

import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import me.rerere.rikkahub.R

// Only the Musi branch of the chat top bar uses this layout. No separate clock or player.
@Composable
internal fun MusiTopBar(
    top: SkinTopBar, title: String, owner: String, chatId: String, hour: Int,
    loading: Boolean, onMenu: (() -> Unit)?, onNewChat: () -> Unit,
    onTitle: () -> Unit, mcpCount: Int, onMcp: () -> Unit,
    share: ((String, String) -> Unit)?,
) {
    Column(
        Modifier.fillMaxWidth().then(top.fill?.let { Modifier.skinFill(it) } ?: Modifier)
            .windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = top.padX.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.widthIn(max = 540.dp).fillMaxWidth().height(42.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onMenu != null) {
                Box(Modifier.width(32.dp).fillMaxHeight().clickable(role = Role.Button, onClick = onMenu),
                    contentAlignment = Alignment.CenterStart) {
                    Image(painterResource(R.drawable.musi_nav_drawer), "对话列表", Modifier.size(17.dp))
                }
            }
            Row(Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Button, onClickLabel = "修改窗口名", onClick = onTitle),
                verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f, fill = false), color = Color(0xFF3C4146),
                    fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.width(5.dp))
                Canvas(Modifier.size(11.dp)) {
                    val u = this.size.width / 32f
                    fun edge(x: Int, y: Int, a: Int, b: Int) = drawLine(Color(0xFFA78A9B),
                        Offset(u * x, u * y), Offset(u * a, u * b), 2.7f * u, cap = StrokeCap.Round)
                    edge(2,30,4,21); edge(4,21,23,2); edge(23,2,30,9); edge(30,9,11,28)
                    edge(11,28,2,30); edge(19,6,26,13)
                }
            }
            val round = RoundedCornerShape(50)
            Box(Modifier.fillMaxHeight().clickable(role = Role.Button, onClick = onMcp).padding(horizontal = 9.dp),
                contentAlignment = Alignment.Center) {
                Row(Modifier.background(Color.White, round).border(.65.dp, Color(0xFFC3BDC4), round)
                    .padding(start = 6.dp, end = 1.dp, top = 1.dp, bottom = 1.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("MCP", color = Color(0xFF59616A), fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1)
                    Spacer(Modifier.width(4.dp))
                    Box(Modifier.background(Color(0xFFF9EAF2), round).defaultMinSize(minWidth = 18.dp, minHeight = 16.dp)
                        .padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
                        Text(mcpCount.toString(), color = Color(0xFF98657D), fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1)
                    }
                }
            }
            Spacer(Modifier.height(13.dp).width(.7.dp).background(Color(0xFFD9D5D9)))
            Box(Modifier.width(32.dp).fillMaxHeight().clickable(role = Role.Button, onClick = onNewChat),
                contentAlignment = Alignment.CenterEnd) {
                Image(painterResource(R.drawable.musi_nav_new), "新建对话", Modifier.size(17.dp))
            }
        }
        key(chatId, owner) {
            val part = when (hour) { in 6..10 -> 0; in 11..17 -> 1; else -> 2 }
            MusiWindowScene(part, owner, loading)
            Box(Modifier.widthIn(max = 540.dp).fillMaxWidth()) {
                TogetherMusicPanel(owner = owner, share = share, musi = true)
            }
        }
    }
}

@Composable
private fun MusiWindowScene(part: Int, owner: String, loading: Boolean) {
    var journalOpen by remember { mutableStateOf(false) }
    if (journalOpen) PocketDialog { journalOpen = false }
    val context = LocalContext.current
    val listening by remember(owner) {
        TogetherMusic.state.map { it.enabled && it.playing && TogetherMusic.owner == owner }
            .distinctUntilChanged()
    }.collectAsState(initial = false)
    val room = when (part) { 0 -> R.drawable.musi_room_dawn; 1 -> R.drawable.musi_room_day; else -> R.drawable.musi_room_night }
    val (caption, label) = when {
        loading -> R.drawable.musi_mood_busy to "阿辞在想事"
        listening -> R.drawable.musi_mood_listening to "阿辞在听歌"
        part == 0 -> R.drawable.musi_mood_morning to "早安，小葵"
        part == 2 -> R.drawable.musi_mood_evening to "晚安，小葵"
        else -> R.drawable.musi_mood_idle to "阿辞在发呆"
    }
    BoxWithConstraints(Modifier.widthIn(max = 540.dp).fillMaxWidth().aspectRatio(1168f / 287f)) {
        val u = maxWidth / 1168f
        Image(painterResource(room), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        val x = when (part) { 0 -> 162; 1 -> 463; else -> 173 }
        val y = when (part) { 0 -> 57; 1 -> 33; else -> 22 }
        Image(painterResource(caption), label, Modifier.offset(x = u * x.toFloat(), y = u * y.toFloat()).size(u * 234, u * 36),
            colorFilter = ColorFilter.tint(if (part == 1) Color(0xFFFFFBFF) else Color(0xFF5C5175)),
            contentScale = ContentScale.FillBounds)
        Image(painterResource(R.drawable.musi_mood_heart), null,
            Modifier.offset(x = u * (x + 203), y = u * (y + 7)).size(u * 28, u * 24))
        // Keep the journal in the room. Its hit target also covers the NEW tab.
        val bookX = when (part) { 0 -> 471; 1 -> 305; else -> 518 }
        val bookY = when (part) { 0 -> 139; 1 -> 82; else -> 71 }
        if (part == 0) {
            Image(painterResource(R.drawable.musi_pocket_table), null,
                Modifier.offset(x = u * 448, y = u * 232).size(u * 156, u * 40),
                contentScale = ContentScale.FillBounds)
        }
        val unread = PocketBadge.unread
        val bookArt = if (unread) R.drawable.musi_pocket_fresh else R.drawable.musi_pocket_open
        Image(painterResource(bookArt), null,
            Modifier.offset(x = u * bookX, y = u * bookY).size(u * 124, u * 104),
            contentScale = ContentScale.FillBounds)
        Box(Modifier.offset(x = u * (bookX - 20), y = u * (bookY - 16)).size(u * 164, u * 156)
            .semantics { contentDescription = if (unread) "口袋手帐，有新内容" else "口袋手帐" }
            .clickable(role = Role.Button) { journalOpen = true })
        Box(Modifier.offset(x = u * 904, y = u * 78).size(u * 146, u * 148)
            .semantics { contentDescription = "鱼缸，池塘尚未接入" }
            .clickable(role = Role.Button) { Toast.makeText(context, "池塘尚未接入", Toast.LENGTH_SHORT).show() })
    }
}

@Composable
internal fun MusiWindowDeck(active: Boolean, state: TogetherState, open: () -> Unit) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val playing = active && (state.playing || state.loading)
    val song = if (active) state.song else null
    val ms = if (active) state.position.coerceAtLeast(0) else 0
    val ratio = if (active && state.duration > 0) (ms.toFloat() / state.duration).coerceIn(0f, 1f) else 0f
    fun pending() { Toast.makeText(context, "阿辞电台尚未开播", Toast.LENGTH_SHORT).show() }
    fun control(step: Int) {
        when {
            !active || state.songs.isEmpty() -> open()
            step == 0 -> TogetherMusic.toggle()
            else -> TogetherMusic.next(step)
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val u = maxWidth / 1168f
        val h = maxOf(40.dp, u * 144)
        Box(Modifier.fillMaxWidth().height(h)) {
            val art = if (playing) R.drawable.musi_strip_pause else R.drawable.musi_strip_play
            Image(painterResource(art), null, Modifier.align(Alignment.Center).fillMaxWidth().height(u * 114),
                contentScale = ContentScale.FillBounds)
            if (!active) {
                Image(painterResource(R.drawable.musi_radio_label), null,
                    Modifier.align(Alignment.CenterStart).offset(x = u * 36).size(u * 195, u * 52))
            }
            Box(Modifier.width(u * 249).fillMaxHeight().semantics { contentDescription = "选择电台或一起听" }
                .clickable(role = Role.Button) { menu = true }) {
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("阿辞电台 · 待开播") }, onClick = { menu = false; pending() })
                    DropdownMenuItem(text = { Text("一起听") }, onClick = { menu = false; open() })
                }
            }
            Box(Modifier.offset(x = u * 249).width(u * 530).fillMaxHeight()
                .clickable(role = Role.Button, onClickLabel = "打开一起听", onClick = open),
                contentAlignment = Alignment.CenterStart) {
                if (song != null && !state.loading) {
                    Text(song.name, Modifier.padding(start = u * 15).width(u * 286), fontSize = 10.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color(0xFF41464C))
                } else {
                    val (res, desc) = when {
                        !active -> R.drawable.musi_text_station to "电台待开播，点此打开一起听"
                        state.loading -> R.drawable.musi_text_wait to "加载中"
                        else -> R.drawable.musi_text_pick to "点击选歌"
                    }
                    Image(painterResource(res), desc, Modifier.offset(x = u * 15).size(u * (if (state.loading && active) 111 else if (active) 150 else 189), u * 33))
                }
            }
            Column(Modifier.align(Alignment.CenterStart).offset(x = u * 572).width(u * 179), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${(ms / 60000).toString().padStart(2, '0')}:${(ms / 1000 % 60).toString().padStart(2, '0')}",
                    fontFamily = FontFamily.Monospace, color = Color(0xFF646A73), maxLines = 1, fontSize = 8.sp, lineHeight = 9.sp)
                Spacer(Modifier.height(u * 6))
                Canvas(Modifier.fillMaxWidth().height(u * 11)) {
                    val step = this.size.width / 14f
                    repeat(14) { n ->
                        val color = when { n >= ratio * 14f -> Color(0xFFEFEDF1); n < 4 -> Color(0xFF9BAABA); else -> Color(0xFFD7A0B9) }
                        drawRect(color, Offset(step * n, 0f), androidx.compose.ui.geometry.Size(step * .77f, this.size.height))
                    }
                }
            }
            for (index in 0..2) {
                val label = when (index) { 0 -> "上一首"; 1 -> if (playing) "暂停" else "播放"; else -> "下一首" }
                Box(Modifier.offset(x = u * (779 + index * 129)).width(u * 129).fillMaxHeight()
                    .semantics { contentDescription = label }.clickable(role = Role.Button) { control(index - 1) })
            }
        }
    }
}
