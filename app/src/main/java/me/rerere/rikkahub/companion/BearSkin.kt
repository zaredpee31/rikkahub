package me.rerere.rikkahub.companion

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
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.remember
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

val BearCream = Color(0xFFFFF8E7)
val BearMilk = Color(0xFFFFFEFA)
val BearOat = Color(0xFFF1D9B5)
val BearOatDeep = Color(0xFFEBD0A8)
val BearCaramel = Color(0xFFD9B99B)
val BearLine = Color(0xFFC9A889)
val BearInk = Color(0xFF5D4037)
val BearSub = Color(0xFFBC9678)
private val BearCheck = Color(0xFF9C7B66)
private val BearPress = Color(0xFFC9A27E)

private fun DrawScope.bearEar(c: Offset, r: Float, fill: Color, inner: Color) {
    drawCircle(fill, r, c)
    drawCircle(BearLine, r, c, style = Stroke(0.8.dp.toPx()))
    drawCircle(inner, r * 0.52f, c)
}

/** 轻松熊式小熊头：豆豆眼、白口鼻、哑光平涂 */
fun DrawScope.bearHead(c: Offset, r: Float, face: Color = BearOatDeep) {
    val er = r * 0.36f
    bearEar(Offset(c.x - r * 0.7f, c.y - r * 0.68f), er, face, BearCream)
    bearEar(Offset(c.x + r * 0.7f, c.y - r * 0.68f), er, face, BearCream)
    drawCircle(face, r, c)
    drawCircle(BearLine, r, c, style = Stroke(0.8.dp.toPx()))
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

/** 气泡：奶白/燕麦底 + 淡咖细线 + 里面一圈虚线；她那边上沿冒两只熊耳，我这边左上趴小熊头、右下小爪印 */
fun Modifier.bearBubble(mine: Boolean, fill: Color, radius: Dp): Modifier = this.drawWithContent {
    val r = radius.toPx()
    if (mine) {
        val er = 7.dp.toPx()
        bearEar(Offset(size.width - r - er * 0.4f, er * 0.3f), er, BearOatDeep, BearCream)
        bearEar(Offset(size.width - r - er * 3.2f, er * 0.3f), er, BearOatDeep, BearCream)
    }
    drawRoundRect(fill, cornerRadius = CornerRadius(r))
    drawRoundRect(BearLine, cornerRadius = CornerRadius(r), style = Stroke(0.9.dp.toPx()))
    val i = 3.dp.toPx()
    drawRoundRect(
        if (mine) BearMilk else BearOat,
        topLeft = Offset(i, i),
        size = Size(size.width - 2 * i, size.height - 2 * i),
        cornerRadius = CornerRadius((r - i).coerceAtLeast(2f)),
        style = Stroke(0.9.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
    )
    drawContent()
    if (!mine) {
        bearHead(Offset(6.dp.toPx(), (-1).dp.toPx()), 7.dp.toPx())
        bearPaw(Offset(size.width - 11.dp.toPx(), size.height - 6.dp.toPx()), 6.dp.toPx(), BearCaramel.copy(alpha = 0.75f))
    }
}

/** 楼层条：奶白卡片，下面垫一层燕麦，里面一圈虚线 */
fun Modifier.bearStacked(mine: Boolean): Modifier = this.drawBehind {
    val cr = CornerRadius(minOf(size.height / 2, 16.dp.toPx()))
    drawRoundRect(BearOat, Offset(0f, 2.5.dp.toPx()), size, cr)
    drawRoundRect(if (mine) BearCream else BearMilk, Offset.Zero, size, cr)
    drawRoundRect(BearLine, Offset.Zero, size, cr, style = Stroke(0.9.dp.toPx()))
    val i = 2.5.dp.toPx()
    drawRoundRect(
        BearOat, Offset(i, i), Size(size.width - 2 * i, size.height - 2 * i), CornerRadius((cr.x - i).coerceAtLeast(2f)),
        style = Stroke(0.8.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
    )
}

/** 楼层号：一块小熊饼干 + 号码 */
@Composable
fun BearChip(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(18.dp)) { bearCookie(Offset.Zero, size.minDimension) }
        Spacer(Modifier.width(3.dp))
        Text(text, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = BearSub, maxLines = 1)
    }
}

/** 饼干钮：压花饼干底 + 一个字 */
@Composable
fun BearCookieButton(label: String, size: Float, onClick: (() -> Unit)? = null) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .then(if (onClick != null) Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick) else Modifier)
            .drawBehind {
                val s = this.size.minDimension
                val cr = CornerRadius(s * 0.28f)
                drawRoundRect(BearOatDeep, cornerRadius = cr)
                drawRoundRect(BearLine, cornerRadius = cr, style = Stroke(0.8.dp.toPx()))
                val d = s * 0.17f
                listOf(Offset(d, d), Offset(s - d, d), Offset(d, s - d), Offset(s - d, s - d)).forEach { drawCircle(BearPress, s * 0.035f, it) }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = (size * 0.42f).sp, lineHeight = (size * 0.46f).sp, fontWeight = FontWeight.Bold, color = BearInk)
    }
}

/** 顶栏：奶茶条纹底（JSON 的 fill），奶白胶囊冒两只熊耳、顶上格纹蝴蝶结；抽屉 / 我的兜帽头像 + 名字 / B E A R 四块饼干钮 */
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
    val capsule = skinColor(top.capsuleColor) ?: BearMilk
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(top.fill?.let { Modifier.skinFill(it) } ?: Modifier)
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = top.padX.dp)
            .padding(top = 12.dp, bottom = 8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(top.capsuleHeight.coerceAtLeast(44f).dp)
                .drawBehind {
                    val h = size.height
                    val er = 8.dp.toPx()
                    bearEar(Offset(h * 0.9f, 2.dp.toPx()), er, BearOatDeep, BearCream)
                    bearEar(Offset(size.width - h * 0.9f, 2.dp.toPx()), er, BearOatDeep, BearCream)
                    drawRoundRect(capsule, cornerRadius = CornerRadius(h / 2))
                    drawRoundRect(BearLine, cornerRadius = CornerRadius(h / 2), style = Stroke(0.9.dp.toPx()))
                    val i = 3.dp.toPx()
                    drawRoundRect(
                        BearOat, Offset(i, i), Size(size.width - 2 * i, h - 2 * i), CornerRadius(h / 2 - i),
                        style = Stroke(0.8.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
                    )
                }
                .drawWithContent {
                    drawContent()
                    checkBow(Offset(size.width / 2, 1.dp.toPx()), 22.dp.toPx())
                }
                .padding(horizontal = 9.dp),
        ) {
            Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (onMenu != null) BearCookieButton("≡", top.iconSize, onMenu)
                BearHood(assistantName, assistantAvatar, top.leftAvatarSize, mine = false, onClick = onClickAvatar)
                Column(modifier = Modifier.weight(1f)) {
                    Text(assistantName, fontSize = 14.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        top.handle?.let { "$it · $mcpText" } ?: mcpText,
                        fontSize = 9.sp, lineHeight = 11.sp, color = sub, maxLines = 1,
                        modifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onMcp),
                    )
                }
                val letters = (top.buttons ?: "BEAR").padEnd(4).take(4).map { it.toString() }
                BearCookieButton(letters[0], top.iconSize, onMcp)
                BearCookieButton(letters[1], top.iconSize, onNewChat)
                BearCookieButton(letters[2], top.iconSize)
                BearCookieButton(letters[3], top.iconSize, onClickAvatar)
            }
        }
    }
}

/** 等回复：小熊头 + 三块轮流跳的小熊饼干 + 「在烤饼干…」 */
@Composable
fun BearTyping(text: String) {
    val t = rememberInfiniteTransition(label = "bearTyping")
    val ph = t.animateFloat(0f, 1f, infiniteRepeatable(tween(1500, easing = LinearEasing)), label = "bearTyping")
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .background(BearMilk.copy(alpha = 0.94f), shape)
            .border(0.9.dp, BearLine, shape)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Canvas(Modifier.size(26.dp)) { bearHead(Offset(size.width / 2, size.height / 2 + 2.dp.toPx()), size.minDimension * 0.36f) }
        repeat(3) { i ->
            Canvas(
                Modifier.size(20.dp).graphicsLayer {
                    val k = ((ph.value * 3f - i) % 3f + 3f) % 3f
                    translationY = if (k < 1f) -sin(k * PI).toFloat() * 5.dp.toPx() else 0f
                },
            ) { bearCookie(Offset.Zero, size.minDimension) }
        }
        Text(text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = BearSub)
    }
}

/** 输入框加号：她的奶油熊兜帽头像 */
@Composable
fun BearPlusButton(name: String, avatar: Avatar, onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(40.dp).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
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
            .size(36.dp)
            .alpha(if (dim) 0.6f else 1f)
            .combinedClickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onLongClick = onLongClick, onClick = onClick),
    ) {
        val r = size.minDimension / 2
        drawCircle(BearCaramel, r)
        drawCircle(BearLine, r, style = Stroke(0.9.dp.toPx()))
        if (stop) drawRoundRect(BearMilk, Offset(r * 0.62f, r * 0.62f), Size(r * 0.76f, r * 0.76f), CornerRadius(r * 0.15f))
        else bearPaw(Offset(r, r * 1.12f), r * 0.6f, BearMilk)
    }
}
