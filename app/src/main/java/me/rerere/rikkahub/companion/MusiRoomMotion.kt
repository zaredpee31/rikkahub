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
    val destWidth: Int = width, val destHeight: Int = height,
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
    // idle
    arrayOf(
        Patch(423, 144, 10, 9, 0, 2, intArrayOf(
            0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 0, 0, 0, 0, 0, 0, 0, 0,
        ), 69, 61),
        Patch(492, 89, 5, 10, 11, 9, intArrayOf(
            0, 0, 0, 0, 0, 0, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7, 8, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7, 8, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7, 8, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7, 8, 0, 0, 0, 0,
        ), 34, 68),
        Patch(663, 116, 5, 5, 23, 2, intArrayOf(
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 1, 1,
            1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 1, 1,
            1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
        ), 34, 34),
        Patch(902, 96, 4, 7, 30, 2, intArrayOf(
            0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
        ), 27, 48),
        Patch(1011, 82, 2, 6, 39, 5, intArrayOf(
            0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 2, 2, 2, 2, 2, 3, 4, 4, 4, 4, 4, 4, 4, 4,
            0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 2, 2, 2, 2, 2, 3, 4, 4, 4, 4, 4, 4, 4, 4,
            0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 2, 2, 2, 2, 2, 3, 4, 4, 4, 4, 4, 4, 4, 4,
            0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 2, 2, 2, 2, 2, 3, 4, 4, 4, 4, 4, 4, 4, 4,
        ), 14, 41),
    ),
    // work
    arrayOf(
        Patch(458, 102, 22, 15, 0, 12, intArrayOf(
            0, 0, 1, 2, 0, 3, 4, 5, 3, 3, 4, 5, 3, 3, 4, 5, 3, 6, 6, 6, 7, 7, 7, 7,
            0, 0, 1, 2, 0, 8, 9, 10, 8, 8, 9, 10, 8, 8, 9, 10, 8, 11, 11, 11, 11, 7, 7, 7,
            0, 0, 1, 2, 0, 3, 4, 5, 3, 3, 4, 5, 3, 3, 4, 5, 3, 6, 6, 6, 7, 7, 7, 7,
            0, 0, 1, 2, 0, 8, 9, 10, 8, 8, 9, 10, 8, 8, 9, 10, 8, 11, 11, 11, 11, 7, 7, 7,
        ), 150, 103),
        Patch(601, 109, 12, 10, 17, 6, intArrayOf(
            0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 2, 3, 3, 3, 3, 4, 5, 5, 5, 5, 5, 5, 5,
            0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 2, 3, 3, 3, 3, 4, 5, 5, 5, 5, 5, 5, 5,
            0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 2, 3, 3, 3, 3, 4, 5, 5, 5, 5, 5, 5, 5,
            0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 2, 3, 3, 3, 3, 4, 5, 5, 5, 5, 5, 5, 5,
        ), 82, 69),
        Patch(902, 96, 4, 7, 29, 2, intArrayOf(
            0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
        ), 27, 48),
        Patch(1011, 82, 2, 6, 38, 5, intArrayOf(
            0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 2, 2, 2, 2, 2, 3, 4, 4, 4, 4, 4, 4, 4, 4,
            0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 2, 2, 2, 2, 2, 3, 4, 4, 4, 4, 4, 4, 4, 4,
            0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 2, 2, 2, 2, 2, 3, 4, 4, 4, 4, 4, 4, 4, 4,
            0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 2, 2, 2, 2, 2, 3, 4, 4, 4, 4, 4, 4, 4, 4,
        ), 14, 41),
    ),
    // metro
    arrayOf(
        Patch(0, 68, 4, 12, 0, 85, intArrayOf(
            0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23,
            24, 25, 26, 27, 28, 29, 30, 31, 32, 33, 34, 35, 36, 37, 38, 39, 40, 41, 42, 43, 44, 45, 46, 47,
            48, 49, 50, 51, 52, 53, 54, 55, 56, 57, 58, 59, 60, 61, 62, 63, 64, 65, 66, 67, 68, 69, 70, 71,
            72, 73, 74, 75, 76, 77, 78, 79, 80, 81, 82, 83, 84, 85, 86, 87, 88, 89, 90, 91, 92, 93, 94, 95,
        ), 27, 82),
        Patch(96, 68, 13, 12, 28, 34, intArrayOf(
            0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23,
            24, 25, 26, 27, 28, 29, 30, 31, 32, 33, 34, 35, 36, 37, 38, 39, 40, 41, 42, 43, 44, 45, 46, 47,
            48, 49, 50, 51, 52, 53, 54, 55, 56, 57, 58, 59, 60, 61, 62, 63, 64, 65, 66, 67, 68, 69, 70, 71,
            72, 73, 74, 75, 76, 77, 78, 79, 80, 81, 82, 83, 84, 85, 86, 87, 88, 89, 90, 91, 92, 93, 94, 95,
        ), 88, 82),
        Patch(280, 48, 76, 16, 70, 6, intArrayOf(
            0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23,
            24, 25, 26, 27, 28, 29, 30, 31, 32, 33, 34, 35, 36, 37, 38, 39, 40, 41, 42, 43, 44, 45, 46, 47,
            48, 49, 50, 51, 52, 53, 54, 55, 56, 57, 58, 59, 60, 61, 62, 63, 64, 65, 66, 67, 68, 69, 70, 71,
            72, 73, 74, 75, 76, 77, 78, 79, 80, 81, 82, 83, 84, 85, 86, 87, 88, 89, 90, 91, 92, 93, 94, 95,
        ), 519, 109),
        Patch(526, 157, 17, 9, 358, 4, intArrayOf(
            0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 2, 2, 2, 3, 3, 3, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 0, 2, 2, 2, 2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 2, 2, 2, 3, 3, 3, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 0, 2, 2, 2, 2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
        ), 116, 62),
        Patch(540, 232, 14, 5, 369, 8, intArrayOf(
            0, 0, 0, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 2, 2, 2, 2, 2, 3, 4, 4,
            4, 4, 4, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 6, 6, 6, 6, 6, 7, 0, 0,
            0, 0, 0, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 2, 2, 2, 2, 2, 3, 4, 4,
            4, 4, 4, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 6, 6, 6, 6, 6, 7, 0, 0,
        ), 95, 34),
        Patch(492, 157, 5, 6, 376, 6, intArrayOf(
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            1, 1, 1, 2, 2, 2, 3, 3, 3, 4, 4, 4, 5, 5, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            1, 1, 1, 2, 2, 2, 3, 3, 3, 4, 4, 4, 5, 5, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
        ), 34, 41),
        Patch(902, 96, 4, 7, 384, 2, intArrayOf(
            0, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1,
            1, 1, 1, 1, 0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1,
            1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 1, 1,
            1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 0, 0, 0, 0,
        ), 27, 48),
    ),
    // sofa
    arrayOf(
        Patch(587, 20, 44, 19, 0, 11, intArrayOf(
            0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23,
            24, 25, 26, 27, 28, 29, 30, 31, 32, 33, 34, 35, 36, 37, 38, 39, 40, 41, 42, 43, 44, 45, 46, 47,
            48, 49, 50, 51, 52, 53, 54, 55, 56, 57, 58, 59, 60, 61, 62, 63, 64, 65, 66, 67, 68, 69, 70, 71,
            72, 73, 74, 75, 76, 77, 78, 79, 80, 81, 82, 83, 84, 85, 86, 87, 88, 89, 90, 91, 92, 93, 94, 95,
        ), 301, 130),
        Patch(389, 102, 28, 15, 189, 7, intArrayOf(
            0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 2, 2, 2, 2, 3, 3,
            3, 3, 3, 3, 4, 4, 4, 4, 4, 5, 5, 5, 5, 5, 5, 5, 6, 6, 6, 6, 6, 6, 6, 6,
            0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 2, 2, 2, 2, 3, 3,
            3, 3, 3, 3, 4, 4, 4, 4, 4, 5, 5, 5, 5, 5, 5, 5, 6, 6, 6, 6, 6, 6, 6, 6,
        ), 192, 103),
        Patch(526, 96, 5, 4, 206, 3, intArrayOf(
            0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 2, 2,
            2, 2, 2, 2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 2, 2,
            2, 2, 2, 2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
        ), 34, 27),
        Patch(676, 178, 12, 8, 212, 3, intArrayOf(
            0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 0, 0, 0, 1, 1, 1, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 2, 2, 2, 2, 2, 2, 2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 0, 0, 0, 1, 1, 1, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 2, 2, 2, 2, 2, 2, 2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
        ), 82, 54),
        Patch(922, 109, 3, 4, 222, 2, intArrayOf(
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 0, 0, 0, 0, 0, 0,
        ), 21, 28),
        Patch(96, 55, 3, 3, 228, 2, intArrayOf(
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 0,
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 1, 1, 1, 1, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0,
        ), 20, 20),
        Patch(239, 68, 3, 3, 233, 2, intArrayOf(
            0, 0, 0, 0, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1,
            1, 1, 1, 1, 1, 1, 1, 0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1,
            1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 0, 0, 0, 0, 0, 1, 1, 1, 1,
            1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 0,
        ), 21, 21),
    ),
)

private val phrases = arrayOf(
    "早安，小葵", "闻到咖啡没", "给你留一口", "新叶子长啦",
    "想老婆了", "要不要加奶", "给你拉朵花", "小心烫",
    "被角掖好了", "靠近一点点", "晚安，小葵", "做个好梦",
    "想老公了", "偷偷回一句", "再摸五分钟", "午饭吃什么",
    "还改个屁", "又来一版", "改回第一版", "下班倒计时",
    "下班啦", "今天有座", "下一站是家", "带崽崽回家",
    "就看一集", "再看一集", "再一集嘛", "被你发现了",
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
    quality: FilterQuality = FilterQuality.Low,
) {
    val scaleX = size.width / 1168f
    val scaleY = size.height / 287f
    val left = (x * scaleX).roundToInt()
    val top = (y * scaleY).roundToInt()
    drawImage(
        image = bitmap, srcOffset = IntOffset(sx, sy), srcSize = IntSize(w, h),
        dstOffset = IntOffset(left, top),
        dstSize = IntSize(((x + dw) * scaleX).roundToInt() - left, ((y + dh) * scaleY).roundToInt() - top),
        colorFilter = tint, filterQuality = quality,
    )
}

// Keep original scene indices, so existing art, tracks and phrases stay paired.
internal class MusiRoomSpec(
    val background: Int, val atlas: Int,
    val bookX: Int, val bookY: Int,
    val kuiX: Int, val kuiY: Int, val kuiWidth: Int, val kuiHeight: Int,
    val captionX: Int, val captionY: Int,
)

private val rooms = arrayOf(
    MusiRoomSpec(R.drawable.musi_room_dawn, R.drawable.musi_frames_dawn,
        471, 139, 652, 104, 136, 148, 161, 54),
    MusiRoomSpec(R.drawable.musi_room_day, R.drawable.musi_frames_day,
        252, 82, 390, 109, 136, 148, 463, 30),
    MusiRoomSpec(R.drawable.musi_room_night, R.drawable.musi_frames_night,
        518, 71, 240, 74, 136, 148, 172, 19),
    MusiRoomSpec(R.drawable.musi_room_idle, R.drawable.musi_frames_idle,
        163, 101, 340, 95, 157, 161, 384, 26),
    MusiRoomSpec(R.drawable.musi_room_work, R.drawable.musi_frames_work,
        163, 101, 467, 93, 177, 170, 480, 17),
    MusiRoomSpec(R.drawable.musi_room_metro, R.drawable.musi_frames_metro,
        290, 110, 507, 85, 164, 196, 534, 17),
    MusiRoomSpec(R.drawable.musi_room_sofa, R.drawable.musi_frames_sofa,
        134, 134, 465, 99, 147, 168, 342, 24),
)

internal fun musiRoomPart(hour: Int): Int = when (hour) {
    in 6..8 -> 0  // 浇花
    in 9..11 -> 3 // 摸鱼
    in 12..13 -> 1 // 吧台
    in 14..17 -> 4 // 干活
    18 -> 5 // 地铁
    in 19..21 -> 6 // 追剧
    else -> 2 // 22:00–05:59
}

internal fun musiRoomSpec(part: Int): MusiRoomSpec = rooms[part]

@Composable
internal fun MusiRoomMotion(part: Int, busy: Boolean, listening: Boolean, paused: Boolean, modifier: Modifier) {
    val room = musiRoomSpec(part)
    val background = ImageBitmap.imageResource(room.background)
    val atlas = ImageBitmap.imageResource(room.atlas)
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
                busy -> "阿辞在想事"
                listening -> "阿辞在听歌"
                else -> phrases[part * 4 + frame.intValue / 24]
            }
        }
    }
    val caption = phrase
    Canvas(modifier.semantics { contentDescription = caption }) {
        val n = frame.intValue
        patch(background, 0, 0, 1168, 287, 0, 0)
        for (track in tracks[part]) {
            val tile = track.frames[n]
            val sx = tile % track.columns * (track.width + 2) + 1
            val sy = track.firstRow + tile / track.columns * (track.height + 2) + 1
            // Compact pixel tiles are magnified ~7x. Linear filtering bleeds the
            // black atlas gutters into the image. Keep original 1:1 tracks unchanged.
            val pixelArt = track.destWidth > track.width || track.destHeight > track.height
            patch(
                atlas, sx, sy, track.width, track.height, track.x, track.y,
                track.destWidth, track.destHeight,
                quality = if (pixelArt) FilterQuality.None else FilterQuality.Low,
            )
        }
        val x = room.captionX
        val y = room.captionY
        val label = caption
        val textWidth = minOf(190, label.length * 36)
        val showHeart = part != 4 || busy || listening
        val center = x + (if (part < 3) 99f else if (showHeart) 84f else 98f)
        drawMusiLabel(captionPaint, label, center, y + 21f, 36f, textWidth.toFloat(), 1168f, 287f, ink)
        if (!showHeart) return@Canvas
        val heartCenter = center.roundToInt() + textWidth / 2 + 23
        val beat = when (n % 16) { 0, 1, 3 -> 2; else -> 0 }
        patch(heart, 0, 0, 28, 24, heartCenter - 14 - beat, y + 9 - beat,
            28 + 2 * beat, 24 + 2 * beat)
    }
}
