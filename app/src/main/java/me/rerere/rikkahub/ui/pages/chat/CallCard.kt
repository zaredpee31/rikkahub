package me.rerere.rikkahub.ui.pages.chat

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ArrowDown01
import me.rerere.hugeicons.stroke.Mic01
import me.rerere.hugeicons.stroke.VolumeHigh
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.Avatar
import me.rerere.rikkahub.ui.components.ui.UIAvatar
import kotlin.math.PI
import kotlin.math.sin

private val callInk = Color(0xFF19191D)
private val rose = Color(0xFFC66477)

@Composable
internal fun CallCard(
    settings: Settings,
    assistant: Assistant,
    voice: VoiceSessionController,
    host: AcCallHost,
    phase: VoicePhase,
    fold: () -> Unit,
) {
    val state by voice.state.collectAsStateWithLifecycle()
    val started by host.started.collectAsStateWithLifecycle()
    val output by host.route.collectAsStateWithLifecycle()
    val speaker = output.legacySpeakerOn ?: (output.activeOutput?.kind == me.rerere.rikkahub.service.VoiceCallAudioDeviceKind.SPEAKER)
    var duration by remember { mutableStateOf("00:00") }
    LaunchedEffect(started) {
        while (started != 0L) {
            duration = host.duration()
            delay(1000L)
        }
    }
    val status = when {
        phase == VoicePhase.Connecting -> "正在连接…"
        phase == VoicePhase.Speaking -> "对方正在说话"
        state.recoveryNotice != null -> state.recoveryNotice.orEmpty()
        state.humanTurnInProgress -> "你正在说话"
        state.pendingReplies > 0 -> "等待回应…"
        !state.microphoneEnabled -> "麦克风已静音"
        phase == VoicePhase.Transcribing -> "正在识别…"
        else -> "正在聆听"
    }
    Dialog(onDismissRequest = fold, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setDimAmount(.08f) }
        BoxWithConstraints(
            Modifier.fillMaxSize().imePadding().navigationBarsPadding().statusBarsPadding(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(Modifier.matchParentSize().clickable(onClick = fold))
            val bottom = if (maxHeight > 610.dp) 100.dp else 8.dp
            val h = minOf(490.dp, maxHeight - bottom - 4.dp).coerceAtLeast(1.dp)
            val compact = h < 340.dp
            Surface(
                Modifier.padding(bottom = bottom).widthIn(max = 420.dp).fillMaxWidth(.94f).height(h),
                shape = RoundedCornerShape(26.dp), color = Color.White, contentColor = callInk, shadowElevation = 9.dp,
            ) {
                Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.padding(top = 9.dp).size(32.dp, 4.dp).background(Color(0xFFD4D4D9), CircleShape))
                    Box(Modifier.fillMaxWidth().height(43.dp), contentAlignment = Alignment.Center) {
                        Text("CALL", fontSize = 12.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
                        IconButton(onClick = fold, modifier = Modifier.align(Alignment.CenterEnd)) {
                            Icon(HugeIcons.ArrowDown01, contentDescription = "收起通话")
                        }
                    }
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CallFaces(settings, assistant, phase, compact)
                    }
                    Text(duration, fontSize = if (compact) 18.sp else 28.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Medium)
                    Text(status, color = Color(0xFF717178), fontSize = 13.sp, maxLines = 1)
                    Spacer(Modifier.height(if (compact) 6.dp else 34.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        CallButton(if (!state.microphoneEnabled) "取消静音" else "静音", !state.microphoneEnabled, { voice.setMicrophoneEnabled(!state.microphoneEnabled) }) {
                            Icon(HugeIcons.Mic01, contentDescription = null, tint = it)
                        }
                        CallButton("挂断", true, host::stop, hangUp = true) { tint ->
                            Canvas(Modifier.size(28.dp)) {
                                val w = size.width
                                val receiver = Path().apply {
                                    moveTo(.04f*w, .65f*w)
                                    cubicTo(-.1f*w, .18f*w, 1.1f*w, .18f*w, .96f*w, .65f*w)
                                    lineTo(.73f*w, .61f*w)
                                    lineTo(.69f*w, .49f*w)
                                    cubicTo(.55f*w, .45f*w, .45f*w, .45f*w, .31f*w, .49f*w)
                                    lineTo(.27f*w, .61f*w)
                                    close()
                                }
                                drawPath(receiver, tint)
                            }
                        }
                        CallButton(if (speaker) "免提开" else "免提关", speaker, host::toggleSpeaker) {
                            Icon(HugeIcons.VolumeHigh, contentDescription = null, tint = it)
                        }
                    }
                    Spacer(Modifier.height(if (compact) 4.dp else 32.dp))
                }
            }
        }
    }
}

@Composable
private fun CallButton(label: String, active: Boolean, action: () -> Unit, hangUp: Boolean = false, icon: @Composable (Color) -> Unit) {
    val bg = if (hangUp) rose else if (active) callInk else Color(0xFFF2F2F5)
    Column(
        Modifier.width(80.dp).clip(RoundedCornerShape(20.dp)).clickable(onClick = action),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(54.dp).background(bg, CircleShape), contentAlignment = Alignment.Center) {
            icon(if (active) Color.White else callInk)
        }
        Text(label, modifier = Modifier.padding(top = 6.dp), fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
private fun CallFaces(settings: Settings, assistant: Assistant, phase: VoicePhase, compact: Boolean) {
    val transition = rememberInfiniteTransition(label = "call")
    val progress = transition.animateFloat(
        0f, 1f, infiniteRepeatable(tween(2800, easing = LinearEasing)), label = "breathing",
    )
    val outgoing = phase == VoicePhase.Transcribing
    val incoming = phase == VoicePhase.Speaking
    @Composable
    fun Face(name: String, avatar: Avatar, talking: Boolean) {
        Box(Modifier.size(if (compact) 62.dp else 96.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f
                val pulse = sin(progress.value * 2 * PI).toFloat()
                val tint = if (talking) rose else callInk
                drawCircle(tint.copy(alpha = if (talking) .14f else .045f), r * (.86f + pulse * .05f))
                drawCircle(tint.copy(alpha = if (talking) .32f else .10f), r * (.95f + pulse * .04f), style = Stroke(1.dp.toPx()))
            }
            UIAvatar(name = name, value = avatar, modifier = Modifier.fillMaxSize(.72f), shape = CircleShape)
        }
    }
    Row(Modifier.fillMaxWidth(.94f), verticalAlignment = Alignment.CenterVertically) {
        val display = settings.displaySetting
        Face(display.userNickname.ifBlank { "我" }, display.userAvatar, outgoing)
        Canvas(Modifier.weight(1f).height(46.dp).padding(horizontal = 6.dp)) {
            val direction = if (incoming) -1 else 1
            val t = progress.value * direction * 3
            for (i in 0..14) {
                val x = (i + .5f) / 15f
                val envelope = sin(PI * x).toFloat()
                val signal = (.5 + .5 * sin(2 * PI * (x * 1.5 - t))).toFloat()
                val half = if (incoming || outgoing) size.height * (.05f + .40f * signal * envelope) else 1.dp.toPx()
                drawLine(
                    if (incoming || outgoing) rose else Color(0xFFD3CDD1),
                    Offset(x * size.width, center.y - half), Offset(x * size.width, center.y + half),
                    strokeWidth = minOf(3.dp.toPx(), size.width / 23f), cap = StrokeCap.Round,
                )
            }
        }
        Face(assistant.name, assistant.avatar, incoming)
    }
}
