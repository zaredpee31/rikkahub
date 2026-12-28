package me.rerere.rikkahub.companion

import android.media.AudioManager
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import me.rerere.rikkahub.ui.components.message.HoldToTalk
import me.rerere.rikkahub.ui.components.ui.permission.PermissionManager
import me.rerere.rikkahub.ui.components.ui.permission.PermissionRecordAudio
import me.rerere.rikkahub.ui.components.ui.permission.PermissionState
import me.rerere.rikkahub.ui.components.ui.permission.rememberPermissionState
import me.rerere.rikkahub.ui.hooks.LocalVoiceNote
import kotlin.math.sin

private val fmInk = Color(0xFF17171A)
private val fmSub = Color(0xFF73737A)
private val fmPaper = Color(0xFFF4F4F7)
private val fmRose = Color(0xFFBA658D)
private val fmBlue = Color(0xFF778DA6)

@Composable
private fun RadioMeter(running: Boolean) {
    val phase = if (running) {
        val clock = rememberInfiniteTransition(label = "radio")
        clock.animateFloat(0f, 6.2831855f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "wave")
    } else null
    Canvas(Modifier.width(116.dp).height(22.dp)) {
        val angle = phase?.value ?: 0f
        repeat(29) { i ->
            val x = size.width * (i + .5f) / 29f
            val h = size.height * if (running) .12f + .33f * kotlin.math.abs(sin(angle + i * .54f) * sin(i * .21f + angle)) else .09f
            drawLine(if (i < 10) fmBlue else Color(0xFFD7A0B9), Offset(x, center.y-h), Offset(x, center.y+h), 2.dp.toPx(), StrokeCap.Round)
        }
    }
}

@Composable
private fun BoxScope.RadioLines() {
    val rows = RadioDirector.captions
    val scroll = rememberLazyListState()
    val dragged by scroll.interactionSource.collectIsDraggedAsState()
    var follow by remember { mutableStateOf(true) }
    LaunchedEffect(dragged) { if (dragged) follow = false }
    val newest = rows.lastOrNull()?.id
    val viewport by remember(scroll) { derivedStateOf { scroll.layoutInfo.viewportSize.height } }
    LaunchedEffect(newest, follow, viewport) {
        if (!follow || rows.isEmpty() || viewport <= 0) return@LaunchedEffect
        val last = rows.lastIndex
        if (last - scroll.firstVisibleItemIndex > 10) scroll.scrollToItem(last)
        else scroll.animateScrollToItem(last)
    }
    if (rows.isEmpty()) {
        Text(RadioDirector.title.ifBlank { "正在准备节目…" }, Modifier.align(Alignment.Center), color = fmSub, fontSize = 14.sp)
    } else {
        LazyColumn(state = scroll, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = 14.dp)) {
            itemsIndexed(rows, key = { _, row -> row.id }) { _, row ->
                val live = row.id == RadioDirector.currentCaption
                val tint = when { row.listener -> fmBlue; live -> fmInk; else -> Color(0xFF92929C) }
                Text(if (row.listener) "小葵 · ${row.text}" else row.text,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    color = tint, fontWeight = if (live) FontWeight.Bold else FontWeight.Medium,
                    fontSize = if (live) 18.sp else 15.sp, lineHeight = if (live) 28.sp else 24.sp)
            }
        }
        if (!follow) Surface(Modifier.align(Alignment.BottomEnd).padding(4.dp), shape = CircleShape,
            shadowElevation = 3.dp, color = Color.White) {
            Text("回到直播 ↓", Modifier.clickable(role = Role.Button) { follow = true }.padding(horizontal = 13.dp, vertical = 9.dp),
                color = fmRose, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun RadioInput(who: String, chat: String, permission: PermissionState) {
    val context = LocalContext.current.applicationContext
    val life = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val asr = remember(who, chat) { LocalVoiceNote(context, scope) }
    val audio by asr.state.collectAsState()
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var voice by remember { mutableStateOf(false) }
    var slide by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }
    var draft by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    val running = RadioDirector.running
    val holding = RadioDirector.micHeld
    fun commit() {
        if (draft.isBlank()) return
        if (RadioDirector.send(who, chat, draft.trim())) {
            draft = ""; error = ""; focus.clearFocus(); keyboard?.hide()
        } else error = "请先继续播放电台"
    }
    fun cancel() {
        result = ""; slide = false; asr.cancel()
        RadioDirector.releaseMic(who, chat, "")
    }
    DisposableEffect(asr, life) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) cancel() }
        life.lifecycle.addObserver(observer)
        onDispose { life.lifecycle.removeObserver(observer); cancel(); asr.dispose() }
    }
    LaunchedEffect(audio.isRecording, holding) {
        if (!holding && !RadioDirector.micHeld && audio.isRecording) { asr.cancel(); return@LaunchedEffect }
        if (holding && !asr.state.value.isRecording) {
            val text = result; result = ""
            error = asr.state.value.errorMessage.orEmpty()
            RadioDirector.releaseMic(who, chat, text)
        }
    }
    val hint = if (audio.isRecording) audio.transcript else error
    if (hint.isNotBlank()) Text(hint, Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 3.dp),
        color = if (audio.isRecording) fmSub else fmRose, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(23.dp)).background(fmPaper).padding(horizontal = 3.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp).clip(CircleShape).semantics { contentDescription = if (voice) "切回打字" else "语音插话" }
            .clickable(enabled = !holding, role = Role.Button) {
                voice = !voice; error = ""; focus.clearFocus(); keyboard?.hide()
            }, contentAlignment = Alignment.Center) {
            if (voice) Text("键盘", fontSize = 12.sp, color = fmInk, fontWeight = FontWeight.Bold)
            else Canvas(Modifier.size(22.dp)) {
                val u = size.width/22f
                drawLine(fmInk,Offset(11*u,5*u),Offset(11*u,10*u),6*u,StrokeCap.Round)
                drawArc(fmInk,0f,180f,false,Offset(4*u,3*u),androidx.compose.ui.geometry.Size(14*u,14*u),style = androidx.compose.ui.graphics.drawscope.Stroke(1.6f*u,cap=StrokeCap.Round))
                drawLine(fmInk,Offset(11*u,17*u),Offset(11*u,20*u),1.6f*u,StrokeCap.Round)
            }
        }
        if (voice) {
            Box(Modifier.weight(1f).padding(end = 5.dp)) {
                HoldToTalk(recording = audio.isRecording, cancelling = slide,
                    onDown = {
                        when {
                            !running -> { error = "请先继续播放电台"; false }
                            !permission.allRequiredPermissionsGranted -> { permission.requestPermissions(); false }
                            !RadioDirector.holdMic(who, chat) -> false
                            else -> {
                                error = ""; result = ""; slide = false
                                val ok = runCatching { asr.begin() }.getOrDefault(false)
                                if (!ok) { error = "暂时无法录音"; RadioDirector.releaseMic(who, chat, "") }
                                ok
                            }
                        }
                    }, onSlide = { slide = it }, onUp = { cancelled ->
                        slide = false
                        if (cancelled) cancel() else asr.finish { text, _ -> result = text.trim() }
                    })
            }
        } else {
            Box(Modifier.weight(1f).padding(vertical = 6.dp)) {
                if (draft.isEmpty()) Text(if (running) "插话 · 想说点什么？" else "电台已暂停", color = fmSub, fontSize = 14.sp)
                BasicTextField(value = draft, onValueChange = { draft = it; error = "" }, modifier = Modifier.fillMaxWidth(),
                    maxLines = 3, textStyle = TextStyle(color = fmInk, fontSize = 14.sp, lineHeight = 21.sp),
                    cursorBrush = SolidColor(fmRose), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { commit() }))
            }
            val enabled = running && draft.isNotBlank() && !holding
            Box(Modifier.size(42.dp).clip(CircleShape).clickable(enabled = enabled, role = Role.Button) { commit() },
                contentAlignment = Alignment.Center) {
                Text("发送", color = if (enabled) fmRose else Color(0xFFACADB5), fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
internal fun RadioPanel(who: String, chat: String, dismiss: () -> Unit) {
    // Dialog wraps LocalContext; register the permission launchers on the host activity.
    val permission = rememberPermissionState(PermissionRecordAudio)
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        (LocalView.current.parent as? DialogWindowProvider)?.window?.let { window ->
            SideEffect { window.setDimAmount(.08f); window.volumeControlStream = AudioManager.STREAM_MUSIC }
        }
        val fm = RadioDirector
        val playing = fm.running && !fm.micHeld
        BoxWithConstraints(Modifier.fillMaxSize().imePadding().navigationBarsPadding().statusBarsPadding(), contentAlignment = Alignment.BottomCenter) {
            Box(Modifier.matchParentSize().clickable(remember { MutableInteractionSource() }, null) { dismiss() })
            val bottom = if (maxHeight > 650.dp) 88.dp else 6.dp
            val h = minOf(540.dp, maxHeight - bottom - 4.dp).coerceAtLeast(1.dp)
            val compact = h < 355.dp
            Surface(Modifier.padding(bottom = bottom).widthIn(max = 420.dp).fillMaxWidth(.94f).height(h),
                shape = RoundedCornerShape(26.dp), color = Color.White, contentColor = fmInk, shadowElevation = 9.dp) {
                Column(Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(bottom = 12.dp),horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.padding(top = 9.dp).size(32.dp,4.dp).background(Color(0xFFD4D4D9),CircleShape))
                    Box(Modifier.fillMaxWidth().height(42.dp), contentAlignment = Alignment.Center) {
                        Text(when { fm.micHeld -> "●  录音中"; playing -> "●  LIVE"; else -> "暂停" }, Modifier.align(Alignment.CenterStart),
                            color = if (playing || fm.micHeld) fmRose else fmSub, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text("阿辞电台", fontSize = 13.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
                        Box(Modifier.align(Alignment.CenterEnd)) { MusiPlayerGlyph("收起", dismiss) }
                    }
                    if (!compact) {
                        Text(fm.showName.ifBlank { "正在准备节目" }, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        val showStatus = !playing || fm.title.startsWith("正在") || fm.title.startsWith("准备")
                        Text(if (showStatus) fm.title else fm.subject.ifBlank { fm.title }, fontSize = 13.sp, color = fmSub, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(7.dp)); RadioMeter(playing)
                    }
                    if (h > 300.dp) Row(Modifier.fillMaxWidth().height(38.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                        Text(if (fm.bedEnabled) "底乐 · 开" else "底乐 · 关",
                            Modifier.clickable(enabled = !fm.micHeld, role = Role.Button) { fm.toggleBed() }.padding(9.dp),
                            fontSize = 12.sp, color = if (fm.bedEnabled) fmRose else fmSub)
                        Text(if (fm.songsEnabled) "插歌 · 开" else "插歌 · 关",
                            Modifier.clickable(enabled = !fm.micHeld, role = Role.Button) { fm.toggleSongs() }.padding(9.dp),
                            fontSize = 12.sp, color = if (fm.songsEnabled) fmRose else fmSub)
                    }
                    Box(Modifier.fillMaxWidth().weight(1f).padding(vertical = 6.dp)) { RadioLines() }
                    if (!compact) {
                        Text(fm.musicLabel, color = fmSub, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(Modifier.fillMaxWidth().height(25.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f).height(3.dp).background(fmPaper, CircleShape)) {
                                Box(Modifier.fillMaxWidth(fm.progress.coerceIn(0f,1f)).height(3.dp).background(fmRose, CircleShape))
                            }
                            Text("%02d:%02d".format(fm.elapsed/60000, fm.elapsed/1000%60), Modifier.padding(start = 10.dp), color = fmSub, fontSize = 11.sp)
                        }
                    }
                    if (h > 250.dp) Row(Modifier.fillMaxWidth().height(55.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.width(40.dp))
                        MusiPlayerGlyph("上一首") { fm.control(-1) }
                        MusiPlayerGlyph(if (fm.running) "暂停" else "播放") { fm.control(0) }
                        MusiPlayerGlyph("下一首") { fm.control(1) }
                        Text("收播", Modifier.clickable(enabled = !fm.micHeld) { fm.finish(); dismiss() }.padding(8.dp), color = fmSub, fontSize = 11.sp)
                    }
                    RadioInput(who, chat, permission)
                }
            }
        }
    }
    PermissionManager(permissionState = permission)
}
