/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LightingColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/** Where the moon is and how much of it can be seen. A tenth of a degree is enough for a widget. */
internal object Moon {
    private const val DAY = 86_400_000.0
    private const val STEP = 600_000L
    private val rad = Math.PI / 180
    private val tilt = rad * 23.4397

    /** How much of it is lit, and how far it goes from one new moon (0) to the next (1). */
    class Phase(val lit: Double, val part: Double)

    private class Place(val ascension: Double, val declination: Double, val distance: Double)

    /** Days since the noon that began the year 2000. */
    private fun days(at: Long) = at / DAY - 10957.5

    private fun sun(days: Double): Place {
        val m = rad * (357.5291 + 0.98560028 * days)
        val centre = rad * (1.9148 * sin(m) + 0.02 * sin(2 * m) + 0.0003 * sin(3 * m))
        val l = m + centre + rad * 102.9372 + Math.PI
        return Place(atan2(sin(l) * cos(tilt), cos(l)), asin(sin(tilt) * sin(l)), 149_598_000.0)
    }

    private fun moon(days: Double): Place {
        val m = rad * (134.963 + 13.064993 * days)
        val l = rad * (218.316 + 13.176396 * days) + rad * 6.289 * sin(m)
        val b = rad * 5.128 * sin(rad * (93.272 + 13.229350 * days))
        return Place(
            atan2(sin(l) * cos(tilt) - tan(b) * sin(tilt), cos(l)),
            asin(sin(b) * cos(tilt) + cos(b) * sin(tilt) * sin(l)),
            385_001 - 20_905 * cos(m),
        )
    }

    fun phase(at: Long): Phase {
        val s = sun(days(at))
        val m = moon(days(at))
        val apart = s.ascension - m.ascension
        val between =
            acos(sin(s.declination) * sin(m.declination) + cos(s.declination) * cos(m.declination) * cos(apart))
        val angle = atan2(s.distance * sin(between), m.distance - s.distance * cos(between))
        val side =
            atan2(
                cos(s.declination) * sin(apart),
                sin(s.declination) * cos(m.declination) - cos(s.declination) * sin(m.declination) * cos(apart),
            )
        return Phase((1 + cos(angle)) / 2, 0.5 + 0.5 * angle * (if (side < 0) -1 else 1) / Math.PI)
    }

    /** The day that has one of the four instants takes its name, and the rest those of between. */
    fun name(midnight: Long): Int {
        val from = phase(midnight).part
        val to = phase(midnight + DAY.toLong()).part
        val quarters =
            intArrayOf(R.string.moon_new, R.string.moon_first, R.string.moon_full, R.string.moon_last)
        if (to < from) return quarters[0]
        for (i in 1..3) if (from < i / 4.0 && to >= i / 4.0) return quarters[i]
        return when {
            from < 0.25 -> R.string.moon_waxing_crescent
            from < 0.5 -> R.string.moon_waxing_gibbous
            from < 0.75 -> R.string.moon_waning_gibbous
            else -> R.string.moon_waning_crescent
        }
    }

    private fun height(at: Long, latitude: Double, longitude: Double): Double {
        val days = days(at)
        val m = moon(days)
        val turn = rad * (280.16 + 360.9856235 * days) + rad * longitude - m.ascension
        val high =
            asin(sin(rad * latitude) * sin(m.declination) + cos(rad * latitude) * cos(m.declination) * cos(turn))
        // The air lifts what is near the horizon.
        val seen = high.coerceAtLeast(0.0)
        return high + 0.0002967 / tan(seen + 0.00312536 / (seen + 0.08901179))
    }

    /** When it comes and when it goes in the day that begins at [midnight]. Some days miss one. */
    fun turns(midnight: Long, latitude: Double, longitude: Double): Pair<Long?, Long?> {
        val line = rad * 0.133
        var rise: Long? = null
        var set: Long? = null
        var before = height(midnight, latitude, longitude) - line
        var at = midnight
        while (at < midnight + DAY) {
            val now = height(at + STEP, latitude, longitude) - line
            if (before < 0 != now < 0) {
                val cross = at + (STEP * before / (before - now)).toLong()
                if (now >= 0) rise = rise ?: cross else set = set ?: cross
            }
            before = now
            at += STEP
        }
        return rise to set
    }

    // How it looks

    private const val FACE = 340

    /** The near side, painted once: its seas are where they are, more or less. */
    private val face: Bitmap by lazy {
        val image = Bitmap.createBitmap(FACE, FACE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        val r = FACE / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader =
            RadialGradient(
                r, r, r,
                intArrayOf(0xFFE4E4E8.toInt(), 0xFFD6D6DB.toInt(), 0xFFACACB4.toInt()),
                floatArrayOf(0f, 0.72f, 1f),
                Shader.TileMode.CLAMP,
            )
        canvas.drawCircle(r, r, r, paint)
        paint.shader = null
        canvas.clipPath(Path().apply { addCircle(r, r, r, Path.Direction.CW) })
        fun stain(x: Float, y: Float, wide: Float, high: Float, turn: Float, color: Int, soft: Float) {
            canvas.save()
            canvas.translate(r + x * r, r + y * r)
            canvas.rotate(turn)
            paint.color = color
            paint.maskFilter = BlurMaskFilter(soft * r, BlurMaskFilter.Blur.NORMAL)
            canvas.drawOval(-wide * r, -high * r, wide * r, high * r, paint)
            canvas.restore()
        }
        val sea = 0x9A62626E.toInt()
        // Procellarum, Imbrium, Serenitatis, Tranquillitatis, Crisium, Fecunditatis, Nectaris,
        // Nubium, Humorum and Frigoris.
        stain(-0.58f, -0.12f, 0.22f, 0.42f, 12f, sea, 0.07f)
        stain(-0.27f, -0.46f, 0.28f, 0.25f, 0f, sea, 0.045f)
        stain(0.24f, -0.42f, 0.17f, 0.15f, 0f, sea, 0.04f)
        stain(0.42f, -0.13f, 0.23f, 0.17f, 25f, sea, 0.05f)
        stain(0.77f, -0.28f, 0.075f, 0.1f, 0f, sea, 0.025f)
        stain(0.72f, 0.1f, 0.11f, 0.18f, -12f, sea, 0.045f)
        stain(0.49f, 0.24f, 0.09f, 0.09f, 0f, sea, 0.035f)
        stain(-0.2f, 0.32f, 0.21f, 0.14f, 0f, sea, 0.06f)
        stain(-0.57f, 0.4f, 0.1f, 0.1f, 0f, sea, 0.03f)
        stain(-0.05f, -0.8f, 0.38f, 0.045f, 4f, sea, 0.035f)
        stain(-0.25f, 0.02f, 0.18f, 0.12f, 0f, 0x6662626E, 0.07f)
        // What was thrown out of the craters shines: Tycho, Copernicus, Kepler and Aristarchus.
        for (i in 0 until 9) {
            val way = i * 40 + 12f
            canvas.save()
            canvas.translate(r - 0.14f * r, r + 0.7f * r)
            canvas.rotate(way)
            paint.color = 0x3CFFFFFF
            paint.maskFilter = BlurMaskFilter(0.02f * r, BlurMaskFilter.Blur.NORMAL)
            canvas.drawRect(0f, -0.013f * r, (0.35f + 0.09f * (i % 4)) * r, 0.013f * r, paint)
            canvas.restore()
        }
        stain(-0.14f, 0.7f, 0.055f, 0.05f, 0f, 0xE0FFFFFF.toInt(), 0.025f)
        stain(-0.33f, -0.17f, 0.055f, 0.05f, 0f, 0xB0FFFFFF.toInt(), 0.03f)
        stain(-0.6f, -0.14f, 0.035f, 0.03f, 0f, 0xA0FFFFFF.toInt(), 0.02f)
        stain(-0.67f, -0.4f, 0.03f, 0.025f, 0f, 0xC0FFFFFF.toInt(), 0.015f)
        // And small ones everywhere, most of them in the south.
        val chance = java.util.Random(27)
        for (i in 0 until 170) {
            val x = chance.nextFloat() * 2 - 1
            val y = 1 - chance.nextFloat() * chance.nextFloat() * 2
            val size = 0.008f + 0.022f * chance.nextFloat()
            stain(x, y, size, size, 0f, 0x30505058, 0.008f)
            stain(x + size * 0.5f, y + size * 0.5f, size * 0.6f, size * 0.6f, 0f, 0x34FFFFFF, 0.008f)
        }
        image
    }

    /** The moon of [at] with its middle in [x], [y], as it is seen from [south] or not. */
    fun paint(canvas: Canvas, at: Long, x: Float, y: Float, r: Float, south: Boolean) {
        val phase = phase(at)
        val whole = RectF(x - r, y - r, x + r, y + r)
        canvas.save()
        if (south) canvas.rotate(180f, x, y)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        // The light of the earth lets the rest be guessed.
        paint.colorFilter = LightingColorFilter(0xFF3A355E.toInt(), 0)
        canvas.drawBitmap(face, null, whole, paint)
        if (phase.lit > 0.004) {
            canvas.saveLayer(whole, null)
            paint.colorFilter = LightingColorFilter(0xFFF6F4FF.toInt(), 0x00040408)
            canvas.drawBitmap(face, null, whole, paint)
            val half = (abs(1 - 2 * phase.lit) * r).toFloat()
            // Wider than the moon by the side of the sun, as only the other end is soft.
            val limb = RectF(x - 1.2f * r, y - 1.2f * r, x + 1.2f * r, y + 1.2f * r)
            val lit =
                Path().apply {
                    arcTo(limb, -90f, 180f, true)
                    arcTo(RectF(x - half, y - r, x + half, y + r), 90f, if (phase.lit < 0.5) -180f else 180f, false)
                    close()
                    if (phase.lit > 0.996) addCircle(x, y, 1.2f * r, Path.Direction.CW)
                    if (phase.part > 0.5) transform(Matrix().apply { setScale(-1f, 1f, x, y) })
                }
            val mask =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.BLACK
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                    maskFilter = BlurMaskFilter((r * 0.045f).coerceAtLeast(0.6f), BlurMaskFilter.Blur.NORMAL)
                }
            // What the mask does not touch has to go too, and so it has a layer of its own.
            canvas.saveLayer(whole, Paint().apply { xfermode = mask.xfermode })
            mask.xfermode = null
            canvas.drawPath(lit, mask)
            canvas.restore()
            canvas.restore()
        }
        canvas.restore()
    }
}
