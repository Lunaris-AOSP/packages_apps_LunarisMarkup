/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lunaris.markup.model

import android.graphics.BlendMode
import android.graphics.BlendModeColorFilter
import android.graphics.Path
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

enum class Brush {
    Pen,
    Highlighter,
    Mosaic,
    Blur,
    Eraser,
}

enum class LabelFont(val typeface: Typeface) {
    Modern(Typeface.create("sans-serif", Typeface.BOLD)),
    Classic(Typeface.create("serif", Typeface.BOLD)),
    Mono(Typeface.create("monospace", Typeface.BOLD)),
    Script(Typeface.create("cursive", Typeface.BOLD)),
}

enum class ShapeKind {
    Arrow,
    Line,
    Rectangle,
    Ellipse,
}

sealed interface Element {
    fun isTouchedBy(x: Float, y: Float, radius: Float): Boolean
}

class Stroke(
    val brush: Brush,
    val color: Int,
    val width: Float,
    val path: Path,
    private val points: FloatArray,
) : Element {

    override fun isTouchedBy(x: Float, y: Float, radius: Float): Boolean {
        val reach = radius + width / 2f
        if (points.size == 2) return hypot(points[0] - x, points[1] - y) <= reach
        for (i in 0 until points.size - 2 step 2) {
            val distance =
                segmentDistance(x, y, points[i], points[i + 1], points[i + 2], points[i + 3])
            if (distance <= reach) return true
        }
        return false
    }

    fun covers(element: Element): Boolean {
        val radius = width / 2f
        val step = radius.coerceAtLeast(1f)
        if (element.isTouchedBy(points[0], points[1], radius)) return true
        for (i in 2 until points.size step 2) {
            val startX = points[i - 2]
            val startY = points[i - 1]
            val dx = points[i] - startX
            val dy = points[i + 1] - startY
            val count = ceil(hypot(dx, dy) / step).toInt().coerceAtLeast(1)
            for (j in 1..count) {
                val t = j / count.toFloat()
                if (element.isTouchedBy(startX + dx * t, startY + dy * t, radius)) return true
            }
        }
        return false
    }
}

class StrokeBuilder(
    val brush: Brush,
    private val color: Int,
    private val width: Float,
    startX: Float,
    startY: Float,
) {
    private val path = Path().apply { moveTo(startX, startY) }
    private var points = FloatArray(INITIAL_CAPACITY)
    private var size = 0

    init {
        append(startX, startY)
    }

    fun add(x: Float, y: Float) {
        val lastX = points[size - 2]
        val lastY = points[size - 1]
        if (lastX == x && lastY == y) return
        path.quadTo(lastX, lastY, (lastX + x) / 2f, (lastY + y) / 2f)
        append(x, y)
    }

    fun build(): Stroke {
        val complete = Path(path).apply { lineTo(points[size - 2], points[size - 1]) }
        return Stroke(brush, color, width, complete, points.copyOf(size))
    }

    private fun append(x: Float, y: Float) {
        if (size + 2 > points.size) points = points.copyOf(points.size * 2)
        points[size++] = x
        points[size++] = y
    }

    private companion object {
        const val INITIAL_CAPACITY = 256
    }
}

class HiddenText(
    val brush: Brush,
    color: Int,
    val height: Float,
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float,
) : Element {

    val tint = BlendModeColorFilter(color, BlendMode.MODULATE)

    override fun isTouchedBy(x: Float, y: Float, radius: Float): Boolean =
        segmentDistance(x, y, startX, startY, endX, endY) <= radius + height / 2f
}

class Shape(
    val kind: ShapeKind,
    val color: Int,
    val width: Float,
    private val startX: Float,
    private val startY: Float,
    private val endX: Float,
    private val endY: Float,
) : Element {

    private val length = hypot(endX - startX, endY - startY)

    private val outlines: List<FloatArray> by lazy {
        when (kind) {
            ShapeKind.Line -> listOf(shaft())
            ShapeKind.Arrow -> listOf(shaft(), arrowHead())
            ShapeKind.Rectangle ->
                listOf(
                    floatArrayOf(
                        startX, startY, endX, startY, endX, endY, startX, endY, startX, startY,
                    )
                )
            ShapeKind.Ellipse -> listOf(ellipse())
        }
    }

    val path: Path by lazy {
        Path().apply {
            outlines.forEach { points ->
                moveTo(points[0], points[1])
                for (i in 2 until points.size step 2) lineTo(points[i], points[i + 1])
                if (kind == ShapeKind.Rectangle || kind == ShapeKind.Ellipse) close()
            }
        }
    }

    override fun isTouchedBy(x: Float, y: Float, radius: Float): Boolean =
        outlines.any { points ->
            (0 until points.size - 2 step 2).any { i ->
                segmentDistance(x, y, points[i], points[i + 1], points[i + 2], points[i + 3]) <=
                    radius + width / 2f
            }
        }

    private fun shaft() = floatArrayOf(startX, startY, endX, endY)

    private fun arrowHead(): FloatArray {
        val direction = atan2(endY - startY, endX - startX)
        val size = minOf(width * ARROW_HEAD_IN_WIDTHS, length)
        val left = direction + PI.toFloat() - ARROW_HEAD_ANGLE
        val right = direction + PI.toFloat() + ARROW_HEAD_ANGLE
        return floatArrayOf(
            endX + size * cos(left),
            endY + size * sin(left),
            endX,
            endY,
            endX + size * cos(right),
            endY + size * sin(right),
        )
    }

    private fun ellipse(): FloatArray {
        val centerX = (startX + endX) / 2f
        val centerY = (startY + endY) / 2f
        return FloatArray((ELLIPSE_SEGMENTS + 1) * 2) { i ->
            val angle = 2f * PI.toFloat() * (i / 2) / ELLIPSE_SEGMENTS
            if (i % 2 == 0) centerX + (endX - centerX) * cos(angle)
            else centerY + (endY - centerY) * sin(angle)
        }
    }

    private companion object {
        const val ARROW_HEAD_IN_WIDTHS = 4.5f
        const val ARROW_HEAD_ANGLE = 0.6f
        const val ELLIPSE_SEGMENTS = 120
    }
}

data class Label(
    val id: Long,
    val text: String,
    val x: Float,
    val y: Float,
    val size: Float,
    val rotation: Float,
    val color: Int,
    val font: LabelFont,
) : Element {

    val layout: Layout by lazy {
        val paint =
            TextPaint(TextPaint.ANTI_ALIAS_FLAG).also {
                it.textSize = size
                it.color = color
                it.typeface = font.typeface
            }
        val width = minOf(Layout.getDesiredWidth(text, paint), size * WRAP_WIDTH_IN_EMS)
        StaticLayout.Builder.obtain(text, 0, text.length, paint, ceil(width).toInt().coerceAtLeast(1))
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setIncludePad(false)
            .build()
    }

    override fun isTouchedBy(x: Float, y: Float, radius: Float): Boolean {
        val angle = Math.toRadians(-rotation.toDouble())
        val dx = x - this.x
        val dy = y - this.y
        val localX = dx * cos(angle) - dy * sin(angle)
        val localY = dx * sin(angle) + dy * cos(angle)
        return abs(localX) <= layout.width / 2f + radius && abs(localY) <= layout.height / 2f + radius
    }

    private companion object {
        const val WRAP_WIDTH_IN_EMS = 12f
    }
}

private fun segmentDistance(
    x: Float,
    y: Float,
    startX: Float,
    startY: Float,
    endX: Float,
    endY: Float,
): Float {
    val dx = endX - startX
    val dy = endY - startY
    val lengthSquared = dx * dx + dy * dy
    val t =
        if (lengthSquared == 0f) 0f
        else (((x - startX) * dx + (y - startY) * dy) / lengthSquared).coerceIn(0f, 1f)
    return hypot(x - (startX + t * dx), y - (startY + t * dy))
}
