/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.Settings
import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import kotlin.math.abs
import kotlin.math.max

/** The figure of a painting of the user: what the clock of the lock screen stands behind. */
internal object Figure {
    /** One pixel here for each six of the painting. A finger is not more precise than that. */
    private const val COARSE = 6
    /** How far from the line of the user the real edge is looked for. */
    private const val DOUBT = 5
    /** How far to look for samples of the colors on each side. */
    private const val REACH = 13
    /** Less than this share of the painting is a slip of the finger. */
    private const val SMALLEST = 0.004f

    private const val FILE = "figure.webp"

    /**
     * Turns [loop], roughly drawn around something in [painting], into its outline: opaque inside
     * and transparent outside. Returns null if there is nothing inside the loop.
     */
    fun outline(painting: Bitmap, loop: Path): Bitmap? {
        val width = max(1, painting.width / COARSE)
        val height = max(1, painting.height / COARSE)

        val rough = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(rough).apply {
            scale(width / painting.width.toFloat(), height / painting.height.toFloat())
            drawPath(loop, Paint(Paint.ANTI_ALIAS_FLAG))
        }
        val pixels = IntArray(width * height)
        rough.getPixels(pixels, 0, width, 0, 0, width, height)
        val drawn = FloatArray(pixels.size) { Color.alpha(pixels[it]) / 255f }
        if (drawn.sum() < drawn.size * SMALLEST) return null

        val half = Bitmap.createScaledBitmap(painting, width * 2, height * 2, true)
        Bitmap.createScaledBitmap(half, width, height, true)
            .getPixels(pixels, 0, width, 0, 0, width, height)
        val colors =
            listOf(Color::red, Color::green, Color::blue).map { part ->
                FloatArray(pixels.size) { part(pixels[it]).toFloat() }
            }

        // Away from the line there is no doubt. Near it, each pixel goes with the side whose
        // nearby colors it resembles, leaning a little on what the user drew.
        val nearness = drawn.softened(width, height, DOUBT)
        val inside = FloatArray(drawn.size) { if (nearness[it] > 0.96f) 1f else 0f }
        val outside = FloatArray(drawn.size) { if (nearness[it] < 0.04f) 1f else 0f }
        fun samples(side: FloatArray): Pair<FloatArray, List<FloatArray>> =
            side.softened(width, height, REACH) to
                colors.map { plane ->
                    FloatArray(side.size) { plane[it] * side[it] }.softened(width, height, REACH)
                }
        val (insideWeight, insideColor) = samples(inside)
        val (outsideWeight, outsideColor) = samples(outside)
        val decided =
            FloatArray(drawn.size) { i ->
                when {
                    inside[i] == 1f -> 1f
                    outside[i] == 1f -> 0f
                    insideWeight[i] < 0.001f || outsideWeight[i] < 0.001f -> drawn[i]
                    else -> {
                        fun distance(weight: FloatArray, color: List<FloatArray>): Float {
                            var sum = 0f
                            for (c in 0..2) sum += abs(colors[c][i] - color[c][i] / weight[i])
                            return sum
                        }
                        val toInside = distance(insideWeight, insideColor)
                        val toOutside = distance(outsideWeight, outsideColor)
                        val alike = (toOutside + 4f) / (toInside + toOutside + 8f)
                        0.7f * alike + 0.3f * nearness[i]
                    }
                }
            }
        val calm = decided.softened(width, height, 1)
        for (i in pixels.indices) pixels[i] = (calm[i] * 255).toInt() shl 24
        rough.setPixels(pixels, 0, width, 0, 0, width, height)

        // Enlarging it blurs it, so the edge is made firm again.
        val outline = Bitmap.createScaledBitmap(rough, painting.width / 2, painting.height / 2, true)
        val row = IntArray(outline.width)
        for (y in 0 until outline.height) {
            outline.getPixels(row, 0, row.size, 0, y, row.size, 1)
            for (x in row.indices) {
                val alpha = ((row[x] ushr 24) - 128) * 4 + 128
                row[x] = alpha.coerceIn(0, 255) shl 24
            }
            outline.setPixels(row, 0, row.size, 0, y, row.size, 1)
        }
        return outline
    }

    /** Lets SystemUI know that the wallpaper with this [id] has a figure of the user. */
    @Throws(IOException::class)
    fun keep(context: Context, id: Int, outline: Bitmap) {
        val file = AtomicFile(file(context))
        val stream = file.startWrite()
        if (outline.compress(Bitmap.CompressFormat.WEBP_LOSSLESS, 60, stream)) {
            file.finishWrite(stream)
        } else {
            file.failWrite(stream)
            throw IOException("The outline could not be written")
        }
        note(context, id, "user")
    }

    /** Lets SystemUI know which of the paintings of the system the wallpaper [id] is. */
    fun note(context: Context, id: Int, name: String) {
        Settings.Secure.putString(context.contentResolver, "angel_depth", "$id:$name")
    }

    /** The lock screen needs it before the user has unlocked the phone for the first time. */
    fun file(context: Context) = File(context.createDeviceProtectedStorageContext().filesDir, FILE)
}

/** Hands the outline to SystemUI. The manifest keeps everyone else out. */
class FigureProvider : ContentProvider() {
    override fun onCreate() = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw FileNotFoundException("Read only")
        return ParcelFileDescriptor.open(
            Figure.file(requireNotNull(context)),
            ParcelFileDescriptor.MODE_READ_ONLY,
        )
    }

    override fun getType(uri: Uri) = "image/webp"

    override fun query(
        uri: Uri,
        projection: Array<String>?,
        selection: String?,
        selectionArgs: Array<String>?,
        sortOrder: String?,
    ) = null

    override fun insert(uri: Uri, values: ContentValues?) = null

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<String>?,
    ) = 0

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?) = 0
}

/** Averages each value with those up to [radius] away, twice, so that it does not look square. */
internal fun FloatArray.softened(width: Int, height: Int, radius: Int): FloatArray {
    val out = copyOf()
    val between = FloatArray(size)
    repeat(2) {
        slide(out, between, height, width, 1, width, radius)
        slide(between, out, width, height, width, 1, radius)
    }
    return out
}

/** A moving average over each of [lines] lines of [length] values. */
private fun slide(
    from: FloatArray,
    to: FloatArray,
    lines: Int,
    length: Int,
    next: Int,
    nextLine: Int,
    radius: Int,
) {
    val span = 2 * radius + 1
    for (line in 0 until lines) {
        val base = line * nextLine
        fun at(i: Int) = from[base + i.coerceIn(0, length - 1) * next]
        var sum = 0f
        for (i in -radius..radius) sum += at(i)
        for (i in 0 until length) {
            to[base + i * next] = sum / span
            sum += at(i + radius + 1) - at(i - radius)
        }
    }
}
