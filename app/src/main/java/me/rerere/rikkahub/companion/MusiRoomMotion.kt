package me.rerere.rikkahub.companion

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import me.rerere.rikkahub.R
import kotlin.math.roundToInt

// 1168 x 287 logical pixels. Only moving patches are stored in the current room's atlas.
private class Patch(
    val x: Int, val y: Int, val width: Int, val height: Int,
    val firstRow: Int, val columns: Int, val frames: IntArray,
)

private val tracks = arrayOf(
    arrayOf(
        Patch(98, 128, 107, 98, 0, 9, intArrayOf(
            0, 1, 2, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 13, 9, 10, 11, 12, 13, 13, 9, 10,
            11, 12, 13, 13, 9, 14, 15, 16, 2, 2, 3, 4, 5, 1, 2, 2, 3, 4, 5, 1, 2, 2, 3, 4,
            5, 1, 2, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 13, 9, 10, 11, 12, 13, 13, 9, 10,
            11, 12, 13, 13, 9, 14, 15, 1, 2, 2, 3, 4, 5, 1, 2, 2, 3, 4, 5, 1, 2, 17, 3, 4,
        )),
        Patch(673, 116, 182, 144, 200, 5, intArrayOf(
            0, 1, 2, 3, 1, 2, 3, 1, 2, 3, 1, 2, 4, 1, 2, 3, 1, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 0, 0, 3, 1, 2, 3, 1, 2, 3, 1, 5, 3, 1, 2, 3, 1, 2,
            3, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 2, 3, 1, 2, 3, 6, 2,
            3, 1, 2, 3, 1, 2, 3, 1, 2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
        )),
    ),
    arrayOf(
        Patch(439, 88, 242, 95, 0, 4, intArrayOf(
            0, 1, 2, 2, 3, 4, 5, 6, 7, 7, 8, 9, 10, 11, 12, 12, 13, 14, 15, 11, 12, 12, 13, 14,
            15, 11, 12, 16, 17, 18, 19, 6, 20, 20, 21, 22, 23, 1, 2, 2, 3, 22, 23, 1, 2, 2, 3, 22,
            23, 1, 2, 2, 3, 4, 5, 6, 24, 7, 8, 9, 10, 11, 12, 12, 13, 14, 15, 11, 12, 12, 13, 14,
            15, 11, 12, 16, 25, 18, 19, 6, 20, 20, 21, 22, 0, 1, 2, 2, 3, 22, 23, 1, 2, 2, 3, 22,
        )),
        Patch(398, 241, 106, 24, 679, 9, intArrayOf(
            0, 1, 1, 1, 1, 1, 1, 1, 0, 2, 2, 2, 2, 2, 2, 2, 0, 1, 1, 1, 1, 1, 1, 1,
            0, 2, 2, 2, 2, 2, 2, 2, 0, 1, 1, 1, 1, 1, 1, 1, 0, 2, 2, 2, 2, 2, 2, 2,
            0, 1, 1, 1, 1, 1, 1, 1, 0, 2, 2, 2, 2, 2, 2, 2, 0, 1, 1, 1, 1, 1, 1, 1,
            0, 2, 2, 2, 2, 2, 2, 2, 0, 1, 1, 1, 1, 1, 1, 1, 0, 2, 2, 2, 2, 2, 2, 2,
        )),
    ),
    arrayOf(
        Patch(90, 156, 125, 31, 0, 8, intArrayOf(
            0, 1, 2, 3, 4, 5, 6, 7, 7, 7, 6, 5, 4, 3, 2, 1, 0, 8, 9, 10, 11, 11, 11, 11,
            11, 11, 11, 11, 11, 10, 9, 8, 0, 1, 2, 3, 4, 5, 6, 7, 7, 7, 6, 5, 4, 3, 2, 1,
            0, 8, 9, 10, 11, 11, 11, 11, 11, 11, 11, 11, 11, 10, 9, 8, 0, 1, 2, 3, 4, 5, 6, 7,
            7, 7, 6, 5, 4, 3, 2, 1, 0, 8, 9, 10, 11, 11, 11, 11, 11, 11, 11, 11, 11, 10, 9, 8,
        )),
        Patch(245, 156, 131, 31, 66, 7, intArrayOf(
            0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 16, 16, 16, 16, 16, 16, 16,
            16, 16, 16, 16, 17, 14, 13, 12, 11, 10, 9, 8, 7, 18, 5, 4, 3, 2, 1, 0, 19, 19, 19, 19,
            0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 16, 16, 16, 16, 16, 16, 16,
            16, 16, 16, 16, 17, 14, 13, 12, 11, 10, 9, 8, 7, 18, 5, 4, 3, 2, 1, 0, 19, 19, 19, 19,
        )),
        Patch(209, 70, 42, 47, 165, 23, intArrayOf(
            0, 0, 0, 0, 1, 1, 1, 1, 1, 0, 0, 0, 0, 0, 0, 0, 2, 2, 2, 2, 2, 0, 0, 0,
            0, 0, 0, 0, 1, 1, 1, 1, 1, 0, 0, 0, 0, 0, 0, 0, 2, 2, 2, 2, 2, 0, 0, 0,
            0, 0, 0, 0, 1, 1, 1, 1, 1, 0, 0, 0, 0, 0, 0, 0, 2, 2, 2, 2, 2, 0, 0, 0,
            0, 0, 0, 0, 1, 1, 1, 1, 1, 0, 0, 0, 0, 0, 0, 0, 2, 2, 2, 2, 2, 0, 0, 0,
        )),
        Patch(351, 84, 44, 65, 214, 22, intArrayOf(
            0, 0, 0, 0, 0, 1, 1, 2, 2, 2, 3, 3, 3, 3, 4, 5, 5, 5, 5, 5, 6, 7, 7, 7,
            0, 0, 0, 0, 0, 1, 1, 2, 2, 2, 3, 3, 3, 3, 4, 5, 5, 5, 5, 5, 6, 7, 7, 7,
            0, 0, 0, 0, 0, 1, 1, 2, 2, 2, 3, 3, 3, 3, 4, 5, 5, 5, 5, 5, 6, 7, 7, 7,
            0, 0, 0, 0, 0, 1, 1, 2, 2, 2, 3, 3, 3, 3, 4, 5, 5, 5, 5, 5, 6, 7, 7, 7,
        )),
        Patch(476, 32, 229, 84, 281, 4, intArrayOf(
            0, 0, 0, 0, 1, 1, 2, 2, 2, 2, 3, 3, 3, 3, 3, 3, 0, 0, 0, 0, 1, 1, 2, 2,
            2, 2, 3, 3, 3, 3, 3, 3, 0, 0, 0, 0, 1, 1, 2, 2, 2, 2, 3, 3, 3, 3, 3, 3,
            0, 0, 0, 0, 1, 1, 2, 2, 2, 2, 3, 3, 3, 3, 3, 3, 0, 0, 0, 0, 1, 1, 2, 2,
            2, 2, 3, 3, 3, 3, 3, 3, 0, 0, 0, 0, 1, 1, 2, 2, 2, 2, 3, 3, 3, 3, 3, 3,
        )),
    ),
)

private val phrases = arrayOf(
    "早安，小葵", "闻到咖啡没", "给你留一口", "新叶子长啦",
    "想老婆了", "要不要加奶", "给你拉朵花", "小心烫",
    "被角掖好了", "靠近一点点", "晚安，小葵", "做个好梦",
    "阿辞在想事", "阿辞在听歌",
)
// Scene labels share the phone's default typeface. Size them in artwork coordinates
// so that the longest caption stays inside its speech balloon on all screen widths.
internal fun DrawScope.drawMusiLabel(
    paint: android.graphics.Paint, text: String, cx: Float, cy: Float,
    em: Float, maxWidth: Float, artWidth: Float, artHeight: Float, ink: Int,
) {
    if (size.width <= 0f || size.height <= 0f) return
    val sx = size.width / artWidth
    val sy = size.height / artHeight
    paint.typeface = android.graphics.Typeface.DEFAULT
    paint.textAlign = android.graphics.Paint.Align.CENTER
    paint.color = ink
    paint.textSize = em * sy
    val width = paint.measureText(text)
    if (width > maxWidth * sx) paint.textSize *= maxWidth * sx / width
    val baseline = cy * sy - (paint.ascent() + paint.descent()) / 2f
    drawContext.canvas.nativeCanvas.drawText(text, cx * sx, baseline, paint)
}

private fun DrawScope.patch(
    bitmap: ImageBitmap, sx: Int, sy: Int, w: Int, h: Int,
    x: Int, y: Int, dw: Int = w, dh: Int = h, tint: ColorFilter? = null,
) {
    val scaleX = size.width / 1168f
    val scaleY = size.height / 287f
    val left = (x * scaleX).roundToInt()
    val top = (y * scaleY).roundToInt()
    drawImage(
        image = bitmap, srcOffset = IntOffset(sx, sy), srcSize = IntSize(w, h),
        dstOffset = IntOffset(left, top),
        dstSize = IntSize(((x + dw) * scaleX).roundToInt() - left, ((y + dh) * scaleY).roundToInt() - top),
        colorFilter = tint, filterQuality = FilterQuality.Low,
    )
}

@Composable
internal fun MusiRoomMotion(part: Int, busy: Boolean, listening: Boolean, paused: Boolean, modifier: Modifier) {
    val background = ImageBitmap.imageResource(when (part) {
        0 -> R.drawable.musi_room_dawn
        1 -> R.drawable.musi_room_day
        else -> R.drawable.musi_room_night
    })
    val atlas = ImageBitmap.imageResource(when (part) {
        0 -> R.drawable.musi_frames_dawn
        1 -> R.drawable.musi_frames_day
        else -> R.drawable.musi_frames_night
    })
    val captionPaint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
    val heart = ImageBitmap.imageResource(R.drawable.musi_mood_heart)
    val ink = if (part == 1) 0xFFFFFBFF.toInt() else 0xFF534D60.toInt()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val frame = remember(part) { mutableIntStateOf(0) }
    LaunchedEffect(lifecycle, part, paused) {
        if (paused) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (isActive) {
                delay(130L)
                frame.intValue = (frame.intValue + 1) % 96
            }
        }
    }
    val phrase by remember(part, busy, listening) {
        derivedStateOf {
            when {
                busy -> 12
                listening -> 13
                else -> part * 4 + frame.intValue / 24
            }
        }
    }
    val caption = phrase
    Canvas(modifier.semantics { contentDescription = phrases[caption] }) {
        val n = frame.intValue
        patch(background, 0, 0, 1168, 287, 0, 0)
        for (track in tracks[part]) {
            val tile = track.frames[n]
            val sx = tile % track.columns * (track.width + 2) + 1
            val sy = track.firstRow + tile / track.columns * (track.height + 2) + 1
            patch(atlas, sx, sy, track.width, track.height, track.x, track.y)
        }
        val x = when (part) { 0 -> 161; 1 -> 463; else -> 172 }
        val y = when (part) { 0 -> 54; 1 -> 30; else -> 19 }
        val label = phrases[caption]
        val textWidth = minOf(190, label.length * 36)
        val center = x + 99f
        drawMusiLabel(captionPaint, label, center, y + 21f, 36f, textWidth.toFloat(), 1168f, 287f, ink)
        val heartCenter = center.roundToInt() + textWidth / 2 + 23
        val beat = when (n % 16) { 0, 1, 3 -> 2; else -> 0 }
        patch(heart, 0, 0, 28, 24, heartCenter - 14 - beat, y + 9 - beat,
            28 + 2 * beat, 24 + 2 * beat)
    }
}
