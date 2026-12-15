package me.rerere.rikkahub.companion

import coil3.compose.AsyncImage
import coil3.compose.rememberAsyncImagePainter
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale

import androidx.compose.animation.core.*
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.layout
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.PI
import kotlin.math.sin
import me.rerere.rikkahub.data.model.Avatar
import me.rerere.rikkahub.ui.components.ui.UIAvatar

// ===== 奶油小熊：第三套皮肤。只有 layout="bear" / avatarFrame="bearhood" / floor.style="bear" 才走这里，MUSI 和冷淡风不碰 =====

/** 一诺小熊的原图，搬到了家里服务器 */
const val BEAR_IMG = "https://43-166-23-196.sslip.io/dl/skins/bear/"

val BearCream = Color(0xFFFFF8E7)
val BearMilk = Color(0xFFFFFEFA)
val BearOat = Color(0xFFF1D9B5)
val BearOatDeep = Color(0xFFEBD0A8)
val BearCaramel = Color(0xFFD9B99B)
val BearLine = Color(0xFFB8957A)
val BearInk = Color(0xFF5D4037)
val BearSub = Color(0xFFA6866A)
private val BearTag = Color(0xFFAE8E74)
private val BearCheck = Color(0xFF9C7B66)
private val BearPress = Color(0xFFC9A27E)

fun isBearSkin(skin: ChatSkin?): Boolean = skin?.bubbleThem?.avatarFrame == "bearhood"

private fun DrawScope.bearEar(c: Offset, r: Float, fill: Color, inner: Color) {
    drawCircle(fill, r, c)
    drawCircle(BearLine, r, c, style = Stroke(0.9.dp.toPx()))
    drawCircle(inner, r * 0.52f, c)
}

/** 轻松熊式小熊头：豆豆眼、白口鼻、哑光平涂 */
fun DrawScope.bearHead(c: Offset, r: Float, face: Color = BearOatDeep) {
    val er = r * 0.36f
    bearEar(Offset(c.x - r * 0.7f, c.y - r * 0.68f), er, face, BearCream)
    bearEar(Offset(c.x + r * 0.7f, c.y - r * 0.68f), er, face, BearCream)
    drawCircle(face, r, c)
    drawCircle(BearLine, r, c, style = Stroke(0.9.dp.toPx()))
    drawOval(BearMilk, Offset(c.x - r * 0.42f, c.y + r * 0.02f), Size(r * 0.84f, r * 0.6f))
    drawCircle(BearInk, r * 0.09f, Offset(c.x - r * 0.4f, c.y - r * 0.12f))
    drawCircle(BearInk, r * 0.09f, Offset(c.x + r * 0.4f, c.y - r * 0.12f))
    drawOval(BearInk, Offset(c.x - r * 0.12f, c.y + r * 0.1f), Size(r * 0.24f, r * 0.16f))
}

fun DrawScope.bearPaw(c: Offset, r: Float, color: Color) {
    drawOval(color, Offset(c.x - r * 0.55f, c.y - r * 0.15f), Size(r * 1.1f, r * 0.85f))
    val t = r * 0.24f
    drawCircle(color, t, Offset(c.x - r * 0.62f, c.y - r * 0.38f))
    drawCircle(color, t, Offset(c.x - r * 0.2f, c.y - r * 0.68f))
    drawCircle(color, t, Offset(c.x + r * 0.22f, c.y - r * 0.68f))
    drawCircle(color, t, Offset(c.x + r * 0.62f, c.y - r * 0.38f))
}

fun DrawScope.bearHeart(c: Offset, r: Float, color: Color) {
    val p = Path().apply {
        moveTo(c.x, c.y + r * 0.9f)
        cubicTo(c.x - r * 1.6f, c.y - r * 0.1f, c.x - r * 0.7f, c.y - r * 1.3f, c.x, c.y - r * 0.4f)
        cubicTo(c.x + r * 0.7f, c.y - r * 1.3f, c.x + r * 1.6f, c.y - r * 0.1f, c.x, c.y + r * 0.9f)
        close()
    }
    drawPath(p, color)
}

/** 深咖格纹蝴蝶结，c 是结的中心，w 是总宽 */
fun DrawScope.checkBow(c: Offset, w: Float) {
    val h = w * 0.55f
    fun wing(sign: Float) = Path().apply {
        moveTo(c.x, c.y)
        cubicTo(c.x + sign * w * 0.2f, c.y - h * 0.75f, c.x + sign * w * 0.55f, c.y - h * 0.6f, c.x + sign * w * 0.5f, c.y)
        cubicTo(c.x + sign * w * 0.55f, c.y + h * 0.6f, c.x + sign * w * 0.2f, c.y + h * 0.75f, c.x, c.y)
        close()
    }
    val step = w / 7f
    listOf(wing(-1f), wing(1f)).forEach { p ->
        drawPath(p, BearCheck)
        clipPath(p) {
            var x = c.x - w
            while (x < c.x + w) { drawLine(BearCream.copy(alpha = 0.55f), Offset(x, c.y - h), Offset(x, c.y + h), step * 0.35f); x += step }
            var y = c.y - h
            while (y < c.y + h) { drawLine(BearCream.copy(alpha = 0.4f), Offset(c.x - w, y), Offset(c.x + w, y), step * 0.35f); y += step }
        }
    }
    drawCircle(Color(0xFF7E5F4C), w * 0.12f, c)
}

/** 浅色压花小熊饼干：圆角方块、四角小孔、中间压出熊脸 */
fun DrawScope.bearCookie(topLeft: Offset, s: Float) {
    val cr = CornerRadius(s * 0.22f)
    drawRoundRect(BearOatDeep, topLeft, Size(s, s), cr)
    drawRoundRect(BearLine, topLeft, Size(s, s), cr, style = Stroke(0.8.dp.toPx()))
    val c = Offset(topLeft.x + s / 2, topLeft.y + s / 2 + s * 0.05f)
    val r = s * 0.24f
    drawCircle(BearPress, r * 0.36f, Offset(c.x - r * 0.72f, c.y - r * 0.7f), style = Stroke(s * 0.045f))
    drawCircle(BearPress, r * 0.36f, Offset(c.x + r * 0.72f, c.y - r * 0.7f), style = Stroke(s * 0.045f))
    drawCircle(BearPress, r, c, style = Stroke(s * 0.05f))
    drawCircle(BearPress, s * 0.035f, Offset(c.x - r * 0.38f, c.y - r * 0.1f))
    drawCircle(BearPress, s * 0.035f, Offset(c.x + r * 0.38f, c.y - r * 0.1f))
    drawCircle(BearPress, s * 0.04f, Offset(c.x, c.y + r * 0.32f))
    val d = s * 0.14f
    listOf(Offset(d, d), Offset(s - d, d), Offset(d, s - d), Offset(s - d, s - d)).forEach {
        drawCircle(BearPress, s * 0.028f, topLeft + it)
    }
}

/** D 小熊兜帽头像框：她是奶油熊 + 格纹蝴蝶结，我是燕麦焦糖熊 + 小爪印。中间放真头像 */
@Composable
fun BearHood(name: String, avatar: Avatar, size: Float, mine: Boolean, loading: Boolean = false, onClick: (() -> Unit)? = null) {
    val hood = if (mine) BearCream else BearOatDeep
    val inner = if (mine) BearOat else BearCream
    val frameUrl = if (!mine) LocalChatSkin.current?.bubbleThem?.frameImage else null
    if (frameUrl != null) {
        Box(modifier = Modifier.size(size.dp)) {
            UIAvatar(
                name = name,
                value = avatar,
                modifier = Modifier.align(Alignment.Center).offset(y = (size * 0.03f).dp).size((size * 0.74f).dp),
                loading = loading,
                shape = CircleShape,
                onClick = onClick,
            )
            AsyncImage(model = frameUrl, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.matchParentSize())
        }
        return
    }

    Box(modifier = Modifier.size(size.dp)) {
        Canvas(Modifier.matchParentSize()) {
            val r = this.size.minDimension / 2
            val c = Offset(this.size.width / 2, this.size.height / 2 + r * 0.06f)
            bearEar(Offset(c.x - r * 0.68f, c.y - r * 0.72f), r * 0.3f, hood, inner)
            bearEar(Offset(c.x + r * 0.68f, c.y - r * 0.72f), r * 0.3f, hood, inner)
            drawCircle(hood, r * 0.9f, c)
            drawCircle(BearLine, r * 0.9f, c, style = Stroke(0.9.dp.toPx()))
        }
        UIAvatar(
            name = name,
            value = avatar,
            modifier = Modifier.align(Alignment.Center).offset(y = (size * 0.03f).dp).size((size * 0.64f).dp).border(1.dp, BearMilk, CircleShape),
            loading = loading,
            shape = CircleShape,
            onClick = onClick,
        )
        Canvas(Modifier.matchParentSize()) {
            val s = this.size.minDimension
            if (mine) checkBow(Offset(s * 0.82f, s * 0.86f), s * 0.36f)
            else {
                drawCircle(BearMilk, s * 0.15f, Offset(s * 0.84f, s * 0.84f))
                drawCircle(BearLine, s * 0.15f, Offset(s * 0.84f, s * 0.84f), style = Stroke(0.7.dp.toPx()))
                bearPaw(Offset(s * 0.84f, s * 0.87f), s * 0.11f, BearSub)
            }
        }
    }
}

/** 气泡：她那边上沿两只熊耳；我这边白底淡波点，左上趴一诺小熊头，右下一块小熊夹板 */
@Composable
fun Modifier.bearBubble(mine: Boolean, fill: Color, radius: Dp): Modifier {
    return this
        .padding(top = if (mine) 9.dp else 14.dp)
        .drawWithContent {
            val sh = 3.dp.toPx()
            val bh = size.height - sh
            val bs = Size(size.width, bh)
            val r = radius.toPx()
            val cr = CornerRadius(r)
            if (mine) {
                val er = 8.dp.toPx()
                bearEar(Offset(r + er * 0.3f, 1.dp.toPx()), er, BearCaramel, BearCream)
                bearEar(Offset(size.width - r - er * 0.3f, 1.dp.toPx()), er, BearCaramel, BearCream)
            }
            // 厚度：整块底板往下垫一层深燕麦，画在为它留出的 sh 空间里
            drawRoundRect(BearOatDeep, Offset(0f, sh), bs, cr)
            drawRoundRect(fill, Offset.Zero, bs, cr)
            if (!mine) {
                val body = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, bh, cr)) }
                clipPath(body) {
                    val g = 12.dp.toPx()
                    val dot = BearOat.copy(alpha = 0.6f)
                    var y = g / 2
                    var row = 0
                    while (y < bh) {
                        var x = if (row % 2 == 0) g / 2 else g
                        while (x < size.width) { drawCircle(dot, 1.3.dp.toPx(), Offset(x, y)); x += g }
                        y += g; row++
                    }
                }
            }
            drawRoundRect(BearLine, Offset.Zero, bs, cr, style = Stroke(1.dp.toPx()))
            val i = 3.dp.toPx()
            drawRoundRect(
                if (mine) BearCream else BearOat, Offset(i, i), Size(size.width - 2 * i, bh - 2 * i),
                CornerRadius((r - i).coerceAtLeast(2f)), style = Stroke(0.9.dp.toPx()),
            )
            drawContent()
            if (!mine) {
                // 右上角：一颗小爱心 + 两枚爪印
                bearHeart(Offset(size.width - 16.dp.toPx(), 1.dp.toPx()), 4.5.dp.toPx(), BearCaramel)
                bearPaw(Offset(size.width - 34.dp.toPx(), (-7).dp.toPx()), 4.dp.toPx(), BearOatDeep.copy(alpha = 0.55f))
                bearPaw(Offset(size.width - 49.dp.toPx(), (-2).dp.toPx()), 3.2.dp.toPx(), BearOatDeep.copy(alpha = 0.4f))
            }
        }
        .padding(bottom = 3.dp)
}

/** 旧的楼层底板，留着不用 */
fun Modifier.bearStacked(mine: Boolean): Modifier = this.drawBehind {
    val cr = CornerRadius(minOf(size.height / 2, 16.dp.toPx()))
    drawRoundRect(BearOat, Offset(0f, 2.5.dp.toPx()), size, cr)
    drawRoundRect(if (mine) BearCream else BearMilk, Offset.Zero, size, cr)
    drawRoundRect(BearLine, Offset.Zero, size, cr, style = Stroke(0.9.dp.toPx()))
}

fun Modifier.bearRound(): Modifier = this.background(BearMilk, CircleShape).border(0.9.dp, BearLine, CircleShape)

@Composable
fun BearChip(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(18.dp)) { bearCookie(Offset.Zero, this.size.minDimension) }
        Spacer(Modifier.width(3.dp))
        Text(text, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = BearSub, maxLines = 1)
    }
}

/** 楼层号：号码直接印在一块饼干上 */
@Composable
fun BearFloorCookie(text: String) {
    Box(
        modifier = Modifier
            .heightIn(min = 24.dp)
            .widthIn(min = 24.dp)
            .drawBehind {
                val cr = CornerRadius(6.dp.toPx())
                drawRoundRect(BearOatDeep, cornerRadius = cr)
                drawRoundRect(BearLine, cornerRadius = cr, style = Stroke(0.8.dp.toPx()))
                val d = 4.dp.toPx()
                listOf(Offset(d, d), Offset(size.width - d, d), Offset(d, size.height - d), Offset(size.width - d, size.height - d))
                    .forEach { drawCircle(BearPress, 0.8.dp.toPx(), it) }
            }
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, color = BearInk, maxLines = 1)
    }
}

/** 剪尾时间牌 */
@Composable
fun BearTimeTag(text: String) {
    Box(
        modifier = Modifier
            .drawBehind {
                val n = 7.dp.toPx()
                val p = Path().apply {
                    moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width - n, size.height / 2)
                    lineTo(size.width, size.height); lineTo(0f, size.height); close()
                }
                drawPath(p, BearTag)
            }
            .padding(start = 10.dp, end = 17.dp, top = 4.dp, bottom = 4.dp),
    ) {
        Text(text, fontSize = 10.sp, lineHeight = 12.sp, color = BearMilk, maxLines = 1)
    }
}

/** 奶油小胶囊：左边一个小图，右边字 */
@Composable
fun BearPill(text: String, onClick: (() -> Unit)? = null, icon: (DrawScope.() -> Unit)? = null) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .height(24.dp)
            .background(BearCream, shape)
            .border(0.9.dp, BearLine, shape)
            .then(if (onClick != null) Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick) else Modifier)
            .padding(start = 4.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (icon != null) Canvas(Modifier.size(16.dp)) { icon(this) } else Spacer(Modifier.width(4.dp))
        Text(text, fontSize = 10.sp, lineHeight = 12.sp, color = BearInk, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
    }
}

/** 助手那一行：焦糖熊兜帽头像 + 名字/时间 + 想了想小胶囊（点了开关思考） */
@Composable
fun BearAssistantHead(
    name: String,
    avatar: Avatar,
    avatarSize: Float,
    loading: Boolean,
    time: String,
    think: String?,
    onThink: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.padding(start = 2.dp, top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BearHood(name, avatar, avatarSize, mine = false, loading = loading)
        Column {
            Text(name, fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, color = BearInk, maxLines = 1)
            Text(time, fontSize = 9.sp, lineHeight = 11.sp, color = BearSub, maxLines = 1)
        }
        if (think != null) BearPill(think, onThink) { bearCookie(Offset.Zero, this.size.minDimension) }
    }
}

/** 她那边气泡下面：小爪印 + 已读/送达 + 时间 */
@Composable
fun BearReadMark(read: Boolean, time: String, modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(Modifier.size(10.dp)) { bearPaw(Offset(this.size.width / 2, this.size.height * 0.6f), this.size.minDimension * 0.45f, if (read) BearCaramel else BearLine) }
        Text((if (read) "已读 " else "送达 ") + time, fontSize = 9.sp, lineHeight = 11.sp, color = BearSub, maxLines = 1)
    }
}

/** 工具胶囊：不是小熊就照旧走 MUSI */
@Composable
fun BearOrMusiToolChip(name: String, seconds: String?, running: Boolean, failed: Boolean, onClick: () -> Unit) {
    if (!isBearSkin(LocalChatSkin.current)) {
        MusiToolChip(name, seconds, running, failed, onClick)
        return
    }
    val angle = if (running) {
        val t = rememberInfiniteTransition(label = "bearTool")
        t.animateFloat(0f, 360f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "bearTool").value
    } else 0f
    BearPill(name + (seconds?.let { " · $it" } ?: if (running) " · …" else ""), onClick) {
        rotate(angle) { bearPaw(Offset(this.size.width / 2, this.size.height * 0.58f), this.size.minDimension * 0.42f, if (failed) BearLine else BearSub) }
    }
}

/** 思考面板：不是小熊就照旧是 MUSI 的 CD 播放器 */
@Composable
fun BearOrMusiPanel(spinning: Boolean, content: @Composable () -> Unit) {
    if (!isBearSkin(LocalChatSkin.current)) {
        MusiPlayerPanel(spinning, content)
        return
    }
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = Modifier
            .padding(start = 6.dp, end = 6.dp, bottom = 4.dp)
            .fillMaxWidth()
            .background(BearCream, shape)
            .border(0.9.dp, BearLine, shape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Canvas(Modifier.size(18.dp)) { bearHead(Offset(this.size.width / 2, this.size.height * 0.58f), this.size.minDimension * 0.32f) }
            Text(if (spinning) "小熊在想…" else "小熊想了想", fontSize = 10.sp, color = BearSub)
        }
        Spacer(Modifier.height(4.dp))
        content()
    }
}

@Composable
private fun BearRule() {
    Box(Modifier.padding(vertical = 5.dp).size(width = 110.dp, height = 0.8.dp).background(BearOat))
}

/** 此刻：格纹蝴蝶结小签，点开是奶白小卡 */
@Composable
fun BearTraceStrip(trace: TraceData, modifier: Modifier = Modifier) {
    val bow: DrawScope.() -> Unit = { checkBow(Offset(this.size.width / 2, this.size.height / 2), this.size.minDimension * 0.95f) }
    if (trace.locked) {
        Box(modifier) { BearPill("这一刻留给了自己 🔒", null, bow) }
        return
    }
    var open by remember(trace) { mutableStateOf(false) }
    Column(modifier = modifier) {
        BearPill(
            "气味：" + (trace.scent ?: "此刻") + (if (trace.hasBody) (if (open) "  ▾" else "  ▸") else ""),
            if (trace.hasBody) ({ open = !open }) else null,
            bow,
        )
        if (open && trace.hasBody) {
            val shape = RoundedCornerShape(topStart = 3.dp, topEnd = 12.dp, bottomStart = 12.dp, bottomEnd = 12.dp)
            Column(
                modifier = Modifier
                    .padding(start = 10.dp, top = 4.dp)
                    .widthIn(max = 300.dp)
                    .background(BearMilk, shape)
                    .border(0.9.dp, BearLine, shape)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                trace.moves.forEach { m ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(m.name, fontSize = 12.sp, lineHeight = 19.sp, color = BearInk)
                        Text((if (m.up) "↑" else "↓") + (m.level?.let { " $it" } ?: ""), fontSize = 12.sp, color = BearSub, modifier = Modifier.padding(start = 10.dp))
                    }
                }
                val picks = listOf("想要" to trace.want, "选了" to trace.chose, "忍住" to trace.held).mapNotNull { (k, v) -> v?.let { k to it } }
                if (picks.isNotEmpty()) {
                    if (trace.moves.isNotEmpty()) BearRule()
                    picks.forEach { (label, v) ->
                        Row {
                            Text(label, fontSize = 12.sp, lineHeight = 19.sp, color = BearSub)
                            Text(v, fontSize = 12.sp, lineHeight = 19.sp, color = BearInk, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
                trace.note?.let { note ->
                    if (trace.moves.isNotEmpty() || picks.isNotEmpty()) BearRule()
                    Text(note, fontSize = 12.sp, lineHeight = 19.sp, color = BearInk, fontStyle = FontStyle.Italic)
                }
            }
        }
    }
}

/** 圆圆的字母钮 */
@Composable
fun BearRoundLetter(label: String, size: Float, onClick: (() -> Unit)? = null) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .bearRound()
            .then(if (onClick != null) Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = (size * 0.44f).sp, lineHeight = (size * 0.5f).sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, color = BearSub)
    }
}

/** 旧的饼干钮，留着 */
@Composable
fun BearCookieButton(label: String, size: Float, onClick: (() -> Unit)? = null) = BearRoundLetter(label, size, onClick)

/** 顶栏：奶茶条纹饰带 + 一诺小熊头/蝴蝶结一排；正中间两根绳吊一块熊耳牌子（相框头像 + 名字 + 小字 + 一叠饼干），左右各一颗小圆钮 */
@Composable
fun BearTopBar(
    top: SkinTopBar,
    assistantName: String,
    assistantAvatar: Avatar,
    onMenu: (() -> Unit)?,
    onNewChat: () -> Unit,
    onClickAvatar: () -> Unit,
    mcpText: String,
    onMcp: () -> Unit,
) {
    val ink = skinColor(top.text) ?: BearInk
    val sub = skinColor(top.subText) ?: BearSub
    val board = skinColor(top.capsuleColor) ?: BearMilk
    val stripes = top.fill ?: SkinFill(stripes = listOf("#E9D3B4", "#F6EBDA"), stripeWidth = 6f)
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().skinFill(stripes).windowInsetsPadding(WindowInsets.statusBars).height(10.dp))
        Box(modifier = Modifier.fillMaxWidth().padding(horizontal = top.padX.dp)) {
            Row(Modifier.fillMaxWidth().height(26.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Top) {
                for (k in 0 until 7) {
                    when {
                        k == 3 -> Spacer(Modifier.width(70.dp))
                        k % 2 == 0 -> AsyncImage(model = BEAR_IMG + "head.png", contentDescription = null, modifier = Modifier.size(22.dp))
                        else -> AsyncImage(model = BEAR_IMG + "bow.png", contentDescription = null, modifier = Modifier.padding(top = 2.dp).size(width = 26.dp, height = 17.dp))
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 36.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onMenu != null) BearRoundIcon(top.iconSize, onMenu) {
                    val w = this.size.width
                    for (k in 0..2) {
                        val y = this.size.height * (0.34f + k * 0.16f)
                        drawLine(BearSub, Offset(w * 0.3f, y), Offset(w * 0.7f, y), 1.6.dp.toPx(), cap = StrokeCap.Round)
                    }
                } else Spacer(Modifier.size(top.iconSize.dp))
                Spacer(Modifier.weight(1f))
                BearRoundIcon(top.iconSize, onNewChat) {
                    val c = Offset(this.size.width / 2, this.size.height / 2)
                    val l = this.size.width * 0.2f
                    drawLine(BearSub, Offset(c.x - l, c.y), Offset(c.x + l, c.y), 1.6.dp.toPx(), cap = StrokeCap.Round)
                    drawLine(BearSub, Offset(c.x, c.y - l), Offset(c.x, c.y + l), 1.6.dp.toPx(), cap = StrokeCap.Round)
                }
            }
            Column(modifier = Modifier.align(Alignment.TopCenter), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(width = 120.dp, height = 20.dp)) {
                    Canvas(Modifier.matchParentSize()) {
                        val w = this.size.width
                        val h = this.size.height
                        drawLine(BearLine, Offset(w * 0.5f, 2.dp.toPx()), Offset(w * 0.22f, h), 1.dp.toPx())
                        drawLine(BearLine, Offset(w * 0.5f, 2.dp.toPx()), Offset(w * 0.78f, h), 1.dp.toPx())
                    }
                    AsyncImage(model = BEAR_IMG + "bow.png", contentDescription = null, modifier = Modifier.align(Alignment.TopCenter).size(width = 26.dp, height = 17.dp))
                }
                Box(
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .drawBehind {
                            val r = 18.dp.toPx()
                            val cr = CornerRadius(r)
                            val er = 9.dp.toPx()
                            bearEar(Offset(this.size.width * 0.16f, 2.dp.toPx()), er, BearCaramel, BearCream)
                            bearEar(Offset(this.size.width * 0.84f, 2.dp.toPx()), er, BearCaramel, BearCream)
                            drawRoundRect(BearOatDeep, Offset(0f, 2.5.dp.toPx()), this.size, cr)
                            drawRoundRect(board, cornerRadius = cr)
                            drawRoundRect(BearLine, cornerRadius = cr, style = Stroke(1.dp.toPx()))
                            val i = 3.dp.toPx()
                            drawRoundRect(BearOat, Offset(i, i), Size(this.size.width - 2 * i, this.size.height - 2 * i), CornerRadius(r - i), style = Stroke(0.9.dp.toPx()))
                            drawCircle(BearLine, 1.6.dp.toPx(), Offset(this.size.width * 0.22f, 5.dp.toPx()))
                            drawCircle(BearLine, 1.6.dp.toPx(), Offset(this.size.width * 0.78f, 5.dp.toPx()))
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(start = 8.dp, end = 22.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        BearHood(assistantName, assistantAvatar, top.leftAvatarSize, mine = false, onClick = onClickAvatar)
                        Column {
                            Text(assistantName, fontSize = 15.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 110.dp))
                            Text(
                                top.handle?.let { "$it · $mcpText" } ?: mcpText,
                                fontSize = 9.sp, lineHeight = 11.sp, color = sub, maxLines = 1,
                                modifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onMcp),
                            )
                        }
                    }
                    AsyncImage(
                        model = BEAR_IMG + "cookies.png", contentDescription = null,
                        modifier = Modifier.align(Alignment.TopEnd).offset(x = 14.dp, y = (-10).dp).size(width = 40.dp, height = 21.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
fun BearRoundIcon(size: Float, onClick: () -> Unit, draw: DrawScope.() -> Unit) {
    Canvas(
        Modifier
            .size(size.dp)
            .bearRound()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
    ) { draw() }
}

/** 等回复：小熊头 + 三块轮流跳的小熊饼干 + 「在烤饼干…」 */
@Composable
fun BearTyping(text: String) {
    val t = rememberInfiniteTransition(label = "bearTyping")
    val ph = t.animateFloat(0f, 1f, infiniteRepeatable(tween(1500, easing = LinearEasing)), label = "bearTyping")
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .background(BearMilk.copy(alpha = 0.95f), shape)
            .border(0.9.dp, BearLine, shape)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        AsyncImage(model = BEAR_IMG + "wave.png", contentDescription = null, modifier = Modifier.size(width = 22.dp, height = 36.dp))
        repeat(3) { i ->
            Canvas(
                Modifier.size(20.dp).graphicsLayer {
                    val k = ((ph.value * 3f - i) % 3f + 3f) % 3f
                    translationY = if (k < 1f) -sin(k * PI).toFloat() * 5.dp.toPx() else 0f
                },
            ) { bearCookie(Offset.Zero, this.size.minDimension) }
        }
        Text(text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = BearSub)
    }
}

/** 输入框加号：她的奶油熊兜帽头像 */
@Composable
fun BearPlusButton(name: String, avatar: Avatar, onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(36.dp).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        BearHood(name, avatar, 36f, mine = true, onClick = onClick)
    }
}

/** 发送：焦糖圆钮 + 白爪印；在回复时变成白色小方块（停止） */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BearSendButton(stop: Boolean, dim: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    Canvas(
        Modifier
            .size(32.dp)
            .alpha(if (dim) 0.7f else 1f)
            .combinedClickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onLongClick = onLongClick, onClick = onClick),
    ) {
        val r = this.size.minDimension / 2
        drawCircle(BearOatDeep, r, Offset(r, r + 2.dp.toPx()))
        drawCircle(BearTag, r)
        drawCircle(BearLine, r, style = Stroke(0.9.dp.toPx()))
        if (stop) drawRoundRect(BearMilk, Offset(r * 0.62f, r * 0.62f), Size(r * 0.76f, r * 0.76f), CornerRadius(r * 0.15f))
        else bearPaw(Offset(r, r * 1.12f), r * 0.6f, BearMilk)
    }
}

/** 输入区整块底板：格纹奶油底 + 上沿两只大熊耳 + 双层边 */
fun Modifier.bearInputPanel(): Modifier = this
    .padding(top = 8.dp)
    .drawBehind {
        val r = 22.dp.toPx()
        val cr = CornerRadius(r)
        val er = 9.dp.toPx()
        bearEar(Offset(size.width * 0.2f, 2.dp.toPx()), er, BearCaramel, BearOat)
        bearEar(Offset(size.width * 0.8f, 2.dp.toPx()), er, BearCaramel, BearOat)
        drawRoundRect(BearCream, cornerRadius = cr)
        val clip = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, cr)) }
        clipPath(clip) {
            val step = 14.dp.toPx()
            val band = 7.dp.toPx()
            var x = 0f
            while (x < size.width) { drawRect(BearOat.copy(alpha = 0.32f), Offset(x, 0f), Size(band, size.height)); x += step }
            var y = 0f
            while (y < size.height) { drawRect(BearOat.copy(alpha = 0.32f), Offset(0f, y), Size(size.width, band)); y += step }
        }
        drawRoundRect(BearLine, cornerRadius = cr, style = Stroke(1.dp.toPx()))
        val i = 3.dp.toPx()
        drawRoundRect(BearMilk, Offset(i, i), Size(size.width - 2 * i, size.height - 2 * i), CornerRadius(r - i), style = Stroke(0.9.dp.toPx()))
    }
    .padding(horizontal = 8.dp, vertical = 6.dp)

/** 输入区上排的字小块：药盒 / 语音 / 表情 */
@Composable
fun BearTextChip(text: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = Modifier
            .height(28.dp)
            .background(BearMilk, shape)
            .border(0.9.dp, BearLine, shape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 11.sp, lineHeight = 13.sp, color = BearInk, maxLines = 1)
    }
}

@Composable
fun BearMiniHead() {
    Canvas(Modifier.size(22.dp)) { bearHead(Offset(this.size.width / 2, this.size.height * 0.58f), this.size.minDimension * 0.34f) }
}

@Composable
fun BearCookiePair() {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.size(26.dp)) { bearCookie(Offset.Zero, this.size.minDimension) }
        Canvas(Modifier.size(26.dp)) { bearCookie(Offset.Zero, this.size.minDimension) }
    }
}


/** 输入区上排的小熊头钮：奶白圆脸 + 两只焦糖耳朵，中间细线图标 */
@Composable
fun BearHeadButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(width = 34.dp, height = 32.dp)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .drawBehind {
                val r = 13.dp.toPx()
                val c = Offset(this.size.width / 2, this.size.height / 2 + 2.dp.toPx())
                bearEar(Offset(c.x - r * 0.72f, c.y - r * 0.74f), r * 0.36f, BearCaramel, BearCream)
                bearEar(Offset(c.x + r * 0.72f, c.y - r * 0.74f), r * 0.36f, BearCaramel, BearCream)
                drawCircle(BearMilk, r, c)
                drawCircle(BearLine, r, c, style = Stroke(0.9.dp.toPx()))
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = BearSub, modifier = Modifier.offset(y = 2.dp).size(15.dp))
    }
}

/** 助手楼层：一整张奶白小卡，底下垫一层燕麦 */
fun Modifier.bearFloorCard(): Modifier = this
    .drawBehind {
        val sh = 2.5.dp.toPx()
        val bs = Size(size.width, size.height - sh)
        val cr = CornerRadius(14.dp.toPx())
        drawRoundRect(BearOat, Offset(0f, sh), bs, cr)
        drawRoundRect(BearMilk.copy(alpha = 0.95f), Offset.Zero, bs, cr)
        drawRoundRect(BearLine, Offset.Zero, bs, cr, style = Stroke(0.9.dp.toPx()))
    }
    .padding(start = 8.dp, end = 6.dp, top = 6.dp, bottom = 8.5.dp)

/** 卡片第二行：虚线隔开，牛奶盒小熊 + 用量 */
@Composable
fun BearStatsRow(content: @Composable () -> Unit) {
    Column {
        Canvas(Modifier.fillMaxWidth().padding(vertical = 5.dp).height(1.dp)) {
            drawLine(BearOat, Offset(0f, 0f), Offset(this.size.width, 0f), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(start = 2.dp)) {
            AsyncImage(model = BEAR_IMG + "milk.png", contentDescription = null, modifier = Modifier.size(width = 14.dp, height = 17.dp))
            content()
        }
    }
}
