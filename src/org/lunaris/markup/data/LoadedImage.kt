/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lunaris.markup.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.ui.geometry.Offset
import kotlin.math.roundToInt

class LoadedImage
private constructor(
    val width: Int,
    val height: Int,
    val hasAlpha: Boolean,
    val cells: Bitmap,
    private val tiles: List<Tile>,
) {
    private class Tile(val bitmap: Bitmap, val bounds: RectF)

    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)

    fun draw(canvas: Canvas) {
        tiles.forEach { canvas.drawBitmap(it.bitmap, null, it.bounds, paint) }
    }

    fun averageColor(pointAt: (Float) -> Offset): Int {
        var red = 0
        var green = 0
        var blue = 0
        for (i in 0 until COLOR_SAMPLES) {
            val point = pointAt((i + 0.5f) / COLOR_SAMPLES)
            val color =
                cells.getPixel(
                    (point.x / width * cells.width).toInt().coerceIn(0, cells.width - 1),
                    (point.y / height * cells.height).toInt().coerceIn(0, cells.height - 1),
                )
            red += Color.red(color)
            green += Color.green(color)
            blue += Color.blue(color)
        }
        return Color.rgb(red / COLOR_SAMPLES, green / COLOR_SAMPLES, blue / COLOR_SAMPLES)
    }

    companion object {
        private const val TILE_SIZE = 2048
        private const val TILE_OVERLAP = 1
        private const val CELLS_PER_SHORT_SIDE = 28
        private const val COLOR_SAMPLES = 32

        fun from(preview: Bitmap, width: Int, height: Int): LoadedImage {
            val hasAlpha = preview.hasAlpha()
            val cells = averageCells(preview)
            val tiles = split(preview, width, height)
            if (tiles.size > 1 && cells !== preview) preview.recycle()
            return LoadedImage(width, height, hasAlpha, cells, tiles)
        }

        private fun split(preview: Bitmap, width: Int, height: Int): List<Tile> {
            val scaleX = width / preview.width.toFloat()
            val scaleY = height / preview.height.toFloat()
            return buildList {
                for (top in 0 until preview.height step TILE_SIZE) {
                    for (left in 0 until preview.width step TILE_SIZE) {
                        val right = minOf(left + TILE_SIZE + TILE_OVERLAP, preview.width)
                        val bottom = minOf(top + TILE_SIZE + TILE_OVERLAP, preview.height)
                        val bitmap =
                            Bitmap.createBitmap(preview, left, top, right - left, bottom - top)
                        bitmap.setHasMipMap(true)
                        add(
                            Tile(
                                bitmap,
                                RectF(
                                    left * scaleX,
                                    top * scaleY,
                                    right * scaleX,
                                    bottom * scaleY,
                                ),
                            )
                        )
                    }
                }
            }
        }

        private fun averageCells(source: Bitmap): Bitmap {
            val shortSide = minOf(source.width, source.height)
            val scale = minOf(1f, CELLS_PER_SHORT_SIDE / shortSide.toFloat())
            val targetWidth = (source.width * scale).roundToInt().coerceAtLeast(1)
            val targetHeight = (source.height * scale).roundToInt().coerceAtLeast(1)
            var current = source
            while (current.width / 2 >= targetWidth && current.height / 2 >= targetHeight) {
                current =
                    Bitmap.createScaledBitmap(current, current.width / 2, current.height / 2, true)
            }
            return Bitmap.createScaledBitmap(current, targetWidth, targetHeight, true)
        }
    }
}
