/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import org.theangelos.ui.theme.contentColorOn

/** The little drawing over the door of each room, made of a few strokes on a 24 by 24 canvas. */
@Composable
internal fun RoomSign(room: Room, modifier: Modifier = Modifier) {
    val ink = contentColorOn(room.pigment)
    Canvas(modifier) { scale(size.width / 24f, Offset.Zero) { sign(room, ink) } }
}

private fun DrawScope.sign(room: Room, ink: Color) {
    val line = Stroke(1.9f, cap = StrokeCap.Round)
    val faint = ink.copy(alpha = 0.45f)
    fun dot(x: Float, y: Float, radius: Float, color: Color = ink) =
        drawCircle(color, radius, Offset(x, y))
    fun box(x: Float, y: Float, w: Float, h: Float, corner: Float, color: Color = ink) =
        drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(corner))
    fun stroke(x1: Float, y1: Float, x2: Float, y2: Float) =
        drawLine(ink, Offset(x1, y1), Offset(x2, y2), line.width, StrokeCap.Round)
    fun trace(build: Path.() -> Unit) = drawPath(Path().apply(build), ink, style = line)

    when (room) {
        // Three dabs being mixed.
        Room.COLOR -> {
            dot(12f, 8f, 4.6f, faint)
            dot(8.4f, 14.6f, 4.6f, faint)
            dot(15.6f, 14.6f, 4.6f)
        }
        // A drop of oil.
        Room.MATERIAL ->
            drawPath(
                Path().apply {
                    moveTo(12f, 3f)
                    cubicTo(14f, 7f, 18f, 10f, 18f, 14.6f)
                    cubicTo(18f, 18.2f, 15.4f, 20.6f, 12f, 20.6f)
                    cubicTo(8.6f, 20.6f, 6f, 18.2f, 6f, 14.6f)
                    cubicTo(6f, 10f, 10f, 7f, 12f, 3f)
                    close()
                },
                ink,
            )
        // Two plaques and two pillars.
        Room.PANEL -> {
            box(3.5f, 5f, 8f, 6f, 2f)
            box(3.5f, 13f, 8f, 6f, 2f, faint)
            box(13.5f, 5f, 3f, 14f, 1.5f)
            box(18f, 5f, 3f, 14f, 1.5f, faint)
        }
        Room.TILES ->
            for (row in 0..2) for (column in 0..2) {
                val lit = (row + column) % 2 == 0
                dot(5.6f + column * 6.4f, 5.6f + row * 6.4f, 2.4f, if (lit) ink else faint)
            }
        // A capital A with its serifs.
        Room.TYPE -> {
            stroke(12f, 4.5f, 6.4f, 19f)
            stroke(12f, 4.5f, 17.6f, 19f)
            stroke(8.6f, 14f, 15.4f, 14f)
            stroke(4.6f, 19f, 8.2f, 19f)
            stroke(15.8f, 19f, 19.4f, 19f)
        }
        Room.LOCK -> {
            trace {
                moveTo(8f, 11f)
                lineTo(8f, 8.4f)
                cubicTo(8f, 3f, 16f, 3f, 16f, 8.4f)
                lineTo(16f, 11f)
            }
            box(5.5f, 11f, 13f, 9f, 2.4f)
        }
        // A pebble inside a square.
        Room.SHAPE -> {
            drawRoundRect(ink, Offset(4f, 4f), Size(16f, 16f), CornerRadius(3f), line)
            dot(12f, 12f, 5f)
        }
        Room.NOTICES -> {
            box(3.5f, 5f, 17f, 6f, 2.4f)
            box(3.5f, 13f, 17f, 6f, 2.4f, faint)
        }
        Room.HOME -> {
            trace {
                moveTo(4f, 11.6f)
                lineTo(12f, 4.6f)
                lineTo(20f, 11.6f)
            }
            box(6.4f, 12f, 11.2f, 8f, 1.6f)
        }
        // A screen with only its two edges drawn in.
        Room.BARS -> {
            drawRoundRect(ink, Offset(6f, 3.4f), Size(12f, 17.2f), CornerRadius(3f), line)
            stroke(9.4f, 6.8f, 14.6f, 6.8f)
            stroke(10.4f, 17.2f, 13.6f, 17.2f)
        }
    }
}
