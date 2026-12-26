package me.rerere.rikkahub.companion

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
                Row(
                    Modifier.shadow(1.dp, round, clip = false)
                        .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFF0F2F5))), round)
                        .border(0.8.dp, Color(0xFF8E98A0), round)
                        .padding(0.8.dp).heightIn(min = 12.5.dp).height(IntrinsicSize.Min),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("MCP", modifier = Modifier.padding(start = 6.dp, end = 5.dp),
                        fontWeight = FontWeight.Normal,
                        color = Color(0xFF41484E), fontSize = 8.5.sp, lineHeight = 10.sp, maxLines = 1)
                    Box(
                        Modifier.fillMaxHeight().widthIn(min = 13.dp)
                            .background(Color(0xFFFAF0F5), RoundedCornerShape(topEnd = 10.dp, bottomEnd = 10.dp))
                            .drawBehind {
                                val dash = 1.6.dp.toPx()
                                var y = 2.dp.toPx()
                                while (y + dash <= size.height - 1.dp.toPx()) {
                                    drawLine(Color(0xFF8E98A0), Offset(0f, y), Offset(0f, y + dash), 0.8.dp.toPx())
                                    y += 2f * dash
                                }
                            }.padding(horizontal = 3.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(mcpCount.toString(), fontWeight = FontWeight.Normal,
                            color = Color(0xFF805C72), fontSize = 8.5.sp, lineHeight = 10.sp, maxLines = 1)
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
                TogetherMusicPanel(owner = owner, share = share, musi = true, radioChat = chatId)
            }
        }
    }
}

@Composable
private fun MusiWindowScene(part: Int, owner: String, loading: Boolean) {
    var journalOpen by remember { mutableStateOf(false) }
    if (journalOpen) PocketDialog { journalOpen = false }
    var kuiOpen by remember { mutableStateOf(false) }
    if (kuiOpen) KuiPanel { kuiOpen = false }
    var pondOpen by remember { mutableStateOf(false) }
    if (pondOpen) PondPanel { pondOpen = false }
    val listening by remember(owner) {
        TogetherMusic.state.map { it.enabled && it.playing && TogetherMusic.owner == owner }
            .distinctUntilChanged()
    }.collectAsState(initial = false)
    BoxWithConstraints(Modifier.widthIn(max = 540.dp).fillMaxWidth().aspectRatio(1168f / 287f)) {
        val u = maxWidth / 1168f
        MusiRoomMotion(part, loading, listening, journalOpen, Modifier.fillMaxSize())
        // Keep the journal in the room. Its hit target also covers the NEW tab.
        val bookX = when (part) { 0 -> 471; 1 -> 252; else -> 518 }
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
        val kuiX = when (part) { 0 -> 652; 1 -> 390; else -> 240 }
        val kuiY = when (part) { 0 -> 104; 1 -> 109; else -> 74 }
        Box(Modifier.offset(x = u * kuiX, y = u * kuiY).size(u * 136, u * 148)
            .semantics { contentDescription = "养小葵" }
            .clickable(role = Role.Button) { kuiOpen = true })
        Box(Modifier.offset(x = u * 904, y = u * 78).size(u * 146, u * 148)
            .semantics { contentDescription = "打开小葵的池塘" }
            .clickable(role = Role.Button) { pondOpen = true })
    }
}

@Composable
internal fun MusiWindowDeck(owner: String, chatId: String, active: Boolean, state: TogetherState, open: () -> Unit) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val fm = RadioDirector.matches(owner, chatId)
    var expanded by remember(owner, chatId, fm) { mutableStateOf(false) }
    if (fm && expanded) RadioPanel(owner, chatId) { expanded = false }
    val playing = if (fm) RadioDirector.running else active && (state.playing || state.loading)
    val song = if (active) state.song else null
    val ms = if (fm) RadioDirector.elapsed else if (active) state.position.coerceAtLeast(0) else 0
    val ratio = if (fm) RadioDirector.progress.coerceIn(0f, 1f) else if (active && state.duration > 0) (ms.toFloat() / state.duration).coerceIn(0f, 1f) else 0f
    fun broadcast() { RadioDirector.start(context, owner, chatId) }
    fun control(step: Int) {
        when {
            fm -> RadioDirector.control(step)
            !active && step == 0 -> broadcast()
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
            Image(painterResource(art), null, Modifier.align(Alignment.Center).fillMaxWidth().height(u * 130),
                contentScale = ContentScale.FillBounds)
            if (!active) {
                Image(painterResource(R.drawable.musi_radio_label), null,
                    Modifier.align(Alignment.CenterStart).offset(x = u * 36).size(u * 195, u * 52))
            }
            // The plate contains only the note and arrow. Use the phone font for both modes.
            val stationName = if (active) "一起听" else "阿辞电台"
            val labelPaint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
            Canvas(Modifier.align(Alignment.CenterStart).offset(x = u * 36).size(u * 195, u * 52)) {
                drawMusiLabel(labelPaint, stationName, 105f, 26f, 26f, 113f, 195f, 52f, 0xFF41464C.toInt())
            }
            Box(Modifier.width(u * 249).fillMaxHeight().semantics { contentDescription = "$stationName，选择电台或一起听" }
                .clickable(role = Role.Button) { menu = true }) {
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(if (fm) "结束电台" else "阿辞电台 · 开播") }, onClick = {
                        menu = false
                        if (fm) RadioDirector.finish() else broadcast()
                    })
                    DropdownMenuItem(text = { Text("一起听") }, onClick = { menu = false; open() })
                }
            }
            Box(Modifier.offset(x = u * 249).width(u * 530).fillMaxHeight()
                .clickable(role = Role.Button, onClickLabel = if (fm) "展开电台播放器与插话" else "打开一起听") {
                    if (fm) expanded = true else open()
                },
                contentAlignment = Alignment.CenterStart) {
                if (song != null && !state.loading) {
                    Text(song.name, Modifier.padding(start = u * 15).width(u * 286), fontSize = 10.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color(0xFF41464C))
                } else {
                    val status = when {
                        fm -> RadioDirector.title
                        !active -> "电台待开播"
                        state.loading -> "加载中"
                        else -> "点击选歌"
                    }
                    Text(status, Modifier.padding(start = u * 15).width(u * (if (fm) 186 else 286)), fontSize = 10.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color(0xFF41464C))
                }
            }
            if (fm) Box(Modifier.offset(x = u * 450).width(u * 120).fillMaxHeight()
                .clickable(role = Role.Button) { expanded = true }, contentAlignment = Alignment.Center) {
                Text("插话", color = Color(0xFF9C5477), fontSize = 10.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, modifier = Modifier.background(Color(0xFFF8E9F0), RoundedCornerShape(12.dp))
                        .padding(horizontal = 5.dp, vertical = 3.dp))
            }
            Column(Modifier.align(Alignment.CenterStart).offset(x = u * 572).width(u * 179), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${(ms / 60000).toString().padStart(2, '0')}:${(ms / 1000 % 60).toString().padStart(2, '0')}",
                    color = Color(0xFF646A73), maxLines = 1, fontSize = 8.sp, lineHeight = 9.sp)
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
                val label = when (index) { 0 -> if (fm) "重播" else "上一首"; 1 -> if (playing) "暂停" else "播放"; else -> if (fm) "下一段" else "下一首" }
                Box(Modifier.offset(x = u * (779 + index * 129)).width(u * 129).fillMaxHeight()
                    .semantics { contentDescription = label }.clickable(role = Role.Button) { control(index - 1) })
            }
        }
    }
}
