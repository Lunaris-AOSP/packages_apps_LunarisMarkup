/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lunaris.markup.model

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.math.abs

enum class CropRatio(val value: Float?) {
    Free(null),
    Square(1f),
    Portrait4x3(3f / 4f),
    Landscape4x3(4f / 3f),
    Portrait16x9(9f / 16f),
    Landscape16x9(16f / 9f),
}

data class CropEdges(
    val left: Boolean = false,
    val top: Boolean = false,
    val right: Boolean = false,
    val bottom: Boolean = false,
) {
    val isMove: Boolean
        get() = !left && !top && !right && !bottom
}

fun grabCropEdges(frame: Rect, touch: Offset, reach: Float): CropEdges? {
    val near = frame.inflate(reach)
    if (!near.contains(touch)) return null
    val toLeft = abs(touch.x - frame.left)
    val toRight = abs(touch.x - frame.right)
    val toTop = abs(touch.y - frame.top)
    val toBottom = abs(touch.y - frame.bottom)
    return CropEdges(
        left = toLeft <= reach && toLeft <= toRight,
        top = toTop <= reach && toTop <= toBottom,
        right = toRight <= reach && toRight < toLeft,
        bottom = toBottom <= reach && toBottom < toTop,
    )
}

fun dragCrop(
    start: Rect,
    edges: CropEdges,
    drag: Offset,
    bounds: Rect,
    minSize: Float,
    ratio: Float?,
): Rect =
    when {
        edges.isMove -> {
            val dx = clamp(drag.x, bounds.left - start.left, bounds.right - start.right)
            val dy = clamp(drag.y, bounds.top - start.top, bounds.bottom - start.bottom)
            start.translate(dx, dy)
        }
        ratio == null ->
            Rect(
                left =
                    if (edges.left) clamp(start.left + drag.x, bounds.left, start.right - minSize)
                    else start.left,
                top =
                    if (edges.top) clamp(start.top + drag.y, bounds.top, start.bottom - minSize)
                    else start.top,
                right =
                    if (edges.right) clamp(start.right + drag.x, start.left + minSize, bounds.right)
                    else start.right,
                bottom =
                    if (edges.bottom) clamp(start.bottom + drag.y, start.top + minSize, bounds.bottom)
                    else start.bottom,
            )
        else -> dragCropLocked(start, edges, drag, bounds, minSize, ratio)
    }

fun centeredCrop(bounds: Rect, ratio: Float): Rect {
    val width = minOf(bounds.width, bounds.height * ratio)
    val size = Size(width, width / ratio)
    return Rect(
        Offset(bounds.center.x - size.width / 2f, bounds.center.y - size.height / 2f),
        size,
    )
}

private fun dragCropLocked(
    start: Rect,
    edges: CropEdges,
    drag: Offset,
    bounds: Rect,
    minSize: Float,
    ratio: Float,
): Rect {
    val horizontal = edges.left || edges.right
    val vertical = edges.top || edges.bottom
    val wantedWidth = start.width + if (edges.left) -drag.x else drag.x
    val wantedHeight = start.height + if (edges.top) -drag.y else drag.y
    val center = start.center

    val roomX =
        when {
            edges.left -> start.right - bounds.left
            edges.right -> bounds.right - start.left
            else -> 2f * minOf(center.x - bounds.left, bounds.right - center.x)
        }
    val roomY =
        when {
            edges.top -> start.bottom - bounds.top
            edges.bottom -> bounds.bottom - start.top
            else -> 2f * minOf(center.y - bounds.top, bounds.bottom - center.y)
        }

    val wanted =
        when {
            horizontal && vertical -> maxOf(wantedWidth, wantedHeight * ratio)
            horizontal -> wantedWidth
            else -> wantedHeight * ratio
        }
    val width = clamp(wanted, maxOf(minSize, minSize * ratio), minOf(roomX, roomY * ratio))
    val height = width / ratio

    val left =
        when {
            edges.left -> start.right - width
            edges.right -> start.left
            else -> center.x - width / 2f
        }
    val top =
        when {
            edges.top -> start.bottom - height
            edges.bottom -> start.top
            else -> center.y - height / 2f
        }
    return Rect(left, top, left + width, top + height)
}

private fun clamp(value: Float, low: Float, high: Float): Float =
    if (low > high) high else value.coerceIn(low, high)
