/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lunaris.markup.text

import androidx.compose.ui.geometry.Offset
import java.nio.FloatBuffer
import kotlin.math.roundToInt

internal class TextMap(private val width: Int, private val height: Int) {

    private val scores = ByteArray(width * height)

    fun add(tile: FloatBuffer, left: Int, top: Int, size: Int) {
        for (y in 0 until minOf(size, height - top)) {
            for (x in 0 until minOf(size, width - left)) {
                val score = (tile.get(y * size + x) * SCALE).roundToInt()
                val index = (top + y) * width + left + x
                if (score > scoreAt(index)) scores[index] = score.toByte()
            }
        }
    }

    fun boxes(): List<TextBox> {
        val boxes = ArrayList<TextBox>()
        val stack = IntStack()
        for (start in scores.indices) {
            if (scoreAt(start) > PIXEL_THRESHOLD) trace(start, stack)?.let { boxes += it }
        }
        return boxes
    }

    private fun trace(start: Int, stack: IntStack): TextBox? {
        val edges = HashMap<Int, IntArray>()
        var total = 0L
        var count = 0
        fun visit(index: Int) {
            total += scoreAt(index)
            count++
            scores[index] = 0
            stack.push(index)
        }
        visit(start)
        while (!stack.isEmpty) {
            val index = stack.pop()
            val x = index % width
            val y = index / width
            val edge = edges.getOrPut(y) { intArrayOf(x, x) }
            edge[0] = minOf(edge[0], x)
            edge[1] = maxOf(edge[1], x)
            for (nextY in maxOf(y - 1, 0)..minOf(y + 1, height - 1)) {
                for (nextX in maxOf(x - 1, 0)..minOf(x + 1, width - 1)) {
                    val next = nextY * width + nextX
                    if (scoreAt(next) > PIXEL_THRESHOLD) visit(next)
                }
            }
        }
        if (count < MIN_PIXELS || total < AREA_THRESHOLD * count) return null
        val corners = ArrayList<Offset>(edges.size * 4)
        for ((y, edge) in edges) {
            for (bottom in 0..1) {
                corners += Offset(edge[0].toFloat(), (y + bottom).toFloat())
                corners += Offset(edge[1] + 1f, (y + bottom).toFloat())
            }
        }
        val box = enclosingBox(corners)
        return box.grown(box.width * box.height * GROWTH / (2f * (box.width + box.height)))
    }

    private fun scoreAt(index: Int): Int = scores[index].toInt() and 0xFF

    private class IntStack {
        private var values = IntArray(1024)
        private var size = 0

        val isEmpty: Boolean
            get() = size == 0

        fun push(value: Int) {
            if (size == values.size) values = values.copyOf(size * 2)
            values[size++] = value
        }

        fun pop(): Int = values[--size]
    }

    private companion object {
        const val SCALE = 255f
        const val PIXEL_THRESHOLD = (0.2f * SCALE).toInt()
        const val AREA_THRESHOLD = (0.4f * SCALE).toInt()
        const val GROWTH = 1.4f
        const val MIN_PIXELS = 12
    }
}
