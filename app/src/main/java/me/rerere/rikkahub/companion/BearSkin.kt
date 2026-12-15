package me.rerere.rikkahub.companion

import coil3.compose.AsyncImage
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
                bearEar(Offset(r + er * 0.3f, 1.dp.toPx()), er, BearCaramel, Color(0xFFF2C9C4))
                bearEar(Offset(size.width - r - er * 0.3f, 1.dp.toPx()), er, BearCaramel, Color(0xFFF2C9C4))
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
                        while (x < size.width) { if (row%7==4 && (x/g).toInt()%11==3) bearPaw(Offset(x,y),2.6.dp.toPx(),BearOat.copy(alpha=.45f)) else drawCircle(dot, 1.15.dp.toPx(), Offset(x, y)); x += g }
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
                val a = 2.dp.toPx()
                val seam = Path().apply {
                    moveTo(a,a); lineTo(size.width-2*a,a); lineTo(size.width-n-a,size.height/2)
                    lineTo(size.width-2*a,size.height-a); lineTo(a,size.height-a); close()
                }
                drawPath(seam,BearCream.copy(alpha=.65f),style=Stroke(.5.dp.toPx(),pathEffect=PathEffect.dashPathEffect(floatArrayOf(a,a))))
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

/** 头像和名字保持一行，思考便签独占下方，空状态不占高度。 */
@Composable
fun BearAssistantHead(
    name: String,
    avatar: Avatar,
    avatarSize: Float,
    loading: Boolean,
    time: String,
    think: String?,
    expanded: Boolean,
    onThink: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.padding(start = 2.dp, top = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BearHood(name, avatar, avatarSize, mine = false, loading = loading)
            Column {
                Text(name, fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, color = BearInk, maxLines = 1)
                Text(time, fontSize = 9.sp, lineHeight = 11.sp, color = BearSub, maxLines = 1)
            }
        }
        if (think != null) BearThinkingNote(think, expanded, onThink)
    }
}

@Composable
private fun BearThinkingNote(label: String, expanded: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .widthIn(min = 94.dp)
            .heightIn(min = 42.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() }, indication = null,
                onClickLabel = if (expanded) "收起思考" else "展开思考", onClick = onClick,
            )
            .drawBehind {
                val u = 1.dp.toPx()
                val w = size.width
                val y = size.height - 10f*u
                val cr = CornerRadius(3f*u)
                val edge = Color(0xFFC7A58B)
                val stroke = Stroke(.7f*u)
                val paper = Size(w-3f*u,y-6f*u)
                drawRoundRect(BearOatDeep,Offset(u,12f*u),paper,cr)
                drawRoundRect(BearCream,Offset(u,10f*u),paper,cr)
                drawRoundRect(edge,Offset(u,10f*u),paper,cr,style=stroke)
                drawLine(BearOat,Offset(21f*u,13f*u),Offset(w-5f*u,13f*u),.5f*u,
                    pathEffect=PathEffect.dashPathEffect(floatArrayOf(2f*u,2f*u)))
                val roll = Size(w-2f*u,5f*u)
                drawRoundRect(Color(0xFFF2DFC2),Offset(u,y),roll,cr)
                drawRoundRect(edge,Offset(u,y),roll,cr,style=stroke)
                drawCircle(BearCream,2.5f*u,Offset(3.5f*u,y+2.5f*u))
                drawCircle(edge,2.5f*u,Offset(3.5f*u,y+2.5f*u),style=stroke)
                drawCircle(edge,.85f*u,Offset(3.5f*u,y+2.5f*u))
                // 奶油小熊夹住便签左上角
                for (x in listOf(5f,16f)) bearEar(Offset(x*u,8f*u),2.9f*u,BearOatDeep,BearCream)
                val head = Size(16f*u,10.5f*u)
                drawRoundRect(BearOatDeep,Offset(2.5f*u,7f*u),head,cr)
                drawRoundRect(BearLine,Offset(2.5f*u,7f*u),head,cr,style=stroke)
                for (x in listOf(7f,14f)) drawCircle(BearInk,.8f*u,Offset(x*u,12f*u))
                drawOval(BearMilk,Offset(8.3f*u,12.8f*u),Size(4.4f*u,3.6f*u))
                drawCircle(BearInk,.72f*u,Offset(10.5f*u,14f*u))
                val knot = Offset(w-10f*u,y+2.5f*u)
                for (sign in listOf(-1f,1f)) drawLine(BearCheck,knot,knot+Offset(sign*6f*u,5.4f*u),1.6f*u)
                checkBow(knot,16f*u)
                val tip = Offset(w-14f*u,(10f*u+y)/2f)
                val dy = if (expanded) -1.45f*u else 1.45f*u
                for (sign in listOf(-1f,1f)) drawLine(BearSub,tip+Offset(sign*3f*u,-dy),tip+Offset(0f,dy),1f*u,cap=StrokeCap.Round)
            }
            .padding(start = 23.dp, end = 25.dp, top = 15.dp, bottom = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 10.sp, lineHeight = 14.sp, color = BearInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
        drawCircle(BearOatDeep); drawCircle(BearLine,style=Stroke(.6.dp.toPx()))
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

private fun DrawScope.maple(x: Float, y: Float, w: Float, h: Float, r: Float) {
    val cr = CornerRadius(r)
    val face = if (h < 15f) Color(0xFFEAD0A6) else Color(0xFFF9E3BD)
    drawRoundRect(Color(0xFFDEB27D), Offset(x,y+2.6f), Size(w,h), cr)
    drawRoundRect(face, Offset(x,y), Size(w,h), cr)
    drawRoundRect(BearLine, Offset(x,y), Size(w,h), cr, style = Stroke(.85f))
    drawRoundRect(BearCream, Offset(x+2,y+2), Size(w-4,h-4), CornerRadius(r-2), style = Stroke(.65f))
    for (j in 4 until h.toInt()-3 step 3) {
        val a = x + 5 + (j * 13 % 19)
        val z = y + j
        val grain = Path().apply {
            moveTo(a,z); cubicTo(a+11,z-2,a+19,z+2,a+27,z)
            moveTo(x+w-36,z); cubicTo(x+w-25,z+2,x+w-17,z-2,x+w-6,z)
        }
        drawPath(grain, if (j%2==0) Color(0xFFEAC99D) else Color(0xFFFFEFD5), style = Stroke(.4f))
    }
    if (h < 15f) return
    for (u in listOf(x+12,x+w-12)) {
        drawOval(BearCaramel, Offset(u-3,y+h-7), Size(6f,2.5f), style=Stroke(.5f))
        drawCircle(BearSub,2.7f,Offset(u,y+5)); drawCircle(BearOatDeep,2f,Offset(u,y+5))
        drawLine(BearSub,Offset(u,21f),Offset(u,y+5),2.2f)
        for (t in 22 until y.toInt()+5 step 3) drawLine(BearCream,Offset(u-.8f,t.toFloat()),Offset(u+.8f,t+1f),.9f)
        drawCircle(BearSub,1.7f,Offset(u,21f)); drawCircle(BearOat,.75f,Offset(u-.3f,20.5f))
    }
}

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
    val handle = top.handle?.takeUnless { it.isBlank() || it == "Butter Bear" } ?: "Baked for Aoi"
    Box(Modifier.fillMaxWidth().background(BearCream).drawBehind {
        // 与下方遮阳篷共用 20 格条纹，系统栏只铺底，不移动按钮。
        val width = minOf(size.width,460.dp.toPx())
        val left = (size.width-width)/2f
        val h = (size.height-100.dp.toPx()).coerceAtLeast(0f)
        repeat(20) { i ->
            val col = if (i%2==0) BearOat else Color(0xFFFFF3DC)
            drawRect(col,Offset(left+i*width/20f,0f),Size(width/20f+.4f,h+1f))
        }
    }.windowInsetsPadding(WindowInsets.statusBars), contentAlignment = Alignment.TopCenter) {
        BoxWithConstraints(Modifier.widthIn(max=460.dp).fillMaxWidth().height(100.dp)) {
            val unit = maxWidth / 360f
            val k = (maxWidth.value / 360f).coerceIn(.72f,1.1f)
            Canvas(Modifier.fillMaxSize()) {
                val sx = this.size.width/360f
                val sy = this.size.height/100f
                withTransform({ scale(sx,sy,Offset.Zero) }) {
                    maple(4f,13f,352f,11f,4f)
                    repeat(20) { i ->
                        val x = i*18f
                        val col = if (i%2==0) BearOat else Color(0xFFFFF3DC)
                        drawCircle(col,9f,Offset(x+9,9f)); drawRect(col,Offset(x,0f),Size(18.1f,9f))
                        drawArc(BearCaramel,0f,180f,false,Offset(x,0f),Size(18f,18f),style=Stroke(.55f))
                        drawArc(BearMilk,4f,172f,false,Offset(x+2,2f),Size(14f,14f),style=Stroke(.65f,pathEffect=PathEffect.dashPathEffect(floatArrayOf(2f,1.6f))))
                    }
                    maple(6f,40f,74f,34f,8f); maple(100f,43f,160f,46f,11f); maple(280f,40f,74f,34f,8f)
                    for (x in listOf(18f,342f)) checkBow(Offset(x,32f),16f)
                    for (x in listOf(90f,270f)) {
                        drawLine(BearSub,Offset(x,23f),Offset(x,60f),.7f)
                        for (y in listOf(30f,51f)) drawCircle(BearCaramel,1.5f,Offset(x,y))
                    }
                    bearHeart(Offset(90f,65f),8f,BearLine); bearHeart(Offset(90f,64f),6.5f,Color(0xFFF2C9C4))
                    val star = Path().apply {
                        repeat(10) { i ->
                            val theta = i*PI/5-PI/2; val r = if(i%2==0) 7f else 3.6f
                            val x = 270f + kotlin.math.cos(theta).toFloat()*r; val y = 60f + sin(theta).toFloat()*r
                            if(i==0) moveTo(x,y) else lineTo(x,y)
                        }; close()
                    }
                    drawPath(star,BearOatDeep); drawPath(star,BearLine,style=Stroke(.65f))
                    for (x in listOf(43f,317f)) bearPaw(Offset(x,83f),4f,BearCaramel)
                    for (y in listOf(54f,58f,62f)) drawLine(ink,Offset(21f,y),Offset(31f,y),1.35f)
                    drawLine(ink,Offset(291f,58f),Offset(301f,58f),1.35f); drawLine(ink,Offset(296f,53f),Offset(296f,63f),1.35f)
                    drawLine(BearCaramel,Offset(0f,96f),Offset(360f,96f),.6f,pathEffect=PathEffect.dashPathEffect(floatArrayOf(3f,3f)))
                    drawLine(BearOatDeep,Offset(0f,99f),Offset(360f,99f),1f)
                }
            }
            Box(Modifier.offset(unit*100f,14.dp).size(unit*160f,55.dp).clickable(onClickLabel=assistantName,onClick=onClickAvatar),contentAlignment=Alignment.TopCenter) {
                AsyncImage(model=BEAR_IMG+"head.png", contentDescription=null,modifier=Modifier.padding(top=3.dp).size(30.dp))
                Canvas(Modifier.padding(top=24.dp).size(48.dp,12.dp)) {
                    for (x in listOf(7.dp.toPx(),41.dp.toPx())) {
                        val c = Offset(x,6.dp.toPx()); drawCircle(BearCaramel,5.dp.toPx(),c); drawCircle(ink,5.dp.toPx(),c,style=Stroke(.65.dp.toPx()))
                        for (i in -1..1) drawLine(ink,c+Offset(i*2.dp.toPx(),2.dp.toPx()),c+Offset(i*2.dp.toPx(),4.dp.toPx()),.55.dp.toPx())
                    }
                }
                Text("阿辞今天烤了什么？",modifier=Modifier.align(Alignment.BottomCenter),fontSize=(13*k).sp,lineHeight=17.sp,fontWeight=FontWeight.Bold,color=ink,maxLines=1)
            }
            Box(Modifier.offset(unit*100f,69.dp).size(unit*160f,20.dp).clickable(onClick=onMcp),contentAlignment=Alignment.Center) {
                Text("$handle · ${mcpText.replace(":", "")}",fontSize=(8.5f*k).sp,lineHeight=11.sp,color=sub,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
            Box(Modifier.offset(unit*6f,34.dp).size(unit*74f,48.dp).then(if(onMenu!=null) Modifier.clickable(onClick=onMenu) else Modifier).padding(start=unit*14f),contentAlignment=Alignment.Center) {
                Text("后厨",fontSize=(11*k).sp,color=ink,maxLines=1)
            }
            Box(Modifier.offset(unit*280f,34.dp).size(unit*74f,48.dp).clickable(onClick=onNewChat).padding(start=unit*14f),contentAlignment=Alignment.Center) {
                Text("新一炉",fontSize=(11*k).sp,color=ink,maxLines=1)
            }
        }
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

/** 等回复：透明贴纸，饼干轮流跳，热气交错上浮。 */
@Composable
fun BearTyping(text: String) {
    val transition = rememberInfiniteTransition(label = "bearTyping")
    val phase = transition.animateFloat(
        0f, 1f, infiniteRepeatable(tween(1440, easing = LinearEasing)), label = "baking",
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        AsyncImage(
            model = BEAR_IMG + "wave.png",
            contentDescription = null,
            modifier = Modifier.size(31.dp, 49.dp).drawBehind {
                drawOval(Color(0x238F5937), Offset(5.dp.toPx(), size.height - 1.dp.toPx()), Size(21.dp.toPx(), 2.dp.toPx()))
            },
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.size(80.dp, 45.dp)) {
                val u = size.width / 80f
                val t = phase.value
                repeat(3) { i ->
                    val x = (12f + 28f * i) * u
                    val k = (t * 3f + 3f - i) % 3f
                    val lift = if (k < 1f) sin(k * PI).toFloat() else 0f
                    val r = (8.5f - 3f * lift) * u
                    drawOval(
                        Color(0xFF8F5937).copy(alpha = 0.21f - 0.11f * lift),
                        Offset(x - r, 42f * u), Size(2f * r, 2.2f * u),
                    )
                    bearCookie(Offset(x - 10.5f * u, (19f - 5.5f * lift) * u), 21f * u)
                }
                repeat(2) { i ->
                    val p = (t + i * 0.32f) % 1f
                    val x = (33f + 14f * i) * u
                    val y = (12f - 9f * p) * u
                    val steam = Path().apply {
                        moveTo(x, y)
                        cubicTo(x + 4f * u, y - 3f * u, x - 4f * u, y - 6f * u, x, y - 9f * u)
                    }
                    drawPath(
                        steam, Color(0xFFB88863).copy(alpha = 0.6f * sin(p * PI).toFloat()),
                        style = Stroke(width = u, cap = StrokeCap.Round),
                    )
                }
            }
            Text(
                text, fontSize = 10.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold,
                color = Color(0xFF90664B), maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = androidx.compose.material3.LocalTextStyle.current.copy(
                    shadow = androidx.compose.ui.graphics.Shadow(Color(0xFFFFFBED), Offset.Zero, 5f),
                ),
            )
        }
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

/** 输入区整块底板：奶黄格纹橱窗 + 双层边 */
fun Modifier.bearInputPanel(): Modifier = this
    .padding(bottom = 3.dp)
    .drawBehind {
        val r = 14.dp.toPx()
        val cr = CornerRadius(r)
        drawRoundRect(BearOatDeep, Offset(0f,2.5.dp.toPx()),size,cr)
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


fun Modifier.bearShelf(): Modifier = drawBehind {
    val y = 36.dp.toPx()
    val shelf = Size(size.width,6.dp.toPx())
    drawRoundRect(BearOatDeep,Offset(0f,y),shelf,CornerRadius(2.dp.toPx()))
    drawRoundRect(BearLine,Offset(0f,y),shelf,CornerRadius(2.dp.toPx()),style=Stroke(.7.dp.toPx()))
    drawLine(BearCream,Offset(0f,y+2.dp.toPx()),Offset(size.width,y+2.dp.toPx()),.7.dp.toPx())
    for (x in listOf(.07f,.93f)) bearPaw(Offset(size.width*x,y-9.dp.toPx()),4.dp.toPx(),BearCaramel)
}

@Composable
fun BearHeadButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val drop by animateFloatAsState(if (pressed) 2f else 0f,label="cookiePress")
    val label = when(description) { "表情包" -> "表情"; "按住说话" -> "语音"; "切回打字" -> "打字"; else -> description }
    Box(Modifier.size(60.dp,61.dp).clickable(interactionSource=interaction,indication=null,onClickLabel=description,onClick=onClick),contentAlignment=Alignment.TopCenter) {
        Canvas(Modifier.fillMaxSize()) {
            val x = center.x; val y = 35.dp.toPx()
            repeat(20) { i ->
                val a = i*PI/10
                val c = Offset(x+16.dp.toPx()*kotlin.math.cos(a).toFloat(),y+4.dp.toPx()*sin(a).toFloat())
                drawCircle(BearMilk,2.dp.toPx(),c); drawCircle(BearOat,.6.dp.toPx(),c)
            }
            drawOval(BearMilk,Offset(x-16.dp.toPx(),y-4.dp.toPx()),Size(32.dp.toPx(),8.dp.toPx()))
            val c = Offset(x,(21f+drop).dp.toPx()); val r=13.dp.toPx(); val dough=Color(0xFFE9C894)
            when(label) {
                "药盒" -> {
                    bearHeart(c+Offset(0f,1.dp.toPx()),r*1.26f,BearPress); bearHeart(c,r*1.2f,dough); bearHeart(c,r*.95f,Color(0xFFF2C9C4))
                    for (i in -2..2) drawCircle(BearMilk,.85.dp.toPx(),c+Offset(i*2.6.dp.toPx(),(if(i%2==0) -3 else 1).dp.toPx()))
                }
                "表情" -> {
                    bearHead(c,r,dough)
                    for(i in listOf(-1,1)) drawCircle(Color(0xFFEDB4A6),r*.14f,c+Offset(i*r*.63f,r*.22f))
                }
                else -> {
                    drawCircle(BearPress,r,c+Offset(0f,1.4.dp.toPx())); drawCircle(dough,r,c)
                    for (i in 0..5) {
                        val a = i*PI/3; val pt = c+Offset(kotlin.math.cos(a).toFloat()*r*.59f,sin(a).toFloat()*r*.55f)
                        drawCircle(BearInk,if(i%2==0) r*.14f else r*.105f,pt)
                    }
                    drawCircle(BearInk,r*.16f,c)
                }
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).size(33.dp,15.dp).background(BearCream,RoundedCornerShape(3.dp)).border(.7.dp,BearLine,RoundedCornerShape(3.dp)),contentAlignment=Alignment.Center) {
            Canvas(Modifier.align(Alignment.CenterStart).padding(start=3.dp).size(3.dp)) { drawCircle(BearLine,style=Stroke(.6.dp.toPx())) }
            Text(label,modifier=Modifier.padding(start=4.dp),fontSize=8.sp,lineHeight=10.sp,color=BearInk,maxLines=1)
        }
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

/** 独立语音胶囊，不叠加文字气泡的内边距。 */
@Composable
fun BearVoiceBar(seconds: Int, mine: Boolean, playing: Boolean, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    val ink = Color(0xFF895F48)
    val bars = (7 + seconds.coerceIn(0, 60) / 5)
    val rhythm = remember { floatArrayOf(4f, 8f, 13f, 7f, 10f, 16f, 9f, 5f, 7f) }
    val phase = if (playing) {
        rememberInfiniteTransition(label = "bearVoice").animateFloat(
            0f, 1f, infiniteRepeatable(tween(880, easing = LinearEasing)), label = "pawWave",
        )
    } else null
    val duration: @Composable () -> Unit = {
        Text("${seconds}″", color = ink, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1)
    }
    val paw: @Composable () -> Unit = {
        Canvas(Modifier.size(16.dp)) {
            bearPaw(Offset(size.width / 2, size.height * 0.6f), size.minDimension * 0.45f, Color(0xFFBB8D68))
        }
    }
    Row(
        modifier = modifier.padding(vertical = 3.dp).heightIn(min = 36.dp)
            .drawBehind {
                drawRoundRect(BearOatDeep, Offset(0f, 2.dp.toPx()), size, CornerRadius(size.height / 2))
            }
            .background(Color(0xFFFFF8E6), shape).border(1.dp, BearLine, shape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (mine) duration() else paw()
        Canvas(Modifier.size((bars * 4.2f).dp, 18.dp)) {
            val step = size.width / bars
            val t = phase?.value
            repeat(bars) { i ->
                val x = (if (mine) i + 0.5f else bars - i - 0.5f) * step
                val h = if (t == null) rhythm[i % rhythm.size] else 10f + 6f * sin(2 * PI * t + i * 1.4).toFloat()
                val half = (h - 2f).dp.toPx() / 2
                drawLine(
                    if (i * 3 < bars * 2) ink else Color(0xFFC19A79),
                    Offset(x, center.y - half), Offset(x, center.y + half),
                    strokeWidth = 2.1.dp.toPx(), cap = StrokeCap.Round,
                )
            }
        }
        if (mine) paw() else duration()
    }
}
