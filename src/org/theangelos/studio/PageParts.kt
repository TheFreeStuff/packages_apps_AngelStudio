/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.theangelos.ui.theme.AngelTheme

internal val pageGround: Color
    @Composable get() = if (AngelTheme.colors.isDark) Color.Black else Color(0xFFF2F2F7)

internal val pagePaper: Color
    @Composable get() = if (AngelTheme.colors.isDark) Color(0xFF1C1C1E) else Color.White

internal val pageLine: Color
    @Composable get() = AngelTheme.colors.textPrimary.copy(alpha = 0.14f)

@Composable
internal fun Modifier.pageGlass(size: Int = 50): Modifier {
    val dark = AngelTheme.colors.isDark
    return height(size.dp)
        .clip(CircleShape)
        .background(if (dark) Color(0xF01F1F22) else Color(0xF5FAFAFC))
        .border(0.7.dp, if (dark) Color.White.copy(alpha = 0.19f) else Color.Black.copy(alpha = 0.08f), CircleShape)
}

@Composable
internal fun PageRound(
    sign: PageSign,
    name: String,
    color: Color = Color.Unspecified,
    ink: Color = AngelTheme.colors.textPrimary,
    size: Int = 50,
    onClick: () -> Unit,
) {
    Box(
        Modifier.width(size.dp)
            .pageGlass(size)
            .then(if (color == Color.Unspecified) Modifier else Modifier.background(color))
            .semantics { contentDescription = name }
            .clickable(role = Role.Button, onClick = onClick),
        Alignment.Center,
    ) {
        PageMark(sign, ink)
    }
}

internal enum class PageSign {
    ALARM, BACK, BELL, BIN, CALENDAR, CHEVRON, CLOCK, CROSS, DOWN, FLAG, FOLDER, FOLDER_ADD, HASH, LIST, LIST_ADD, MORE, PIN, PLUS, REPEAT, ROWS, UP_DOWN,
    INFO, SEARCH, SHARE, TICK, TRAY, UNDO, WRITE,
}

@Composable
internal fun PageMark(sign: PageSign, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(22.dp)) { draw(sign, color) }
}

private fun DrawScope.draw(sign: PageSign, color: Color) {
    val u = size.width / 22
    val thick = 1.9f * u
    fun line(vararg at: Float) {
        for (i in 0..at.size - 4 step 2) {
            drawLine(color, Offset(at[i] * u, at[i + 1] * u), Offset(at[i + 2] * u, at[i + 3] * u), thick, StrokeCap.Round)
        }
    }
    val stroke = Stroke(thick, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
    fun shape(build: androidx.compose.ui.graphics.Path.() -> Unit) =
        drawPath(androidx.compose.ui.graphics.Path().apply(build), color, style = stroke)
    when (sign) {
        PageSign.CLOCK,
        PageSign.ALARM -> {
            val low = if (sign == PageSign.ALARM) 1f else 0f
            drawCircle(color, (8f - low) * u, Offset(11f * u, (11f + low) * u), style = stroke)
            line(11f, 6.8f + low * 1.4f, 11f, 11f + low, 7.8f, 11f + low)
            if (sign == PageSign.ALARM) {
                line(2.4f, 6f, 5.6f, 3f)
                line(19.6f, 6f, 16.4f, 3f)
                line(6f, 17.4f, 4.6f, 19.4f)
                line(16f, 17.4f, 17.4f, 19.4f)
            }
        }
        PageSign.MORE -> for (x in listOf(4.4f, 11f, 17.6f)) drawCircle(color, 1.6f * u, Offset(x * u, 11f * u))
        PageSign.ROWS ->
            for (y in listOf(5.2f, 11f, 16.8f)) {
                drawCircle(color, 1.4f * u, Offset(3.2f * u, y * u))
                line(7.6f, y, 19.6f, y)
            }
        PageSign.TRAY ->
            shape {
                moveTo(2 * u, 12 * u)
                lineTo(5 * u, 5.6f * u)
                quadraticTo(5.6f * u, 4.4f * u, 7 * u, 4.4f * u)
                lineTo(15 * u, 4.4f * u)
                quadraticTo(16.4f * u, 4.4f * u, 17 * u, 5.6f * u)
                lineTo(20 * u, 12 * u)
                lineTo(20 * u, 15.6f * u)
                quadraticTo(20 * u, 18 * u, 17.6f * u, 18 * u)
                lineTo(4.4f * u, 18 * u)
                quadraticTo(2 * u, 18 * u, 2 * u, 15.6f * u)
                close()
                moveTo(2 * u, 12 * u)
                lineTo(7 * u, 12 * u)
                quadraticTo(7.6f * u, 14.6f * u, 11 * u, 14.6f * u)
                quadraticTo(14.4f * u, 14.6f * u, 15 * u, 12 * u)
                lineTo(20 * u, 12 * u)
            }
        PageSign.LIST_ADD -> {
            shape {
                moveTo(11 * u, 18.4f * u)
                lineTo(5.4f * u, 18.4f * u)
                quadraticTo(2.6f * u, 18.4f * u, 2.6f * u, 15.6f * u)
                lineTo(2.6f * u, 6 * u)
                quadraticTo(2.6f * u, 3.2f * u, 5.4f * u, 3.2f * u)
                lineTo(16.2f * u, 3.2f * u)
                quadraticTo(19 * u, 3.2f * u, 19 * u, 6 * u)
                lineTo(19 * u, 9.6f * u)
            }
            drawCircle(color, 1.5f * u, Offset(6.8f * u, 7.8f * u))
            drawCircle(color, 1.1f * u, Offset(6.8f * u, 13.6f * u), style = stroke)
            line(10.6f, 7.8f, 14.8f, 7.8f)
            line(16.8f, 13f, 16.8f, 20f)
            line(13.3f, 16.5f, 20.3f, 16.5f)
        }
        PageSign.INFO -> {
            drawCircle(color, 8.4f * u, Offset(11f * u, 11f * u), style = stroke)
            drawCircle(color, 1.3f * u, Offset(11f * u, 7.2f * u))
            line(9.8f, 10.2f, 11.2f, 10.2f, 11.2f, 15f)
            line(9.4f, 15f, 13f, 15f)
        }
        PageSign.REPEAT -> {
            line(4f, 11f, 4f, 9.2f)
            shape {
                moveTo(4 * u, 9.6f * u)
                quadraticTo(4 * u, 7 * u, 6.8f * u, 7 * u)
                lineTo(18 * u, 7 * u)
                moveTo(18 * u, 12.4f * u)
                quadraticTo(18 * u, 15 * u, 15.2f * u, 15 * u)
                lineTo(4 * u, 15 * u)
            }
            line(15.4f, 4.2f, 18.2f, 7f, 15.4f, 9.8f)
            line(6.6f, 12.2f, 3.8f, 15f, 6.6f, 17.8f)
        }
        PageSign.UP_DOWN -> {
            line(6.6f, 8.6f, 11f, 4f, 15.4f, 8.6f)
            line(6.6f, 13.4f, 11f, 18f, 15.4f, 13.4f)
        }
        PageSign.BELL -> {
            shape {
                moveTo(4 * u, 15.6f * u)
                quadraticTo(6 * u, 13.6f * u, 6 * u, 9.4f * u)
                quadraticTo(6 * u, 4.2f * u, 11 * u, 4.2f * u)
                quadraticTo(16 * u, 4.2f * u, 16 * u, 9.4f * u)
                quadraticTo(16 * u, 13.6f * u, 18 * u, 15.6f * u)
                close()
            }
            line(9.2f, 18.4f, 12.8f, 18.4f)
        }
        PageSign.BACK -> line(13.5f, 4f, 7f, 11f, 13.5f, 18f)
        PageSign.CHEVRON -> line(8.5f, 4.5f, 14.5f, 11f, 8.5f, 17.5f)
        PageSign.DOWN -> line(4.5f, 8.5f, 11f, 14.5f, 17.5f, 8.5f)
        PageSign.FOLDER,
        PageSign.FOLDER_ADD -> {
            val more = sign == PageSign.FOLDER_ADD
            shape {
                if (more) moveTo(13.4f * u, 5.4f * u) else moveTo(18f * u, 5.4f * u)
                lineTo(9.6f * u, 5.4f * u)
                lineTo(8.2f * u, 3.8f * u)
                lineTo(3.6f * u, 3.8f * u)
                quadraticTo(1.2f * u, 3.8f * u, 1.2f * u, 6.2f * u)
                lineTo(1.2f * u, 15.8f * u)
                quadraticTo(1.2f * u, 18.2f * u, 3.6f * u, 18.2f * u)
                lineTo(18.4f * u, 18.2f * u)
                quadraticTo(20.8f * u, 18.2f * u, 20.8f * u, 15.8f * u)
                lineTo(20.8f * u, (if (more) 12.6f else 7.8f) * u)
                if (!more) quadraticTo(20.8f * u, 5.4f * u, 18f * u, 5.4f * u)
            }
            line(1.4f, 9f, if (more) 12.4f else 20.6f, 9f)
            if (more) {
                line(18.6f, 2.4f, 18.6f, 9.6f)
                line(15f, 6f, 22.2f, 6f)
            }
        }
        PageSign.CROSS -> { line(6f, 6f, 16f, 16f); line(16f, 6f, 6f, 16f) }
        PageSign.PLUS -> { line(11f, 4f, 11f, 18f); line(4f, 11f, 18f, 11f) }
        PageSign.HASH -> {
            line(9f, 3.5f, 7f, 18.5f)
            line(15f, 3.5f, 13f, 18.5f)
            line(4.5f, 8.2f, 18f, 8.2f)
            line(4f, 13.8f, 17.5f, 13.8f)
        }
        PageSign.FLAG -> {
            line(5.5f, 3f, 5.5f, 19.5f)
            line(5.5f, 4f, 17f, 4f, 14f, 8.2f, 17f, 12.4f, 5.5f, 12.4f)
        }
        PageSign.CALENDAR -> {
            line(4f, 5.5f, 18f, 5.5f, 18f, 18f, 4f, 18f, 4f, 5.5f)
            line(4f, 9.5f, 18f, 9.5f)
            line(8f, 3.2f, 8f, 6f)
            line(14f, 3.2f, 14f, 6f)
        }
        PageSign.TICK -> line(4.5f, 11.8f, 9f, 16.3f, 17.5f, 6f)
        PageSign.SEARCH -> {
            drawCircle(color, 5.8f * u, Offset(9.5f * u, 9.5f * u), style = stroke)
            line(14f, 14f, 18.2f, 18.2f)
        }
        PageSign.LIST -> {
            for (y in listOf(5f, 11f, 17f)) {
                drawCircle(color, 1.25f * u, Offset(3.4f * u, y * u))
                line(7.6f, y, 19.8f, y)
            }
        }
        PageSign.WRITE -> {
            shape {
                moveTo(11 * u, 4.5f * u)
                lineTo(6.5f * u, 4.5f * u)
                quadraticTo(3.5f * u, 4.5f * u, 3.5f * u, 7.5f * u)
                lineTo(3.5f * u, 15.5f * u)
                quadraticTo(3.5f * u, 18.5f * u, 6.5f * u, 18.5f * u)
                lineTo(14.5f * u, 18.5f * u)
                quadraticTo(17.5f * u, 18.5f * u, 17.5f * u, 15.5f * u)
                lineTo(17.5f * u, 11 * u)
            }
            line(9f, 13f, 18.6f, 3.4f)
        }
        PageSign.SHARE -> {
            line(11f, 13f, 11f, 2.6f)
            line(7.4f, 5.8f, 11f, 2.4f, 14.6f, 5.8f)
            shape {
                moveTo(7.5f * u, 9 * u)
                lineTo(5 * u, 9 * u)
                lineTo(5 * u, 19 * u)
                lineTo(17 * u, 19 * u)
                lineTo(17 * u, 9 * u)
                lineTo(14.5f * u, 9 * u)
            }
        }
        PageSign.UNDO -> {
            line(8f, 4.5f, 4f, 8.5f, 8f, 12.5f)
            shape {
                moveTo(4 * u, 8.5f * u)
                lineTo(12.5f * u, 8.5f * u)
                cubicTo(19 * u, 8.5f * u, 19 * u, 17.5f * u, 12.5f * u, 17.5f * u)
                lineTo(9 * u, 17.5f * u)
            }
        }
        PageSign.BIN -> {
            line(3.5f, 5.5f, 18.5f, 5.5f)
            line(8.5f, 5.5f, 8.5f, 3f, 13.5f, 3f, 13.5f, 5.5f)
            line(5.2f, 5.5f, 6.2f, 19f, 15.8f, 19f, 16.8f, 5.5f)
            line(9f, 9f, 9.2f, 15.6f)
            line(13f, 9f, 12.8f, 15.6f)
        }
        PageSign.PIN -> {
            line(7f, 3.5f, 15f, 3.5f)
            line(8.5f, 3.5f, 8f, 9.5f, 5f, 13f, 17f, 13f, 14f, 9.5f, 13.5f, 3.5f)
            line(11f, 13f, 11f, 19f)
        }
    }
}
