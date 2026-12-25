/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.text.format.DateFormat
import android.util.SizeF
import android.util.TypedValue
import android.widget.RemoteViews
import java.text.SimpleDateFormat
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.cos

/** What draws in points of the screen, with the letter of the theme. */
internal class Drawer(val canvas: Canvas, private val locale: Locale) {
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)

    private fun font(weight: Int) =
        Typeface.create(Typeface.create("angel-inter", Typeface.NORMAL), weight, false)

    /** Everything that is not a figure at the end of [text] is smaller, as in 7:22PM or 34%. */
    fun value(text: String, x: Float, y: Float, size: Float, color: Int, weight: Int = 600, middle: Boolean = false, room: Float = 999f) {
        val cut = text.indexOfLast { it.isDigit() } + 1
        val tail = text.substring(cut).trim()
        if (cut == 0) {
            words(text, x, y, size, color, weight, if (middle) Paint.Align.CENTER else Paint.Align.LEFT, room)
            return
        }
        pen.typeface = font(weight)
        pen.color = color
        pen.textAlign = Paint.Align.LEFT
        var real = size
        fun wide(): Float {
            pen.textSize = real
            val first = pen.measureText(text, 0, cut)
            pen.textSize = real * SMALL
            return first + pen.measureText(tail)
        }
        while (wide() > room && real > 6) real -= 0.5f
        val from = if (middle) x - wide() / 2 else x
        pen.textSize = real
        canvas.drawText(text, 0, cut, from, y, pen)
        val end = from + pen.measureText(text, 0, cut)
        pen.textSize = real * SMALL
        canvas.drawText(tail, end, y, pen)
    }

    fun words(
        text: String, x: Float, y: Float, size: Float, color: Int, weight: Int = 600,
        align: Paint.Align = Paint.Align.CENTER, room: Float = 999f,
    ) {
        pen.typeface = font(weight)
        pen.color = color
        pen.textAlign = align
        pen.textSize = size
        while (pen.measureText(text) > room && pen.textSize > 6) pen.textSize -= 0.5f
        canvas.drawText(text, x, y, pen)
    }

    fun title(text: String) = text.replaceFirstChar { it.titlecase(locale) }

    private companion object {
        const val SMALL = 0.72f
    }
}

/** A widget that is a single drawing, for each of the sizes of iOS. */
abstract class DrawnWidget : AppWidgetProvider() {
    internal enum class Shape(val from: SizeF, val wide: Int, val high: Int) {
        SMALL(SizeF(110f, 110f), 160, 160),
        WIDE(SizeF(260f, 110f), 341, 160),
        LARGE(SizeF(260f, 300f), 341, 360),
        PAGE(SizeF(260f, 480f), 341, 561),
    }

    /** Where it looks from. Without a city it is only known at what hour the zone lives. */
    internal class Post(val latitude: Double, val longitude: Double, val zone: TimeZone, val today: Day?, val next: Day?)

    internal abstract val shapes: List<Shape>

    internal abstract fun draw(context: Context, drawer: Drawer, shape: Shape, post: Post)

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        manager.updateAppWidget(ids, views(context))
        wakeAtMidnight(context, javaClass, 30 * 60_000L)
    }

    private fun post(context: Context): Post {
        val almanac = Almanac.of(context)
        val city = almanac.cities.firstOrNull()
        val sky = city?.let { almanac.skies[it.key] }
        val zone = sky?.zone ?: TimeZone.getDefault()
        if (city == null) return Post(40.0, zone.rawOffset / 240_000.0, zone, null, null)
        val now = System.currentTimeMillis()
        val at = sky?.days?.indexOfLast { it.at <= now } ?: -1
        return Post(city.latitude, city.longitude, zone, sky?.days?.getOrNull(at), sky?.days?.getOrNull(at + 1))
    }

    internal fun views(context: Context): RemoteViews {
        val post = post(context)
        return RemoteViews(shapes.associate { it.from to views(context, it, post) })
    }

    private fun views(context: Context, shape: Shape, post: Post): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_drawn)
        val image =
            Bitmap.createBitmap((shape.wide * SCALE).toInt(), (shape.high * SCALE).toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        canvas.scale(SCALE, SCALE)
        draw(context, Drawer(canvas, context.resources.configuration.locales[0]), shape, post)
        views.setImageViewBitmap(R.id.drawing, image)
        val dp = TypedValue.COMPLEX_UNIT_DIP
        views.setViewLayoutWidth(android.R.id.background, shape.wide.toFloat(), dp)
        views.setViewLayoutHeight(android.R.id.background, shape.high.toFloat(), dp)
        views.setViewLayoutMargin(R.id.name, RemoteViews.MARGIN_TOP, shape.high + 10f, dp)
        views.setOnClickPendingIntent(
            android.R.id.background,
            PendingIntent.getActivity(
                context,
                0,
                Intent(context, WeatherActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE,
            ),
        )
        return views
    }

    internal fun hour(context: Context, zone: TimeZone, at: Long): String {
        val whole = DateFormat.is24HourFormat(context)
        val locale = context.resources.configuration.locales[0]
        return SimpleDateFormat(if (whole) "H:mm" else "h:mma", locale).apply { timeZone = zone }.format(Date(at))
    }

    internal companion object {
        private const val SCALE = 2.6f

        /** The first city has changed, or what is known of it. */
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            for (one in listOf(MoonWidget(), SunWidget())) {
                val ids = manager.getAppWidgetIds(ComponentName(context, one.javaClass))
                if (ids.isNotEmpty()) manager.updateAppWidget(ids, one.views(context))
            }
        }
    }
}

/** The moon of today and, with room, the one of the days that come. */
class MoonWidget : DrawnWidget() {
    override val shapes = Shape.entries.toList()

    override fun draw(context: Context, drawer: Drawer, shape: Shape, post: Post) {
        val canvas = drawer.canvas
        val zone = post.zone.toZoneId()
        val now = System.currentTimeMillis()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val midnight = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val south = post.latitude < 0
        val pen = Paint(Paint.ANTI_ALIAS_FLAG)
        pen.shader =
            LinearGradient(0f, 0f, 0f, shape.high.toFloat(), 0xFF14122A.toInt(), 0xFF221D47.toInt(), Shader.TileMode.CLAMP)
        canvas.drawPaint(pen)
        pen.shader = null
        val chance = java.util.Random(7)
        val sky = if (shape == Shape.PAGE) 200 else 130
        for (i in 0 until shape.wide / 24) {
            pen.color = (0x30 + chance.nextInt(0x40)) shl 24 or 0xFFFFFF
            canvas.drawCircle(chance.nextFloat() * shape.wide, chance.nextFloat() * sky, 0.35f + 0.3f * chance.nextFloat(), pen)
        }

        val name = context.getString(Moon.name(midnight))
        val lit = percent(Math.round(Moon.phase(now).lit * 100).toInt())
        val (rise, set) = Moon.turns(midnight, post.latitude, post.longitude)
        val facts =
            listOf(
                R.string.moon_illumination to lit,
                R.string.moon_rise to (rise?.let { hour(context, post.zone, it) } ?: "--"),
                R.string.moon_set to (set?.let { hour(context, post.zone, it) } ?: "--"),
            )
        val locale = context.resources.configuration.locales[0]
        when (shape) {
            Shape.SMALL -> {
                Moon.paint(canvas, now, 80f, 67f, 47f, south)
                drawer.words(name, 80f, 138f, 15f, WHITE, room = 136f)
            }
            Shape.WIDE -> {
                Moon.paint(canvas, now, 82f, 65f, 46f, south)
                drawer.words(name, 82f, 135f, 15f, WHITE, room = 140f)
                pen.color = 0x1FFFFFFF
                canvas.drawRect(164.7f, 20f, 165.3f, 140f, pen)
                facts.forEachIndexed { i, (title, value) ->
                    drawer.words(
                        context.getString(title).uppercase(locale), 183f, 31.5f + 42 * i, 12f, SOFT,
                        align = Paint.Align.LEFT, room = 145f,
                    )
                    drawer.value(value, 183f, 51f + 42 * i, 16f, WHITE)
                }
            }
            Shape.LARGE -> {
                Moon.paint(canvas, now, 170.5f, 77f, 53f, south)
                about(context, drawer, name, facts, 169f, today, locale)
                val first = today.with(WeekFields.of(locale).dayOfWeek(), 1)
                days(drawer, first, 2, 252.5f, 276f, 44f, today, zone, now, south, locale)
            }
            Shape.PAGE -> {
                Moon.paint(canvas, now, 170.5f, 106f, 77f, south)
                about(context, drawer, name, facts, 226f, today, locale)
                val first = today.withDayOfMonth(1).with(WeekFields.of(locale).dayOfWeek(), 1)
                val end = today.withDayOfMonth(today.lengthOfMonth())
                val weeks = ((end.toEpochDay() - first.toEpochDay()) / 7 + 1).toInt()
                val step = if (weeks > 5) 37f else 44f
                days(drawer, first, weeks, 317f, 341f, step, today, zone, now, south, locale)
            }
        }
    }

    private fun about(
        context: Context, drawer: Drawer, name: String, facts: List<Pair<Int, String>>, y: Float, today: LocalDate,
        locale: Locale,
    ) {
        drawer.words(name, 170.5f, y, 21.5f, WHITE, room = 300f)
        facts.forEachIndexed { i, (title, value) ->
            val x = 170.5f + 99 * (i - 1)
            drawer.words(context.getString(title).uppercase(locale), x, y + 22, 12f, SOFT, room = 92f)
            drawer.value(value, x, y + 44, 17f, WHITE, middle = true, room = 92f)
        }
        val line = Paint().apply { color = 0x1FFFFFFF }
        for (x in listOf(121f, 220f)) drawer.canvas.drawRect(x - 0.3f, y + 11, x + 0.3f, y + 46, line)
        val whole = java.time.format.DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEEMMMMd"), locale)
        drawer.words(drawer.title(today.format(whole)), 170.5f, y + 64, 14.5f, SOFT, room = 300f)
    }

    /** [weeks] from [first]: the number of each day and its moon under it. */
    private fun days(
        drawer: Drawer, first: LocalDate, weeks: Int, names: Float, top: Float, step: Float, today: LocalDate,
        zone: ZoneId, now: Long, south: Boolean, locale: Locale,
    ) {
        for (i in 0 until 7 * weeks) {
            val day = first.plusDays(i.toLong())
            val x = 170.5f + 41.6f * (i % 7 - 3)
            val rest = day.dayOfWeek == DayOfWeek.SATURDAY || day.dayOfWeek == DayOfWeek.SUNDAY
            val color = if (rest) SOFT else WHITE
            if (i < 7) {
                val letter = day.dayOfWeek.getDisplayName(TextStyle.NARROW_STANDALONE, locale)
                drawer.words(letter, x, names, 12f, color)
            }
            // The whole month has only its own days.
            if (weeks > 2 && day.month != today.month) continue
            val y = top + step * (i / 7)
            if (day == today) {
                val plate = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = 0x38A9A2F0 }
                drawer.canvas.drawRoundRect(x - 15.5f, y - 16.5f, x + 15.5f, y + 26, 5f, 5f, plate)
            }
            drawer.words(day.dayOfMonth.toString(), x, y, 12.5f, color)
            val noon = day.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
            Moon.paint(drawer.canvas, if (day == today) now else noon, x, y + 13, 8f, south)
        }
    }

    private companion object {
        const val WHITE = -1
        const val SOFT = 0xFFAFA8E0.toInt()
    }
}

/** When the sun comes or goes next, and where it is now. */
class SunWidget : DrawnWidget() {
    override val shapes = listOf(Shape.SMALL)

    override fun draw(context: Context, drawer: Drawer, shape: Shape, post: Post) {
        val canvas = drawer.canvas
        val now = System.currentTimeMillis()
        val zone = post.zone.toZoneId()
        val midnight = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()
        // Without a city, the hours of a day like any other.
        val rise = post.today?.sunrise ?: (midnight + 7 * HOUR + 22 * 60_000L)
        val set = post.today?.sunset ?: (midnight + 18 * HOUR + 23 * 60_000L)
        val comes = now < rise || now >= set
        val isDay = now in rise until set
        val colors =
            if (isDay) intArrayOf(0xFF2A5CB0.toInt(), 0xFF4C86DC.toInt())
            else intArrayOf(0xFF0B1030.toInt(), 0xFF2B3768.toInt())
        val pen = Paint(Paint.ANTI_ALIAS_FLAG)
        pen.shader = LinearGradient(0f, 0f, 0f, 160f, colors, null, Shader.TileMode.CLAMP)
        canvas.drawPaint(pen)
        pen.shader = null

        val next =
            when {
                now < rise -> rise
                now < set -> set
                else -> post.next?.sunrise ?: (rise + 24 * HOUR)
            }
        val other = if (comes) (if (now < rise) set else post.next?.sunset ?: (set + 24 * HOUR)) else rise
        val locale = context.resources.configuration.locales[0]
        sign(canvas, 18f, 34f, comes)
        val title = context.getString(if (comes) R.string.sun_rise else R.string.sun_set)
        drawer.words(title.uppercase(locale), 41.5f, 34f, 16f, -1, 600, Paint.Align.LEFT, 103f)
        drawer.value(hour(context, post.zone, next), 18f, 68f, 27.5f, -1, 500)
        val foot = if (comes) R.string.sun_set_at else R.string.sun_rise_at
        val (before, at) = context.getString(foot, "\u0000").split('\u0000').let { it[0] to hour(context, post.zone, other) }
        drawer.value(before + at, 20f, 140f, 14.5f, -1, 500, room = 124f)

        // Highest at the noon of the sun, which has the middle.
        val noon = (rise + set) / 2
        fun high(part: Float) = 100.3f - 21.9f * cos(2 * Math.PI * (part - 0.5)).toFloat()
        val line = high(0.5f + (set - noon).toFloat() / (24 * HOUR))
        val way = Path()
        for (i in 0..80) if (i == 0) way.moveTo(0f, high(0f)) else way.lineTo(2f * i, high(i / 80f))
        pen.style = Paint.Style.STROKE
        pen.strokeWidth = 3.4f
        for (up in listOf(true, false)) {
            canvas.save()
            if (up) canvas.clipRect(0f, 0f, 160f, line) else canvas.clipRect(0f, line, 160f, 160f)
            pen.color = if (up) 0x8CFFFFFF.toInt() else 0x4D0A1E50
            canvas.drawPath(way, pen)
            canvas.restore()
        }
        pen.strokeWidth = 1f
        pen.color = 0x8CFFFFFF.toInt()
        canvas.drawLine(0f, line, 160f, line, pen)
        pen.style = Paint.Style.FILL
        val part = (0.5f + (now - noon).toFloat() / (24 * HOUR)).let { it - kotlin.math.floor(it) }
        val x = 160 * part
        val y = high(part)
        if (isDay) {
            pen.shader = RadialGradient(x, y, 11f, 0x99FFFFFF.toInt(), 0x00FFFFFF, Shader.TileMode.CLAMP)
            canvas.drawCircle(x, y, 11f, pen)
            pen.shader = null
        }
        pen.color = if (isDay) -1 else 0xFF9AA6D8.toInt()
        pen.maskFilter = BlurMaskFilter(0.8f, BlurMaskFilter.Blur.NORMAL)
        canvas.drawCircle(x, y, 4.8f, pen)
    }

    /** Half a sun over the horizon, with an arrow that says where it goes. */
    private fun sign(canvas: Canvas, x: Float, y: Float, comes: Boolean) {
        val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = -1 }
        val middle = x + 9
        canvas.drawArc(middle - 4.3f, y - 7.3f, middle + 4.3f, y + 1.3f, 180f, 180f, true, pen)
        pen.strokeCap = Paint.Cap.ROUND
        pen.strokeWidth = 1.5f
        canvas.drawLine(x + 0.8f, y - 0.6f, x + 17.2f, y - 0.6f, pen)
        for (way in listOf(200.0, 232.0, 308.0, 340.0)) {
            val cos = cos(Math.toRadians(way)).toFloat()
            val sin = kotlin.math.sin(Math.toRadians(way)).toFloat()
            canvas.drawLine(middle + 6.4f * cos, y - 3 + 6.4f * sin, middle + 7.6f * cos, y - 3 + 7.6f * sin, pen)
        }
        val tip = if (comes) y - 14.6f else y - 10f
        val tail = if (comes) 2f else -2f
        canvas.drawLine(middle, y - 14.6f, middle, y - 10f, pen)
        canvas.drawLine(middle, tip, middle - 2f, tip + tail, pen)
        canvas.drawLine(middle, tip, middle + 2f, tip + tail, pen)
    }

    private companion object {
        const val HOUR = 3_600_000L
    }
}
