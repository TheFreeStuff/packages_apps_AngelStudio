/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import kotlin.math.hypot

internal enum class Tool { PEN, LINER, MARKER, ERASER, PENCIL }

internal enum class Outline { NONE, SQUARE, CIRCLE, ARROW }

/** What is drawn with one movement of the finger, in the pixels of the picture. */
internal class Mark(
    val tool: Tool,
    val color: Int,
    val points: List<Offset>,
    val figure: Outline = Outline.NONE,
) {
    fun moved(by: Offset) = Mark(tool, color, points.map { it + by }, figure)

    val bounds: RectF
        get() =
            RectF(points.minOf { it.x }, points.minOf { it.y }, points.maxOf { it.x }, points.maxOf { it.y })

    fun touches(at: Offset, reach: Float): Boolean {
        if (figure != Outline.NONE) {
            val room = bounds
            room.inset(-reach, -reach)
            return room.contains(at.x, at.y)
        }
        if (points.size == 1) return (points[0] - at).getDistance() < reach
        return points.zipWithNext().any { (a, b) -> away(at, a, b) < reach }
    }

    private fun away(p: Offset, a: Offset, b: Offset): Float {
        val along = b - a
        val long = along.getDistanceSquared()
        if (long == 0f) return (p - a).getDistance()
        val t = (((p.x - a.x) * along.x + (p.y - a.y) * along.y) / long).coerceIn(0f, 1f)
        return hypot(p.x - a.x - t * along.x, p.y - a.y - t * along.y)
    }
}

/** A screenshot while it is being looked at: what is cut from it and what is drawn over it. */
internal class Shot(val picture: Bitmap) {
    private class Step(val marks: List<Mark>, val cut: RectF)

    val whole = RectF(0f, 0f, picture.width.toFloat(), picture.height.toFloat())

    /** How wide a point of the screen is in the picture. */
    val point = picture.width / 393f

    var cut by mutableStateOf(RectF(whole))
    var marks by mutableStateOf(emptyList<Mark>())
    private val past = mutableStateListOf<Step>()
    private val future = mutableStateListOf<Step>()

    val canUndo
        get() = past.isNotEmpty()

    val canRedo
        get() = future.isNotEmpty()

    val changed
        get() = marks.isNotEmpty() || cut != whole

    /** What there is now can be come back to. */
    fun remember() {
        past += Step(marks, RectF(cut))
        future.clear()
    }

    fun undo() = go(past, future)

    fun redo() = go(future, past)

    private fun go(from: MutableList<Step>, to: MutableList<Step>) {
        val step = from.removeLastOrNull() ?: return
        to += Step(marks, RectF(cut))
        marks = step.marks
        cut = RectF(step.cut)
    }

    /** The picture as it is left. */
    fun render(): Bitmap {
        val wide = cut.width().toInt().coerceAtLeast(1)
        val tall = cut.height().toInt().coerceAtLeast(1)
        val result = Bitmap.createBitmap(wide, tall, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.translate(-cut.left, -cut.top)
        canvas.drawBitmap(picture, 0f, 0f, null)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        marks.forEach { draw(canvas, it, paint) }
        return result
    }

    fun draw(canvas: Canvas, mark: Mark, paint: Paint) {
        paint.style = Paint.Style.STROKE
        paint.strokeJoin = Paint.Join.ROUND
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = mark.color
        paint.blendMode = BlendMode.SRC_OVER
        val path = Path()
        if (mark.figure != Outline.NONE) {
            paint.strokeWidth = 4 * point
            val from = mark.points.first()
            val to = mark.points.last()
            when (mark.figure) {
                Outline.SQUARE -> path.addRoundRect(mark.bounds, 4 * point, 4 * point, Path.Direction.CW)
                Outline.CIRCLE -> path.addOval(mark.bounds, Path.Direction.CW)
                else -> {
                    path.moveTo(from.x, from.y)
                    path.lineTo(to.x, to.y)
                    val back = (from - to) / (from - to).getDistance().coerceAtLeast(1f) * (18 * point)
                    for (side in listOf(-0.7f, 0.7f)) {
                        path.moveTo(to.x, to.y)
                        path.lineTo(to.x + back.x - back.y * side, to.y + back.y + back.x * side)
                    }
                }
            }
            canvas.drawPath(path, paint)
            return
        }
        paint.strokeWidth =
            point *
                when (mark.tool) {
                    Tool.PEN -> 6f
                    Tool.LINER -> 3f
                    Tool.MARKER -> 18f
                    else -> 4f
                }
        when (mark.tool) {
            Tool.MARKER -> {
                paint.strokeCap = Paint.Cap.SQUARE
                paint.blendMode = BlendMode.MULTIPLY
                paint.alpha = 190
            }
            Tool.PENCIL -> paint.alpha = 170
            else -> {}
        }
        val points = mark.points
        path.moveTo(points[0].x, points[0].y)
        if (points.size == 1) path.lineTo(points[0].x + 0.1f, points[0].y)
        for (i in 1 until points.size) {
            // The line goes through the middles, so that it has no corners.
            val middle = (points[i - 1] + points[i]) / 2f
            path.quadTo(points[i - 1].x, points[i - 1].y, middle.x, middle.y)
        }
        path.lineTo(points.last().x, points.last().y)
        canvas.drawPath(path, paint)
    }
}
