/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/** The small drawing before the name of a card. */
internal enum class WeatherMark { AIR, WIND, MOON, SUNRISE, SUNSET, UV, FEELS, USUAL, RAIN, SIGHT, HUMIDITY, PRESSURE }

/** Drawn over 24 parts. */
internal fun DrawScope.paintMark(what: WeatherMark, color: Color) {
    val u = size.width / 24
    val pen = Stroke(2.1f * u, cap = StrokeCap.Round)
    fun at(x: Float, y: Float) = Offset(x * u, y * u)
    fun line(a: Float, b: Float, c: Float, d: Float) = drawLine(color, at(a, b), at(c, d), 2.1f * u, StrokeCap.Round)
    fun arc(x: Float, y: Float, r: Float, from: Float, sweep: Float) =
        drawArc(color, from, sweep, false, at(x - r, y - r), Size(2 * r * u, 2 * r * u), style = pen)
    fun rays(x: Float, y: Float, near: Float, far: Float, from: Int, to: Int) {
        for (i in from..to) {
            val way = Math.PI * i / 4
            val dx = cos(way).toFloat()
            val dy = sin(way).toFloat()
            line(x + dx * near, y + dy * near, x + dx * far, y + dy * far)
        }
    }
    when (what) {
        WeatherMark.AIR ->
            for (row in 0..2) for (i in 0..3) drawCircle(color, (2.1f - 0.35f * i) * u, at(3.5f + i * 5.6f, 6f + row * 6f))
        WeatherMark.WIND -> {
            line(2f, 9f, 13f, 9f)
            arc(13f, 6f, 3f, -180f, 270f)
            line(2f, 13.5f, 19f, 13.5f)
            arc(19f, 16.5f, 3f, -90f, 230f)
            line(2f, 18f, 11f, 18f)
        }
        WeatherMark.MOON -> {
            val moon =
                Path().apply {
                    moveTo(9 * u, 3 * u)
                    cubicTo(6 * u, 12 * u, 12 * u, 18 * u, 21 * u, 15 * u)
                    cubicTo(18 * u, 23 * u, 7 * u, 23 * u, 3.5f * u, 15 * u)
                    cubicTo(1.5f * u, 9.5f * u, 4.5f * u, 4.5f * u, 9 * u, 3 * u)
                    close()
                }
            drawPath(moon, color)
        }
        WeatherMark.SUNRISE, WeatherMark.SUNSET -> {
            line(2f, 20.5f, 22f, 20.5f)
            arc(12f, 16.5f, 4.4f, -180f, 180f)
            line(2.6f, 16.5f, 4.2f, 16.5f)
            line(19.8f, 16.5f, 21.4f, 16.5f)
            line(5.6f, 10f, 6.8f, 11.2f)
            line(18.4f, 10f, 17.2f, 11.2f)
            val up = what == WeatherMark.SUNRISE
            line(12f, 2.5f, 12f, 8f)
            line(12f, if (up) 2.5f else 8f, 9.6f, if (up) 4.9f else 5.6f)
            line(12f, if (up) 2.5f else 8f, 14.4f, if (up) 4.9f else 5.6f)
        }
        WeatherMark.UV -> {
            drawCircle(color, 4.6f * u, at(12f, 12f))
            rays(12f, 12f, 8f, 10.4f, 0, 7)
        }
        WeatherMark.FEELS -> {
            arc(12f, 17.5f, 4.3f, -55f, 290f)
            line(9.6f, 14f, 9.6f, 4.4f)
            line(14.4f, 14f, 14.4f, 4.4f)
            arc(12f, 4.4f, 2.4f, -180f, 180f)
            line(12f, 9f, 12f, 16f)
            drawCircle(color, 2.2f * u, at(12f, 17.5f))
        }
        WeatherMark.USUAL -> {
            line(3f, 3f, 3f, 21f)
            line(3f, 21f, 21f, 21f)
            line(6.5f, 15f, 11f, 10f)
            line(11f, 10f, 14.5f, 13f)
            line(14.5f, 13f, 20.5f, 5.5f)
        }
        WeatherMark.RAIN -> {
            val drop =
                Path().apply {
                    moveTo(12 * u, 2 * u)
                    cubicTo(14 * u, 6.5f * u, 19 * u, 10.5f * u, 19 * u, 15.2f * u)
                    cubicTo(19 * u, 24 * u, 5 * u, 24 * u, 5 * u, 15.2f * u)
                    cubicTo(5 * u, 10.5f * u, 10 * u, 6.5f * u, 12 * u, 2 * u)
                    close()
                }
            drawPath(drop, color)
        }
        WeatherMark.SIGHT -> {
            val eye =
                Path().apply {
                    moveTo(1.5f * u, 12 * u)
                    cubicTo(6 * u, 4 * u, 18 * u, 4 * u, 22.5f * u, 12 * u)
                    cubicTo(18 * u, 20 * u, 6 * u, 20 * u, 1.5f * u, 12 * u)
                    close()
                }
            drawPath(eye, color, style = pen)
            drawCircle(color, 3.6f * u, at(12f, 12f))
        }
        WeatherMark.HUMIDITY ->
            for (row in 0..2) {
                val y = 6f + row * 6
                val wave =
                    Path().apply {
                        moveTo(2 * u, y * u)
                        cubicTo(6 * u, (y - 3.4f) * u, 8.5f * u, (y - 3.4f) * u, 12 * u, y * u)
                        cubicTo(15.5f * u, (y + 3.4f) * u, 18 * u, (y + 3.4f) * u, 22 * u, y * u)
                    }
                drawPath(wave, color, style = pen)
            }
        WeatherMark.PRESSURE -> {
            drawCircle(color, 9.6f * u, at(12f, 12f), style = pen)
            line(12f, 12f, 15.6f, 7.6f)
            drawCircle(color, 2f * u, at(12f, 12f))
        }
    }
}

/** The dial of the pressure, open at the bottom, with a mark where it is now. */
internal fun DrawScope.gauge(pressure: Double) {
    val r = size.width / 2
    val part = ((pressure - 960) / 100).toFloat().coerceIn(0f, 1f)
    val count = 45
    for (i in 0..count) {
        val way = Math.toRadians(135.0 + 270.0 * i / count)
        val to = Offset(cos(way).toFloat(), sin(way).toFloat())
        val far = kotlin.math.abs(i / count.toFloat() - part)
        drawLine(
            Color.White.copy(alpha = if (far < 0.12f) 0.75f - far * 3 else 0.3f),
            center + to * (r * 0.8f),
            center + to * (r * 0.95f),
            1.6.dp.toPx(),
        )
    }
    val way = Math.toRadians(135.0 + 270.0 * part)
    val to = Offset(cos(way).toFloat(), sin(way).toFloat())
    drawLine(Color.White, center + to * (r * 0.73f), center + to * (r * 0.97f), 4.dp.toPx(), StrokeCap.Round)
}
