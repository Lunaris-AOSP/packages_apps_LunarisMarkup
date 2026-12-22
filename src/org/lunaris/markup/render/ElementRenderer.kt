/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lunaris.markup.render

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import kotlin.random.Random
import org.lunaris.markup.data.LoadedImage
import org.lunaris.markup.model.Brush
import org.lunaris.markup.model.Element
import org.lunaris.markup.model.HiddenText
import org.lunaris.markup.model.Label
import org.lunaris.markup.model.Shape
import org.lunaris.markup.model.Stroke

class ElementRenderer(private val image: LoadedImage) {

    private val mosaic = cellShader(image.cells, BitmapShader.FILTER_MODE_NEAREST)
    private val blur = cellShader(image.cells, BitmapShader.FILTER_MODE_LINEAR)
    private val hiddenMosaic by lazy { noiseShader(BitmapShader.FILTER_MODE_NEAREST) }
    private val hiddenBlur by lazy { noiseShader(BitmapShader.FILTER_MODE_LINEAR) }

    private val paint =
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
        }

    fun drawAll(canvas: Canvas, elements: List<Element>, live: Stroke? = null) {
        val erases = live?.brush == Brush.Eraser || elements.any { it.isEraser }
        val checkpoint = if (erases) canvas.saveLayer(null, null) else canvas.save()
        elements.forEach { draw(canvas, it) }
        live?.let { draw(canvas, it) }
        canvas.restoreToCount(checkpoint)
    }

    fun draw(canvas: Canvas, element: Element) {
        when (element) {
            is Stroke -> drawStroke(canvas, element)
            is HiddenText -> drawHiddenText(canvas, element)
            is Shape -> drawShape(canvas, element)
            is Label -> drawLabel(canvas, element)
        }
    }

    private fun drawStroke(canvas: Canvas, stroke: Stroke) {
        paint.strokeWidth = stroke.width
        paint.strokeCap =
            if (stroke.brush == Brush.Highlighter) Paint.Cap.SQUARE else Paint.Cap.ROUND
        paint.shader =
            when (stroke.brush) {
                Brush.Mosaic -> mosaic
                Brush.Blur -> blur
                Brush.Pen,
                Brush.Highlighter,
                Brush.Eraser -> null
            }
        paint.blendMode =
            when {
                stroke.brush == Brush.Eraser -> BlendMode.CLEAR
                paint.shader == null -> null
                else -> BlendMode.SRC
            }
        paint.color = if (paint.shader == null) stroke.color else OPAQUE
        if (stroke.brush == Brush.Highlighter) paint.alpha = HIGHLIGHTER_ALPHA
        canvas.drawPath(stroke.path, paint)
    }

    private fun drawHiddenText(canvas: Canvas, text: HiddenText) {
        paint.strokeWidth = text.height
        paint.strokeCap = Paint.Cap.BUTT
        paint.shader = if (text.brush == Brush.Mosaic) hiddenMosaic else hiddenBlur
        paint.blendMode = BlendMode.SRC
        paint.color = OPAQUE
        paint.colorFilter = text.tint
        canvas.drawLine(text.startX, text.startY, text.endX, text.endY, paint)
        paint.colorFilter = null
    }

    private fun drawShape(canvas: Canvas, shape: Shape) {
        paint.strokeWidth = shape.width
        paint.strokeCap = Paint.Cap.ROUND
        paint.shader = null
        paint.blendMode = null
        paint.color = shape.color
        canvas.drawPath(shape.path, paint)
    }

    private fun drawLabel(canvas: Canvas, label: Label) {
        val checkpoint = canvas.save()
        canvas.translate(label.x, label.y)
        canvas.rotate(label.rotation)
        canvas.translate(-label.layout.width / 2f, -label.layout.height / 2f)
        label.layout.draw(canvas)
        canvas.restoreToCount(checkpoint)
    }

    private fun cellShader(cells: Bitmap, filter: Int) =
        BitmapShader(cells, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            filterMode = filter
            setLocalMatrix(
                Matrix().apply {
                    setScale(
                        image.width / cells.width.toFloat(),
                        image.height / cells.height.toFloat(),
                    )
                }
            )
        }

    private fun noiseShader(filter: Int): BitmapShader {
        val random = Random(0)
        val grays =
            IntArray(NOISE_CELLS * NOISE_CELLS) {
                val gray = random.nextInt(DARKEST_NOISE, 256)
                Color.rgb(gray, gray, gray)
            }
        val noise =
            Bitmap.createBitmap(grays, NOISE_CELLS, NOISE_CELLS, Bitmap.Config.ARGB_8888)
        val cell = image.width / image.cells.width.toFloat()
        return BitmapShader(noise, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).apply {
            filterMode = filter
            setLocalMatrix(Matrix().apply { setScale(cell, cell) })
        }
    }

    private val Element.isEraser: Boolean
        get() = this is Stroke && brush == Brush.Eraser

    private companion object {
        const val HIGHLIGHTER_ALPHA = 110
        const val OPAQUE = 0xFF000000.toInt()
        const val NOISE_CELLS = 64
        const val DARKEST_NOISE = 190
    }
}
