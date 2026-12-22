/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lunaris.markup.text

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.lunaris.markup.data.LoadedImage
import org.lunaris.markup.model.Document
import org.tensorflow.lite.Interpreter

class TextReader(private val models: TextModels) {

    suspend fun read(image: LoadedImage, document: Document): List<TextLine> =
        withContext(Dispatchers.Default) {
            val page = Page(image, document)
            val boxes = open(models.detector).use { detector ->
                findText(page, detector) { ensureActive() }
            }
            val characters = models.characters.readLines()
            open(models.recognizer).use { recognizer ->
                val reader = LineReader(recognizer, characters)
                inReadingOrder(
                    boxes.mapNotNull { box ->
                        ensureActive()
                        reader.read(page, box)
                    }
                )
            }
        }

    private fun open(model: File) =
        Interpreter(model, Interpreter.Options().setNumThreads(THREADS))

    private fun findText(
        page: Page,
        detector: Interpreter,
        onTile: () -> Unit,
    ): List<TextBox> {
        val scale = minOf(1f, TILE / minOf(page.width, page.height))
        val width = ceil(page.width * scale).toInt()
        val height = ceil(page.height * scale).toInt()
        val map = TextMap(width, height)
        val bitmap = Bitmap.createBitmap(TILE, TILE, Bitmap.Config.ARGB_8888)
        val input = Pixels(TILE, TILE)
        val output = floatBuffer(TILE * TILE)
        for (top in tileStarts(height)) {
            for (left in tileStarts(width)) {
                onTile()
                val toTile = Matrix().apply {
                    setScale(scale, scale)
                    postTranslate(-left.toFloat(), -top.toFloat())
                }
                page.draw(bitmap, toTile)
                input.fill(bitmap, IMAGE_MEAN, IMAGE_DEVIATION)
                output.rewind()
                detector.run(input.buffer, output)
                map.add(output, left, top, TILE)
            }
        }
        bitmap.recycle()
        return map.boxes().map { it.scaled(1f / scale) }
    }

    private fun tileStarts(length: Int): List<Int> {
        val last = maxOf(length - TILE, 0)
        return (0 until last step TILE - TILE_OVERLAP) + last
    }

    private class Page(private val image: LoadedImage, document: Document) {
        private val toPage = document.imageToPage()
        val width = document.pageWidth
        val height = document.pageHeight

        fun draw(target: Bitmap, fromPage: Matrix) {
            target.eraseColor(Color.GRAY)
            Canvas(target).apply {
                concat(fromPage)
                clipRect(0f, 0f, this@Page.width, this@Page.height)
                drawColor(Color.WHITE)
                concat(toPage)
                image.draw(this)
            }
        }
    }

    private class LineReader(private val model: Interpreter, private val characters: List<String>) {

        private var inputWidth = 0
        private lateinit var bitmap: Bitmap
        private lateinit var input: Pixels
        private lateinit var output: FloatBuffer
        private val symbols = characters.size + 2
        private val scores = FloatArray(symbols)

        fun read(page: Page, box: TextBox): TextLine? {
            val scale = LINE_HEIGHT / box.height
            val length = (box.width * scale).coerceIn(1f, MAX_LINE_WIDTH.toFloat())
            prepare(ceil(length / WIDTH_STEP).toInt() * WIDTH_STEP)
            val toLine = Matrix().apply {
                setTranslate(-box.center.x, -box.center.y)
                postRotate(-Math.toDegrees(box.angle.toDouble()).toFloat())
                postTranslate(box.width / 2f, box.height / 2f)
                postScale(length / box.width, scale)
            }
            page.draw(bitmap, toLine)
            input.fill(bitmap, LINE_MEAN, LINE_DEVIATION)
            output.rewind()
            model.run(input.buffer, output)
            return decode(box, length)
        }

        private fun prepare(width: Int) {
            if (width == inputWidth) return
            inputWidth = width
            model.resizeInput(0, intArrayOf(1, LINE_HEIGHT, width, 3))
            bitmap = Bitmap.createBitmap(width, LINE_HEIGHT, Bitmap.Config.ARGB_8888)
            input = Pixels(width, LINE_HEIGHT)
            output = floatBuffer(width / STEP_WIDTH * symbols)
        }

        private fun decode(box: TextBox, length: Float): TextLine? {
            val text = StringBuilder()
            val centers = ArrayList<Float>()
            var confidence = 0f
            var count = 0
            var previous = BLANK
            var start = 0
            output.rewind()
            for (step in 0..inputWidth / STEP_WIDTH) {
                val symbol = if (step < inputWidth / STEP_WIDTH) nextSymbol() else BLANK
                if (symbol == previous) continue
                if (previous != BLANK) {
                    val character = characters.getOrElse(previous - 1) { " " }
                    val center = (start + step) / 2f * STEP_WIDTH / length
                    text.append(character)
                    repeat(character.length) { centers += center.coerceIn(0f, 1f) }
                }
                if (symbol != BLANK) {
                    confidence += scores[symbol]
                    count++
                }
                previous = symbol
                start = step
            }
            if (text.isBlank() || confidence / count < MIN_CONFIDENCE) return null
            return TextLine(text.toString(), box, centers.toFloatArray())
        }

        private fun nextSymbol(): Int {
            output.get(scores)
            var best = 0
            for (i in 1 until symbols) if (scores[i] > scores[best]) best = i
            return best
        }
    }

    private class Pixels(private val width: Int, private val height: Int) {
        private val colors = IntArray(width * height)
        private val values = FloatArray(width * height * 3)
        private val floats = floatBuffer(values.size)
        val buffer: FloatBuffer
            get() = floats.apply { rewind() }

        fun fill(bitmap: Bitmap, mean: FloatArray, deviation: FloatArray) {
            bitmap.getPixels(colors, 0, width, 0, 0, width, height)
            var next = 0
            for (color in colors) {
                values[next++] = (Color.blue(color) / 255f - mean[0]) / deviation[0]
                values[next++] = (Color.green(color) / 255f - mean[1]) / deviation[1]
                values[next++] = (Color.red(color) / 255f - mean[2]) / deviation[2]
            }
            floats.rewind()
            floats.put(values)
        }
    }

    private companion object {
        const val THREADS = 4
        const val TILE = 960
        const val TILE_OVERLAP = 96
        const val LINE_HEIGHT = 48
        const val MAX_LINE_WIDTH = 2400
        const val WIDTH_STEP = 32
        const val STEP_WIDTH = 8
        const val BLANK = 0
        const val MIN_CONFIDENCE = 0.5f
        val IMAGE_MEAN = floatArrayOf(0.485f, 0.456f, 0.406f)
        val IMAGE_DEVIATION = floatArrayOf(0.229f, 0.224f, 0.225f)
        val LINE_MEAN = floatArrayOf(0.5f, 0.5f, 0.5f)
        val LINE_DEVIATION = floatArrayOf(0.5f, 0.5f, 0.5f)

        fun floatBuffer(size: Int): FloatBuffer =
            ByteBuffer.allocateDirect(size * Float.SIZE_BYTES)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
    }
}
