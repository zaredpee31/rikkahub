package me.rerere.rikkahub.ui.floating

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.rerere.rikkahub.R

// Musi pocket B5. Only the small transparent illustrations are bitmaps.
private val pocketEdge = Color(0xFF939DA4)
private val pocketShape = RoundedCornerShape(15.dp)
private val previewShape = RoundedCornerShape(8.dp)
private val fieldShape = RoundedCornerShape(14.dp)

internal fun Modifier.musiPocketFrame(): Modifier = this
    .dropShadow(pocketShape, Shadow(radius = 6.dp, color = Color(0x3249525B), offset = DpOffset(1.dp, 5.dp)))
    .dropShadow(pocketShape, Shadow(radius = 0.5.dp, color = Color(0xFF98919B), offset = DpOffset(1.dp, 3.dp)))
    .dropShadow(pocketShape, Shadow(radius = 0.5.dp, color = Color(0xFFE0DDE2), offset = DpOffset(1.dp, 2.dp)))
    .clip(pocketShape)
    .background(Brush.verticalGradient(listOf(Color(0xFFFCFBFC), Color(0xFFF5F4F6))))
    .border(1.dp, pocketEdge, pocketShape)

internal fun Modifier.musiPocketPreview(): Modifier = this
    .clip(previewShape)
    .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFFCFCFD))))
    .border(0.8.dp, Color(0xFFBCC1C8), previewShape)

@Composable
internal fun PocketDisc(modifier: Modifier) {
    Image(
        painter = painterResource(R.drawable.musi_float_disc),
        contentDescription = null,
        modifier = modifier.size(32.dp).dropShadow(
            CircleShape, Shadow(radius = 2.dp, color = Color(0x412E2331), offset = DpOffset(0.dp, 1.5.dp)),
        ),
    )
}

// Keep the full hit target independent of the 16–30 dp artwork.
@Composable
private fun PocketAction(
    art: Int,
    label: Int,
    onClick: () -> Unit,
    reply: Boolean = false,
    enabled: Boolean = true,
) {
    val glyph = when (art) {
        R.drawable.musi_float_send -> Modifier.size(30.dp, 20.dp)
        R.drawable.musi_float_stop -> Modifier.size(20.dp)
        else -> Modifier.size(16.dp)
    }
    Box(
        modifier = Modifier.size(if (reply) 44.dp else 40.dp).clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(art), stringResource(label), glyph.alpha(if (enabled) 1f else 0.42f))
    }
}

@Composable
internal fun PocketHeader(
    title: String,
    status: String,
    failed: Boolean,
    onOpen: () -> Unit,
    onCollapse: () -> Unit,
    onDismiss: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
            .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFF5E8EE))))
            .drawBehind {
                val stroke = 0.85.dp.toPx()
                val y = size.height - stroke / 2f
                drawLine(Color(0xFFC3B4BD), Offset(0f, y), Offset(size.width, y), stroke)
            }
            .padding(start = 13.dp, end = 11.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(R.drawable.musi_float_tape), null, Modifier.size(38.dp, 30.dp))
        Column(Modifier.weight(1f).padding(start = 9.dp, end = 4.dp)) {
            Text(
                title, fontSize = 15.5.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                status, fontSize = 11.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (failed) MaterialTheme.colorScheme.error else Color(0xFF786675),
            )
        }
        PocketAction(R.drawable.musi_float_open, R.string.floating_chat_open_conversation, onOpen)
        PocketAction(R.drawable.musi_float_minus, R.string.floating_chat_collapse, onCollapse)
        PocketAction(R.drawable.musi_float_close, R.string.floating_chat_close, onDismiss)
    }
}

@Composable
internal fun PocketReply(
    text: String,
    onTextChange: (String) -> Unit,
    generating: Boolean,
    onSend: () -> Unit,
    onStop: () -> Unit,
) {
    val style = MaterialTheme.typography.bodyMedium.copy(
        fontSize = 14.sp, lineHeight = 19.sp, color = MaterialTheme.colorScheme.onSurface,
    )
    Row(
        Modifier.fillMaxWidth().padding(start = 13.dp, end = 13.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Hit area stays tall. Only the painted capsule is 31dp at normal font scale.
        BasicTextField(
            value = text,
            onValueChange = onTextChange,
            modifier = Modifier.weight(1f).padding(end = 6.dp).heightIn(min = 44.dp),
            textStyle = style,
            maxLines = 4,
            cursorBrush = SolidColor(Color(0xFFB36D8C)),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { onSend() }),
            decorationBox = { editor ->
                Box(Modifier.fillMaxWidth().heightIn(min = 44.dp), contentAlignment = Alignment.CenterStart) {
                    Box(
                        Modifier.fillMaxWidth().heightIn(min = 31.dp)
                            .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFFDF2F6))), fieldShape)
                            .border(0.93.dp, Color(0xFFC2ACB7), fieldShape)
                            .padding(horizontal = 15.dp, vertical = 4.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (text.isEmpty()) {
                            Text(
                                stringResource(if (generating) R.string.floating_chat_reply_queued_placeholder else R.string.floating_chat_reply_placeholder),
                                style = style, color = Color(0xFF786675), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        editor()
                    }
                }
            },
        )
        if (generating) PocketAction(R.drawable.musi_float_stop, R.string.stop, onStop, reply = true)
        PocketAction(R.drawable.musi_float_send, R.string.send, onSend, reply = true, enabled = text.isNotBlank())
    }
}
