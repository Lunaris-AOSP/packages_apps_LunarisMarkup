/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lunaris.markup.text

private const val MIN_DIGITS = 4

private const val MONTH =
    "(?:jan|feb|mar|apr|may|jun|jul|aug|sept?|oct|nov|dec)[a-z]*\\.?"

private const val DAY = "\\d{1,2}(?:st|nd|rd|th)?"

private const val YEAR = "(?:19|20)\\d{2}\\b"

private const val DOMAIN_END = "(?:\\.[\\w-]+|\\. (?:com|net|org|edu|gov|co|in|io)\\b)"

private val Email =
    Regex("[\\w.%+-]+@[\\w-]+$DOMAIN_END*|[\\w.%+-]+ ?@ ?[\\w-]+$DOMAIN_END+")

private val Number =
    Regex("[+(]*[A-Za-z0-9]*\\d(?:(?: ?[-./()] ?|\\) ?|,(?=\\d)| )?[A-Za-z]*\\d)*[A-Za-z0-9]*")

private val Date =
    Regex(
        "(?<![\\d./-])\\d{1,4}([-/.])\\d{1,2}\\1\\d{1,4}(?![./-]?\\d)" +
            "|(?:\\b$DAY )?\\b$MONTH $DAY\\b(?:,? ?$YEAR)?" +
            "|(?:\\b$DAY )?\\b$MONTH,? ?$YEAR",
        RegexOption.IGNORE_CASE,
    )

private val Decimal = Regex("([\\d,]+)\\.\\d{1,2}")

private val CardCode = Regex("\\b(?:cvv2?|cvc2?)\\W{0,3}(\\d{3,4})\\b", RegexOption.IGNORE_CASE)

fun findPrivateText(text: String): List<IntRange> {
    val dates = Date.findAll(text).map { it.range }.toList()
    val found =
        Email.findAll(text).map { it.range } +
            CardCode.findAll(text).mapNotNull { it.groups[1]?.range } +
            splitAround(text, dates).flatMap { span ->
                Number.findAll(text.substring(span)).filter { isPrivate(it.value) }.map {
                    span.first + it.range.first..span.first + it.range.last
                }
            }
    return merge(found.sortedBy { it.first }.toList())
}

private fun isPrivate(number: String): Boolean {
    val significant = Decimal.matchEntire(number)?.groupValues?.get(1) ?: number
    return significant.count(Char::isDigit) >= MIN_DIGITS
}

private fun splitAround(text: String, gaps: List<IntRange>): Sequence<IntRange> = sequence {
    var start = 0
    for (gap in gaps) {
        yield(start until gap.first)
        start = gap.last + 1
    }
    yield(start..text.lastIndex)
}

private fun merge(sorted: List<IntRange>): List<IntRange> {
    val merged = ArrayList<IntRange>()
    for (range in sorted) {
        val last = merged.lastOrNull()
        if (last != null && range.first <= last.last + 1) {
            merged[merged.lastIndex] = last.first..maxOf(last.last, range.last)
        } else {
            merged += range
        }
    }
    return merged
}
