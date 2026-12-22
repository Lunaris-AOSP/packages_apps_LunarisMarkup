/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lunaris.markup.text

import kotlin.math.abs

class TextLine(val text: String, val box: TextBox, private val centers: FloatArray) {

    fun part(range: IntRange): TextBox {
        val from = if (range.first == 0) 0f else boundary(range.first)
        val to = if (range.last == text.lastIndex) 1f else boundary(range.last + 1)
        return box.slice(from, to)
    }

    private fun boundary(index: Int): Float =
        when {
            text[index - 1] == ' ' -> centers[index - 1]
            text[index] == ' ' -> centers[index]
            else -> (centers[index - 1] + centers[index]) / 2f
        }
}

internal fun inReadingOrder(lines: List<TextLine>): List<TextLine> = rows(lines).flatten()

fun List<TextLine>.joinText(): String =
    rows(this).joinToString("\n") { row -> row.joinToString(" ") { it.text } }

private fun rows(lines: List<TextLine>): List<List<TextLine>> {
    val rows = ArrayList<MutableList<TextLine>>()
    for (line in lines.sortedBy { it.box.center.y }) {
        val box = line.box
        val row = rows.lastOrNull()?.takeIf { row ->
            val first = row.first().box
            abs(box.center.y - first.center.y) < minOf(box.height, first.height) / 2f
        }
        if (row != null) row += line else rows += mutableListOf(line)
    }
    rows.forEach { row -> row.sortBy { it.box.center.x } }
    return rows
}
