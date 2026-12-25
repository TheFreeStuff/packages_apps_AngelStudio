/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.text.format.DateFormat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import org.theangelos.ui.components.AngelText

/** What the hours and the days tell about. */
internal enum class Outlook(val title: Int) {
    CONDITIONS(R.string.weather_conditions),
    RAIN(R.string.weather_precipitation),
    WIND(R.string.weather_wind),
}

// Measured on the real one, whose screen is 402 points wide.
private val Pitch = 55.5.dp
private val High = 174.dp
private val Tall = 47.7.dp
private val Ground = Color(0x33102A50)
private const val HOUR = 3_600_000L

private fun Modifier.card() = clip(RoundedCornerShape(22.dp)).background(Ground)

private val isAmerican
    get() = Locale.getDefault().country == "US"

private fun pace(kilometres: Double) = (if (isAmerican) kilometres * 0.6214 else kilometres).roundToInt()

private val paceName
    get() = if (isAmerican) "mph" else "km/h"

/** One sentence about what comes. The real one only has it in the English of the United States. */
@Composable
internal fun Highlights(sky: Sky) {
    if (Locale.getDefault() != Locale.US) return
    val now = System.currentTimeMillis()
    val next = sky.hours.filter { it.at + HOUR > now }.take(48)
    val from = next.indexOfFirst { isWet(it.code) && it.rain >= 30 }
    val text: String
    val code: Int
    fun part(at: Long): String {
        val calendar = java.util.Calendar.getInstance(sky.zone)
        val today = calendar.apply { timeInMillis = now }[java.util.Calendar.DAY_OF_YEAR]
        calendar.timeInMillis = at
        val day = if (calendar[java.util.Calendar.DAY_OF_YEAR] == today) "this" else "tomorrow"
        val hour = calendar[java.util.Calendar.HOUR_OF_DAY]
        return when {
            hour < 12 -> "$day morning"
            hour < 18 -> "$day afternoon"
            day == "this" && hour >= 21 -> "tonight"
            else -> "$day evening"
        }
    }
    if (from >= 0) {
        val wet = next.drop(from).takeWhile { isWet(it.code) }
        val what = if (wet.any { it.code in 71..77 }) "snow" else if (wet.all { it.water < 1 }) "light rain" else "rain"
        val start = part(wet.first().at)
        val end = part(wet.last().at)
        code = wet.first().code
        text =
            if (start == end) "Scattered $what ${if (start.startsWith("this ")) "in the " + start.removePrefix("this ") else start}."
            else "Scattered $what from $start through $end."
    } else {
        val high = next.maxOf { it.degrees }
        code = next.first().code
        text = "No rain expected through ${part(next.last().at)}. Highs near ${skyDegrees(high)}."
    }
    Column(Modifier.fillMaxWidth().card().padding(horizontal = 15.dp, vertical = 12.dp)) {
        AngelText("Highlights", color = Color.White, size = 17.sp, weight = FontWeight.SemiBold)
        Row(Modifier.padding(top = 7.dp)) {
            Canvas(Modifier.padding(top = 1.dp).size(20.dp)) { paintSky(code, true) }
            AngelText(text, Modifier.padding(start = 7.dp), Color.White, 15.sp)
        }
    }
}

/** The three views, with a drop of glass under the one that is seen. */
@Composable
private fun Choice(view: Outlook, onView: (Outlook) -> Unit) {
    val at by animateFloatAsState(view.ordinal.toFloat(), spring(0.8f, 420f), label = "view")
    Box(Modifier.size(128.dp, 32.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.13f))) {
        Box(
            Modifier.offset(3.dp + 40.dp * at, 3.dp)
                .size(42.dp, 26.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.2f))
        )
        for (one in Outlook.entries) {
            val name = stringResource(one.title)
            Box(
                Modifier.offset(3.dp + 40.dp * one.ordinal)
                    .size(42.dp, 32.dp)
                    .selectable(one == view, null, null, role = Role.Tab) { onView(one) }
                    .semantics { contentDescription = name },
                Alignment.Center,
            ) {
                Canvas(Modifier.size(20.dp)) {
                    when (one) {
                        Outlook.CONDITIONS -> clouds()
                        Outlook.RAIN -> drop(Color.White, Offset(size.width / 2, size.height / 2), 15.dp.toPx())
                        Outlook.WIND -> gale()
                    }
                }
            }
        }
    }
}

private fun DrawScope.cloud(color: Color, left: Float, bottom: Float, wide: Float) {
    val high = wide * 0.36f
    val path = Path()
    path.addRoundRect(
        androidx.compose.ui.geometry.RoundRect(left, bottom - high, left + wide, bottom, CornerRadius(high / 2))
    )
    fun ball(x: Float, y: Float, r: Float) =
        path.addOval(androidx.compose.ui.geometry.Rect(Offset(left + wide * x, bottom - wide * y), wide * r))
    ball(0.40f, 0.36f, 0.25f)
    ball(0.68f, 0.30f, 0.18f)
    drawPath(path, color)
}

private fun DrawScope.clouds() {
    val u = size.width / 20
    // Behind it, what is seen of the sun.
    val sun = Offset(13.6f * u, 7.4f * u)
    drawCircle(Sun, 3.6f * u, sun)
    for (i in 0 until 8) {
        val way = Math.PI * i / 4
        val to = Offset(kotlin.math.cos(way).toFloat(), kotlin.math.sin(way).toFloat())
        drawLine(Sun, sun + to * (5.2f * u), sun + to * (6.5f * u), 1.1f * u, StrokeCap.Round)
    }
    cloud(Color.White, 0.6f * u, 15.6f * u, 15.5f * u)
}

/** A drop of water with its middle in [at]. */
private fun DrawScope.drop(color: Color, at: Offset, high: Float) {
    val r = high * 0.34f
    val y = at.y + high / 2 - r
    val path =
        Path().apply {
            moveTo(at.x, at.y - high / 2)
            cubicTo(at.x + r * 0.35f, y - r * 1.25f, at.x + r, y - r * 0.75f, at.x + r, y)
            arcTo(androidx.compose.ui.geometry.Rect(Offset(at.x, y), r), 0f, 180f, false)
            cubicTo(at.x - r, y - r * 0.75f, at.x - r * 0.35f, y - r * 1.25f, at.x, at.y - high / 2)
            close()
        }
    drawPath(path, color)
}

private fun DrawScope.gale() {
    val u = size.width / 20
    val pen = Stroke(1.3f * u, cap = StrokeCap.Round)
    fun line(y: Float, from: Float, to: Float, r: Float, up: Boolean) {
        val path =
            Path().apply {
                moveTo(from * u, y * u)
                lineTo(to * u, y * u)
                val middle = if (up) y - r else y + r
                arcTo(
                    androidx.compose.ui.geometry.Rect(Offset(to * u, middle * u), r * u),
                    if (up) 90f else -90f,
                    if (up) -230f else 230f,
                    false,
                )
            }
        drawPath(path, Color.White, style = pen)
    }
    line(8.2f, 3f, 10.5f, 1.9f, true)
    line(10.4f, 1.6f, 15.6f, 2.1f, true)
    line(12.6f, 4f, 11.6f, 1.8f, false)
}

@Composable
internal fun Hourly(sky: Sky, view: Outlook, onView: (Outlook) -> Unit) {
    val context = LocalContext.current
    val now = System.currentTimeMillis()
    val start = sky.hours.indexOfLast { it.at <= now }.coerceAtLeast(0)
    val whole = DateFormat.is24HourFormat(context)
    val shape = remember(sky, whole) { SimpleDateFormat(if (whole) "HH" else "h", Locale.getDefault()).apply { timeZone = sky.zone } }
    val half = remember(sky) { SimpleDateFormat("a", Locale.getDefault()).apply { timeZone = sky.zone } }
    val clock = clock(sky.zone)
    // The hour at which the sun comes and goes has a place of its own.
    val turns = sky.days.flatMap { listOf(it.sunrise to true, it.sunset to false) }
    val hours = sky.hours.subList(start, minOf(start + 25, sky.hours.size))
    /** Each place: the hour it tells, or the turn of the sun that comes after it. */
    val places = hours.flatMap { hour ->
        listOf(hour to null) + turns.filter { (at, _) -> at > now && at > hour.at && at <= hour.at + HOUR }.map { hour to it }
    }
    Box(Modifier.fillMaxWidth().height(High).card()) {
        Column(Modifier.padding(start = 15.dp, top = 11.dp)) {
            AngelText(stringResource(view.title), color = Color.White, size = 17.sp, weight = FontWeight.SemiBold, maxLines = 1)
            AngelText(
                when (view) {
                    Outlook.CONDITIONS -> stringResource(R.string.weather_unit, if (isAmerican) "°F" else "°C")
                    Outlook.RAIN -> stringResource(R.string.weather_rain_about)
                    Outlook.WIND -> stringResource(R.string.weather_wind_about, paceName)
                },
                color = Soft,
                size = 13.sp,
                maxLines = 1,
            )
        }
        Box(Modifier.fillMaxSize().horizontalScroll(rememberScrollState())) {
            if (view == Outlook.RAIN) {
                Canvas(Modifier.size(Pitch * places.size + 8.dp, High)) {
                    val y = 143.dp.toPx()
                    drawLine(
                        Color.White.copy(alpha = 0.55f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(1.4.dp.toPx(), 2.2.dp.toPx())),
                    )
                }
            }
            if (view == Outlook.WIND) Gale(places.map { it.first }, Modifier.size(Pitch * places.size + 8.dp, High))
            Row(Modifier.padding(horizontal = 4.dp)) {
                places.forEachIndexed { i, (hour, turn) ->
                    // The long words need more, but behind the drops and the wind there is a drawing in step.
                    val place =
                        if (turn != null && view == Outlook.CONDITIONS) Modifier.padding(horizontal = 7.dp).widthIn(min = Pitch - 14.dp)
                        else Modifier.width(Pitch)
                    Column(place.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(Modifier.height(56.dp))
                        Row(Modifier.height(22.dp)) {
                            if (turn != null) AngelText(clock.format(Date(turn.first)).replace(" ", ""), color = Color.White, size = 16.sp, weight = FontWeight.SemiBold, maxLines = 1)
                            else if (i == 0) AngelText(stringResource(R.string.weather_now), color = Color.White, size = 16.sp, weight = FontWeight.SemiBold, maxLines = 1)
                            else {
                                AngelText(shape.format(Date(hour.at)), Modifier.alignByBaseline(), Color.White, 16.sp, FontWeight.SemiBold)
                                if (!whole) AngelText(half.format(Date(hour.at)).uppercase(Locale.getDefault()), Modifier.alignByBaseline(), Color.White, 12.sp, FontWeight.SemiBold)
                            }
                        }
                        if (turn != null) {
                            Turn(turn.second, view)
                        } else {
                            when (view) {
                                Outlook.CONDITIONS -> Condition(sky, hour, i == 0)
                                Outlook.RAIN -> Shower(hour)
                                Outlook.WIND -> {
                                    Spacer(Modifier.height(16.dp))
                                    AngelText(pace(if (i == 0) sky.wind else hour.wind).toString(), color = Color.White, size = 17.sp, weight = FontWeight.SemiBold)
                                    AngelText(paceName, color = Soft, size = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
        Box(Modifier.align(Alignment.TopEnd).padding(top = 16.dp, end = 15.dp)) { Choice(view, onView) }
    }
}

@Composable
private fun ColumnScope.Turn(rises: Boolean, view: Outlook) {
    Spacer(Modifier.height(15.dp))
    Canvas(Modifier.size(28.dp)) { horizon(rises) }
    Spacer(Modifier.height(when (view) { Outlook.CONDITIONS -> 19.dp; Outlook.RAIN -> 26.dp; Outlook.WIND -> 6.dp }))
    AngelText(
        stringResource(if (rises) R.string.weather_sunrise else R.string.weather_sunset),
        if (view == Outlook.CONDITIONS) Modifier else Modifier.wrapContentWidth(unbounded = true),
        color = Color.White,
        size = if (view == Outlook.CONDITIONS) 17.sp else 12.sp,
        weight = if (view == Outlook.CONDITIONS) FontWeight.Medium else FontWeight.SemiBold,
        maxLines = 1,
    )
}

@Composable
private fun ColumnScope.Condition(sky: Sky, hour: Hour, isNow: Boolean) {
    Column(Modifier.height(62.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Canvas(Modifier.size(28.dp)) {
            paintSky(if (isNow) sky.code else hour.code, if (isNow) sky.day else hour.day)
        }
        if (hour.rain >= 10 && isWet(hour.code)) AngelText(percent(hour.rain), color = Rain, size = 12.sp, weight = FontWeight.SemiBold)
    }
    AngelText(
        skyDegrees(if (isNow) sky.degrees else hour.degrees),
        Modifier.padding(start = 5.dp),
        Color.White,
        17.sp,
        FontWeight.SemiBold,
        maxLines = 1,
    )
}

/** From 0 to 1: a third for the light rain, another for the moderate and the last for the heavy. */
private fun strength(millimetres: Double): Float =
    when {
        millimetres <= 0 -> 0.0
        millimetres < 2.5 -> millimetres / 2.5 / 3
        millimetres < 7.6 -> (1 + (millimetres - 2.5) / 5.1) / 3
        else -> (2 + ((millimetres - 7.6) / 20).coerceAtMost(1.0)) / 3
    }.toFloat()

private val Water = Brush.verticalGradient(listOf(Color(0xFF46C1FF), Color(0xFF2A96F5)))

@Composable
private fun ColumnScope.Shower(hour: Hour) {
    Spacer(Modifier.height(3.dp))
    Canvas(Modifier.size(30.dp, 56.dp).clip(RoundedCornerShape(5.dp))) {
        drawRect(Color.White.copy(alpha = 0.16f))
        val full = strength(hour.water)
        if (full > 0) {
            val top = size.height * (1 - full.coerceAtLeast(0.08f))
            drawRect(Water, Offset(0f, top), Size(size.width, size.height - top))
        }
        val dots = PathEffect.dashPathEffect(floatArrayOf(1.2.dp.toPx(), 1.8.dp.toPx()))
        for (i in 1..2) {
            val y = size.height * i / 3
            drawLine(Color.White.copy(alpha = 0.5f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx(), pathEffect = dots)
        }
    }
    Spacer(Modifier.height(13.dp))
    Chance(hour.rain, 12)
}

@Composable
private fun Chance(rain: Int, size: Int, modifier: Modifier = Modifier) {
    Row(modifier, Arrangement.Center, Alignment.CenterVertically) {
        val any = rain >= 5
        if (any) {
            Canvas(Modifier.padding(end = 1.5.dp).size((size * 0.75f).dp, (size * 0.95f).dp)) {
                drop(Rain, Offset(this.size.width / 2, this.size.height / 2), this.size.height)
            }
        }
        AngelText(
            percent(if (any) (rain / 5f).roundToInt() * 5 else 0),
            color = if (any) Color.White else Soft.copy(alpha = 0.4f),
            size = size.sp,
            weight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

/** From the blue of a calm hour to the green of a breeze, and warm when it is much. */
private fun breeze(kilometres: Double): Color {
    val steps =
        listOf(8.0 to Color(0xFF1FB9D1), 20.0 to Color(0xFF0FC08A), 45.0 to Color(0xFFB4C93C), 75.0 to Color(0xFFFF8D28))
    if (kilometres <= steps[0].first) return steps[0].second
    for (i in 1 until steps.size) {
        val (to, color) = steps[i]
        val (from, before) = steps[i - 1]
        if (kilometres < to) return lerp(before, color, ((kilometres - from) / (to - from)).toFloat())
    }
    return steps.last().second
}

/** A line through all of the points without a corner in any. */
private fun Path.through(points: List<Offset>) {
    for (i in 1 until points.size) {
        val middle = (points[i - 1].x + points[i].x) / 2
        cubicTo(middle, points[i - 1].y, middle, points[i].y, points[i].x, points[i].y)
    }
}

/** The wind as a line, with the gusts as a veil over it. What is gone, until [now], is a line of dashes. */
private fun DrawScope.wind(speeds: List<Double>, gusts: List<Double>, xs: List<Float>, now: Float, pen: Float, y: (Double) -> Float) {
    val line = speeds.mapIndexed { i, it -> Offset(xs[i], y(it)) }
    val over = gusts.mapIndexed { i, it -> Offset(xs[i], y(maxOf(it, speeds[i]))) }
    val colors = speeds.map(::breeze)
    val brush = Brush.horizontalGradient(colors, xs.first(), xs.last())
    val veil =
        Path().apply {
            moveTo(over.first().x, over.first().y)
            through(over)
            lineTo(xs.last(), size.height)
            lineTo(xs.first(), size.height)
            close()
        }
    clipRect(left = now) { drawPath(veil, brush, 0.28f) }
    val under =
        Path().apply {
            moveTo(line.first().x, line.first().y)
            through(line)
            lineTo(xs.last(), size.height)
            lineTo(xs.first(), size.height)
            close()
        }
    clipRect(left = now) { drawPath(under, brush, 0.25f) }
    val path =
        Path().apply {
            moveTo(line.first().x, line.first().y)
            through(line)
        }
    if (now > 0f) {
        val dashes = PathEffect.dashPathEffect(floatArrayOf(pen * 2.3f, pen * 1.5f))
        clipRect(right = now) { drawPath(path, brush, style = Stroke(pen, pathEffect = dashes)) }
    }
    clipRect(left = now) { drawPath(path, brush, style = Stroke(pen, cap = StrokeCap.Round)) }
}

@Composable
private fun Gale(hours: List<Hour>, modifier: Modifier) {
    Canvas(modifier) {
        val pitch = Pitch.toPx()
        val side = 4.dp.toPx()
        val dashes = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))
        for (i in 1..hours.size) {
            val x = side + pitch * i
            drawLine(Color.White.copy(alpha = 0.35f), Offset(x, 57.dp.toPx()), Offset(x, size.height), 1.dp.toPx(), pathEffect = dashes)
        }
        val most = maxOf(hours.maxOf { it.gusts }, 40.0)
        val xs = hours.indices.map { side + pitch * (it + 0.5f) }
        // What there is out of the first and of the last goes on straight.
        val first = hours.first()
        val last = hours.last()
        val y = { it: Double -> size.height - (10.dp.toPx() + (it / most).toFloat() * 32.dp.toPx()) }
        wind(
            listOf(first.wind) + hours.map { it.wind } + last.wind,
            listOf(first.gusts) + hours.map { it.gusts } + last.gusts,
            listOf(0f) + xs + size.width,
            xs.first(),
            3.dp.toPx(),
            y,
        )
        val dot = Offset(xs.first(), y(first.wind))
        drawCircle(Color.Black, 4.4.dp.toPx(), dot)
        drawCircle(Color.White, 2.4.dp.toPx(), dot)
    }
}

@Composable
internal fun Daily(sky: Sky, view: Outlook) {
    val low = sky.days.minOf { it.low }
    val high = sky.days.maxOf { it.high }.coerceAtLeast(low + 1)
    val names = remember(sky) { SimpleDateFormat("EEE", Locale.getDefault()).apply { timeZone = sky.zone } }
    val now = System.currentTimeMillis()
    val windy = sky.hours.maxOfOrNull { it.gusts }?.coerceAtLeast(40.0) ?: 40.0
    Column(Modifier.fillMaxWidth().card().padding(horizontal = 15.dp)) {
        sky.days.forEachIndexed { i, day ->
            if (i > 0) Line()
            val end = sky.days.getOrNull(i + 1)?.at ?: (day.at + 24 * HOUR)
            val hours = sky.hours.filter { it.at >= day.at && it.at < end }
            Row(Modifier.height(Tall), verticalAlignment = Alignment.CenterVertically) {
                AngelText(
                    if (i == 0) stringResource(R.string.weather_today)
                    else names.format(Date(day.at)).trimEnd('.').replaceFirstChar { it.titlecase(Locale.getDefault()) },
                    Modifier.width(if (view == Outlook.WIND) 103.dp else 92.dp),
                    Color.White,
                    17.sp,
                    FontWeight.Medium,
                    maxLines = 1,
                )
                when (view) {
                    Outlook.CONDITIONS -> Warmth(sky, day, i == 0, low, high)
                    Outlook.RAIN -> {
                        Canvas(Modifier.size(100.dp, 23.dp)) { rains(hours, day, now) }
                        val any = day.water >= 0.1
                        AngelText(
                            if (isAmerican) String.format(Locale.getDefault(), if (any) "%.2f″" else "0″", day.water / 25.4)
                            else "${if (any) maxOf(1, day.water.roundToInt()) else 0} mm",
                            Modifier.weight(1f),
                            if (any) Color.White else Soft.copy(alpha = 0.45f),
                            17.sp,
                            FontWeight.Medium,
                            TextAlign.End,
                            maxLines = 1,
                        )
                        Row(Modifier.width(70.dp), Arrangement.End) { Chance(day.rain, 17) }
                    }
                    Outlook.WIND -> {
                        Canvas(Modifier.size(96.dp, 20.dp)) { winds(hours, day, now, windy) }
                        Row(Modifier.weight(1f), Arrangement.End) {
                            val least = pace(hours.minOfOrNull { it.wind } ?: 0.0)
                            val most = pace(hours.maxOfOrNull { it.wind } ?: 0.0)
                            AngelText("$least - $most ", color = Color.White, size = 17.sp, weight = FontWeight.Medium, maxLines = 1)
                            AngelText(paceName, color = Soft, size = 17.sp, weight = FontWeight.Medium, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Warmth(sky: Sky, day: Day, isToday: Boolean, low: Double, high: Double) {
    Column(Modifier.width(44.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(24.dp)) { paintSky(day.code, true) }
        if (day.rain >= 10 && isWet(day.code)) {
            AngelText(percent((day.rain / 5f).roundToInt() * 5), color = Rain, size = 12.sp, weight = FontWeight.SemiBold)
        }
    }
    AngelText(skyDegrees(day.low), Modifier.weight(1f), Soft, 17.sp, FontWeight.Medium, TextAlign.End, maxLines = 1)
    Canvas(Modifier.padding(horizontal = 9.dp).size(100.dp, 5.dp)) {
        val round = CornerRadius(size.height / 2)
        drawRoundRect(Color(0x26000000), cornerRadius = round)
        val from = ((day.low - low) / (high - low)).toFloat() * size.width
        val to = ((day.high - low) / (high - low)).toFloat() * size.width
        drawRoundRect(
            // One colour for each degree, the same in every row.
            Brush.horizontalGradient(List(7) { warmth(low + (high - low) * it / 6) }, 0f, size.width),
            Offset(from, 0f),
            Size((to - from).coerceAtLeast(size.height), size.height),
            round,
        )
        if (isToday) {
            val at = ((sky.degrees - low) / (high - low)).toFloat().coerceIn(0f, 1f) * size.width
            val middle = Offset(at.coerceIn(size.height / 2, size.width - size.height / 2), size.height / 2)
            drawCircle(Color(0x66102A50), size.height * 0.95f, middle)
            drawCircle(Color.White, size.height * 0.6f, middle)
        }
    }
    AngelText(skyDegrees(day.high), Modifier.width(34.dp), Color.White, 17.sp, FontWeight.Medium, TextAlign.End, maxLines = 1)
}

/** A bar for every two hours, lighter while there is sun. */
private fun DrawScope.rains(hours: List<Hour>, day: Day, now: Long) {
    val pitch = (size.width + 2.2.dp.toPx()) / 12
    val wide = pitch - 2.2.dp.toPx()
    val round = CornerRadius(1.4.dp.toPx())
    for (i in 0 until 12) {
        val from = day.at + i * 2 * HOUR
        val at = Offset(pitch * i, 0f)
        val isLit = from + HOUR in day.sunrise..day.sunset
        drawRoundRect(if (isLit) Color.White.copy(alpha = 0.2f) else Color.Black.copy(alpha = 0.18f), at, Size(wide, size.height), round)
        val full = strength(hours.filter { it.at >= from && it.at < from + 2 * HOUR }.maxOfOrNull { it.water } ?: 0.0)
        if (full > 0) {
            val high = (size.height * full).coerceAtLeast(2.dp.toPx())
            drawRoundRect(Rain, Offset(at.x, size.height - high), Size(wide, high), round)
        }
        if (now in from until from + 2 * HOUR) {
            val pen = 1.2.dp.toPx()
            drawRoundRect(Color.White, at + Offset(pen / 2, pen / 2), Size(wide - pen, size.height - pen), round, Stroke(pen))
        }
    }
}

private fun DrawScope.winds(hours: List<Hour>, day: Day, now: Long, most: Double) {
    drawRect(Color.Black.copy(alpha = 0.12f))
    fun x(at: Long) = (at - day.at) / (24f * HOUR) * size.width
    val rise = x(day.sunrise)
    drawRect(Color.White.copy(alpha = 0.14f), Offset(rise, 0f), Size(x(day.sunset) - rise, size.height))
    if (hours.size < 2) return
    val isToday = now in day.at until day.at + 24 * HOUR
    val y = { it: Double -> size.height * (0.92f - 0.85f * (it / most).toFloat()) }
    val until = if (isToday) x(now) else 0f
    wind(hours.map { it.wind }, hours.map { it.gusts }, hours.map { x(it.at) }, until, 2.dp.toPx(), y)
    if (isToday) {
        val here = hours.lastOrNull { it.at <= now } ?: return
        drawCircle(Color.White, 3.dp.toPx(), Offset(until, y(here.wind)))
    }
}
