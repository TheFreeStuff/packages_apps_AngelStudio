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
internal fun Modifier.pageGlass(): Modifier {
    val dark = AngelTheme.colors.isDark
    return height(48.dp)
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
    onClick: () -> Unit,
) {
    Box(
        Modifier.width(48.dp)
            .pageGlass()
            .then(if (color == Color.Unspecified) Modifier else Modifier.background(color))
            .semantics { contentDescription = name }
            .clickable(role = Role.Button, onClick = onClick),
        Alignment.Center,
    ) {
        PageMark(sign, ink)
    }
}

internal enum class PageSign { BACK, BIN, CALENDAR, CROSS, FLAG, LIST, PIN, PLUS, SEARCH, SHARE, TICK, UNDO, WRITE }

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
        PageSign.BACK -> line(13.5f, 4f, 7f, 11f, 13.5f, 18f)
        PageSign.CROSS -> { line(6f, 6f, 16f, 16f); line(16f, 6f, 6f, 16f) }
        PageSign.PLUS -> { line(11f, 4f, 11f, 18f); line(4f, 11f, 18f, 11f) }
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
            drawCircle(color, 2.4f * u, Offset(5f * u, 6.5f * u), style = stroke)
            drawCircle(color, 2.4f * u, Offset(5f * u, 15.5f * u), style = stroke)
            line(11f, 6.5f, 19.5f, 6.5f)
            line(11f, 15.5f, 19.5f, 15.5f)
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
        }
        PageSign.PIN -> {
            line(7f, 3.5f, 15f, 3.5f)
            line(8.5f, 3.5f, 8f, 9.5f, 5f, 13f, 17f, 13f, 14f, 9.5f, 13.5f, 3.5f)
            line(11f, 13f, 11f, 19f)
        }
    }
}
