/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.annotation.StringRes
import androidx.core.graphics.ColorUtils
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Radii of the brushes from the first coat to the last, in pixels of the sketch. */
internal enum class Brush(@StringRes val title: Int, vararg val radii: Float) {
    BROAD(R.string.brush_broad, 13f, 7f, 4f),
    ROUND(R.string.brush_round, 12f, 6f, 3f),
    FINE(R.string.brush_fine, 10f, 5f, 2.5f, 1.3f),
}

/** A color as the Studio mixes them: a hue in degrees and a saturation from 0 to 100. */
internal data class Mix(val hue: Int, val saturation: Int)

/**
 * Paints a picture stroke by stroke, the way Hertzmann described in 1998: a coat with a wide brush,
 * then thinner brushes only where the painting still differs from the picture. Strokes run along
 * the edges of things instead of across them.
 *
 * All the looking is done on a sketch a third of the size, and only the strokes are full size.
 */
internal class PhotoPainter(photo: Bitmap, private val brush: Brush) {
    /** The painting. Strokes appear on it while [paint] runs. */
    val painting: Bitmap = Bitmap.createBitmap(photo.width, photo.height, Bitmap.Config.ARGB_8888)

    private val width = max(1, photo.width / SCALE)
    private val height = max(1, photo.height / SCALE)
    private val sketch = Layer(width, height).also { it.read(photo) }
    private val canvas = Canvas(painting)
    private val random = Random(1503)
    private val pen =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    private val path = Path()
    private val points = FloatArray(2 * MAX_POINTS)

    /** The colors that stand out in the picture, the strongest first. None if it is all gray. */
    fun pigments(): List<Mix> = sketch.pigments()

    /** @param step called often, from the same thread. It may throw to stop the work. */
    fun paint(step: () -> Unit) {
        canvas.drawColor(sketch.average())
        val present = Layer(width, height)
        brush.radii.forEachIndexed { coat, radius ->
            step()
            val target = sketch.blurred(max(1, (radius * 0.5f).roundToInt()))
            val light = target.blurred(max(1, radius.roundToInt())).luminance()
            present.read(painting)
            cover(target, present, light, radius, first = coat == 0, step)
        }
        step()
    }

    private fun cover(
        target: Layer,
        present: Layer,
        light: FloatArray,
        radius: Float,
        first: Boolean,
        step: () -> Unit,
    ) {
        val side = max(2, (radius * 0.9f).toInt())
        val columns = (width + side - 1) / side
        val cells = IntArray(columns * ((height + side - 1) / side)) { it }
        cells.shuffle(random)
        cells.forEachIndexed { done, cell ->
            if (done % 400 == 0) step()
            val left = cell % columns * side
            val top = cell / columns * side
            var sum = 0f
            var count = 0
            var worst = -1f
            var at = 0
            for (y in top until minOf(top + side, height)) {
                for (x in left until minOf(left + side, width)) {
                    val index = y * width + x
                    val error = target.distance(index, present, index)
                    sum += error
                    count++
                    if (error > worst) {
                        worst = error
                        at = index
                    }
                }
            }
            if (first || sum / count >= TOLERANCE) stroke(target, present, light, radius, at)
        }
    }

    /** Follows the shape of things from the pixel [start], and leaves its color behind. */
    private fun stroke(
        target: Layer,
        present: Layer,
        light: FloatArray,
        radius: Float,
        start: Int,
    ) {
        var x = (start % width).toFloat()
        var y = (start / width).toFloat()
        var lastX = 0f
        var lastY = 0f
        points[0] = x * SCALE
        points[1] = y * SCALE
        var count = 1
        while (count < MAX_POINTS) {
            val column = x.toInt()
            val row = y.toInt()
            val here = row * width + column
            // Stop where another color would do better.
            if (
                count > 2 && target.distance(here, present, here) < target.distance(here, target, start)
            ) {
                break
            }
            val across =
                light[row * width + minOf(column + 1, width - 1)] -
                    light[row * width + max(column - 1, 0)]
            val down =
                light[minOf(row + 1, height - 1) * width + column] -
                    light[max(row - 1, 0) * width + column]
            val slope = hypot(across, down)
            var dx: Float
            var dy: Float
            if (slope >= FLAT) {
                dx = -down / slope
                dy = across / slope
            } else if (count > 1) {
                dx = lastX
                dy = lastY
            } else {
                // Nothing to follow: a loose, almost level hand.
                val angle = 0.5f * sin(x * 0.013f + y * 0.021f) + spread(0.3f)
                dx = cos(angle)
                dy = sin(angle)
            }
            if (lastX * dx + lastY * dy < 0) {
                dx = -dx
                dy = -dy
            }
            if (count > 1) {
                dx = 0.6f * dx + 0.4f * lastX
                dy = 0.6f * dy + 0.4f * lastY
                val length = hypot(dx, dy)
                if (length < 0.01f) break
                dx /= length
                dy /= length
            }
            x += dx * radius
            y += dy * radius
            if (x < 0 || y < 0 || x >= width || y >= height) break
            points[2 * count] = x * SCALE
            points[2 * count + 1] = y * SCALE
            lastX = dx
            lastY = dy
            count++
        }
        if (count == 1) {
            points[2] = points[0] + 1
            points[3] = points[1]
            count = 2
        }
        lay(target.jittered(start, spread(9f)), radius * 2 * SCALE * (0.92f + spread(0.17f)), count)
    }

    private fun lay(color: Int, thickness: Float, count: Int) {
        path.rewind()
        path.moveTo(points[0], points[1])
        for (i in 1 until count - 1) {
            val x = points[2 * i]
            val y = points[2 * i + 1]
            path.quadTo(x, y, (x + points[2 * i + 2]) / 2, (y + points[2 * i + 3]) / 2)
        }
        path.lineTo(points[2 * count - 2], points[2 * count - 1])

        // Sideways to the stroke and always downwards, because the light comes from above.
        var sideX = points[1] - points[2 * count - 1]
        var sideY = points[2 * count - 2] - points[0]
        val length = max(1f, hypot(sideX, sideY)) * if (sideY < 0) -1 else 1
        sideX /= length
        sideY /= length

        fun draw(offset: Float, width: Float, argb: Int) {
            pen.strokeWidth = max(1f, width)
            pen.color = argb
            canvas.translate(sideX * offset, sideY * offset)
            canvas.drawPath(path, pen)
            canvas.translate(-sideX * offset, -sideY * offset)
        }
        draw(thickness * 0.10f, thickness, darker(color) and 0xFFFFFF or (120 shl 24))
        draw(0f, thickness * 0.94f, color)
        if (thickness > 5) {
            // What a few of the bristles leave.
            for (bristle in 0..2) {
                val tint = if (bristle % 2 == 0) 0x1A000000 else 0x16FFFAEB
                draw(thickness * spread(0.36f), thickness * 0.05f, tint)
            }
        }
    }

    private fun spread(reach: Float) = (random.nextFloat() * 2 - 1) * reach

    private fun darker(color: Int): Int {
        fun part(shift: Int) = ((color shr shift and 0xFF) * 0.82f).toInt() shl shift
        return part(16) or part(8) or part(0)
    }

    /** Red, green and blue as separate planes from 0 to 255. */
    private class Layer(private val width: Int, private val height: Int) {
        private val planes = Array(3) { FloatArray(width * height) }

        fun read(bitmap: Bitmap) {
            // Halve it on the way so that no pixel is skipped by the filter.
            val half = Bitmap.createScaledBitmap(bitmap, width * 2, height * 2, true)
            val small = Bitmap.createScaledBitmap(half, width, height, true)
            val pixels = IntArray(width * height)
            small.getPixels(pixels, 0, width, 0, 0, width, height)
            for (i in pixels.indices) {
                planes[0][i] = (pixels[i] shr 16 and 0xFF).toFloat()
                planes[1][i] = (pixels[i] shr 8 and 0xFF).toFloat()
                planes[2][i] = (pixels[i] and 0xFF).toFloat()
            }
            if (half !== bitmap) half.recycle()
            if (small !== bitmap && small !== half) small.recycle()
        }

        fun average(): Int {
            fun part(plane: Int) = planes[plane].average().roundToInt().coerceIn(0, 255)
            return 0xFF shl 24 or (part(0) shl 16) or (part(1) shl 8) or part(2)
        }

        fun jittered(index: Int, amount: Float): Int {
            fun part(plane: Int) = (planes[plane][index] + amount).roundToInt().coerceIn(0, 255)
            return 0xFF shl 24 or (part(0) shl 16) or (part(1) shl 8) or part(2)
        }

        fun distance(index: Int, other: Layer, otherIndex: Int): Float =
            abs(planes[0][index] - other.planes[0][otherIndex]) +
                abs(planes[1][index] - other.planes[1][otherIndex]) +
                abs(planes[2][index] - other.planes[2][otherIndex])

        fun pigments(): List<Mix> {
            // How much color there is in each slice of the wheel, and how pure it is.
            val amount = FloatArray(SLICES)
            val purity = FloatArray(SLICES)
            val hsl = FloatArray(3)
            for (i in planes[0].indices) {
                ColorUtils.RGBToHSL(
                    planes[0][i].toInt(),
                    planes[1][i].toInt(),
                    planes[2][i].toInt(),
                    hsl,
                )
                val chroma = (1 - abs(2 * hsl[2] - 1)) * hsl[1]
                if (chroma < GRAY) continue
                val slice = (hsl[0] / 360f * SLICES).toInt() % SLICES
                amount[slice] += chroma
                purity[slice] += chroma * hsl[1]
            }
            val enough = amount.sum() * 0.015f
            val found = mutableListOf<Int>()
            for (slice in amount.indices.sortedByDescending { amount[it] }) {
                if (found.size == MAX_PIGMENTS || amount[slice] <= enough) break
                val apart = found.all {
                    val distance = abs(it - slice)
                    minOf(distance, SLICES - distance) >= APART
                }
                if (apart) found += slice
            }
            return found.map {
                val saturation = (purity[it] / amount[it] * 100).roundToInt()
                Mix(((it + 0.5f) * 360 / SLICES).toInt(), saturation.coerceIn(25, 70))
            }
        }

        fun luminance() =
            FloatArray(width * height) {
                planes[0][it] * 0.30f + planes[1][it] * 0.59f + planes[2][it] * 0.11f
            }

        fun blurred(radius: Int) =
            Layer(width, height).also { result ->
                for (plane in 0..2) {
                    planes[plane].softened(width, height, radius).copyInto(result.planes[plane])
                }
            }
    }

    private companion object {
        const val SCALE = 3
        const val MAX_POINTS = 8
        const val TOLERANCE = 26f
        const val FLAT = 0.5f
        const val GRAY = 0.03f
        const val SLICES = 36
        const val APART = 3
        const val MAX_PIGMENTS = 5
    }
}
