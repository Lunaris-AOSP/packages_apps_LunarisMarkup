/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lunaris.markup.text

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

class TextBox(val center: Offset, val width: Float, val height: Float, val angle: Float) {

    private val direction = Offset(cos(angle), sin(angle))

    fun pointAt(fraction: Float): Offset = center + direction * (width * (fraction - 0.5f))

    fun slice(from: Float, to: Float): TextBox =
        TextBox(pointAt((from + to) / 2f), width * (to - from), height, angle)

    fun grown(by: Float): TextBox = TextBox(center, width + 2f * by, height + 2f * by, angle)

    fun scaled(by: Float): TextBox = TextBox(center * by, width * by, height * by, angle)
}

internal fun enclosingBox(points: List<Offset>): TextBox {
    val hull = convexHull(points)
    var best: TextBox? = null
    for (i in hull.indices) {
        val edge = hull[(i + 1) % hull.size] - hull[i]
        val length = hypot(edge.x, edge.y)
        if (length == 0f) continue
        var along = edge / length
        repeat(3) { if (along.x < abs(along.y)) along = Offset(-along.y, along.x) }
        val box = boxAlong(hull, along)
        if (best == null || box.width * box.height < best.width * best.height) best = box
    }
    return best ?: TextBox(hull.first(), 0f, 0f, 0f)
}

private fun boxAlong(hull: List<Offset>, along: Offset): TextBox {
    val across = Offset(-along.y, along.x)
    var left = Float.MAX_VALUE
    var right = -Float.MAX_VALUE
    var top = Float.MAX_VALUE
    var bottom = -Float.MAX_VALUE
    for (point in hull) {
        val x = point.x * along.x + point.y * along.y
        val y = point.x * across.x + point.y * across.y
        left = minOf(left, x)
        right = maxOf(right, x)
        top = minOf(top, y)
        bottom = maxOf(bottom, y)
    }
    val center = along * ((left + right) / 2f) + across * ((top + bottom) / 2f)
    return TextBox(center, right - left, bottom - top, atan2(along.y, along.x))
}

private fun convexHull(points: List<Offset>): List<Offset> {
    val sorted = points.sortedWith(compareBy({ it.x }, { it.y }))
    if (sorted.size < 3) return sorted
    fun chain(ordered: List<Offset>): List<Offset> {
        val chain = ArrayList<Offset>()
        for (point in ordered) {
            while (chain.size >= 2 && cross(chain[chain.size - 2], chain.last(), point) <= 0f) {
                chain.removeAt(chain.lastIndex)
            }
            chain += point
        }
        chain.removeAt(chain.lastIndex)
        return chain
    }
    return chain(sorted) + chain(sorted.asReversed())
}

private fun cross(origin: Offset, a: Offset, b: Offset): Float =
    (a.x - origin.x) * (b.y - origin.y) - (a.y - origin.y) * (b.x - origin.x)
