/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.app.AlarmManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.BatteryManager
import android.text.format.DateFormat
import androidx.compose.ui.graphics.toArgb
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Draws the faces of StandBy. Everything is measured in parts of a screen that is [HIGH] high, so
 * the same words serve for the whole screen and for a card.
 */
internal class StandByPainter(private val context: Context, private val photos: StandByPhotos) {
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val box = RectF()
    private val inside = Rect()
    private val path = Path()
    private val locale = Locale.getDefault()
    private val signs = HashMap<Int, Bitmap>()
    private val almanac = Almanac.of(context)
    private val isDark =
        context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES
    private val isWhole = DateFormat.is24HourFormat(context)
    private val wide = font("Archivo.ttf", "'wght' 600, 'wdth' 125")
    private val bodoni = font("BodoniModa.ttf", "'wght' 800, 'opsz' 96")

    /** How wide the screen is in those parts. */
    var across = 817f

    /** From 0 to 1, how charged it is. */
    var charge = 0f
    var alarm: String? = null

    /** How far each half of the dashboard is on its way to the widget under it, or over it. */
    val roll = FloatArray(2)

    /** Whether the face that is drawn is the one that rolls, and how much its dots are seen. */
    var isRolling = false
    var dots = 0f

    /** Whether it is so small that it only has to be recognized. */
    var isSample = false

    private fun font(name: String, how: String): Typeface =
        Typeface.Builder(context.assets, "fonts/$name").setFontVariationSettings(how).build() ?: Typeface.DEFAULT

    private fun x(at: Float) = at * across / 817f

    /** Asks again what is not on the screen all the time. */
    fun look() {
        val battery = context.getSystemService(BatteryManager::class.java)
        charge = battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) / 100f
        val next = context.getSystemService(AlarmManager::class.java).nextAlarmClock
        alarm = next?.let { time(ZonedDateTime.ofInstant(Instant.ofEpochMilli(it.triggerTime), ZoneId.systemDefault())) }
    }

    fun isLight(face: StandFace) = face.shade == 2 || face.shade == 0 && !isDark

    private fun hue(face: StandFace) = HUES.getOrNull(face.hue)

    /** Whether the seconds are seen on it. */
    fun sweeps(face: StandFace) =
        face.kind == FaceKind.ANALOG ||
            face.kind == FaceKind.MODULAR &&
                (face.first == HalfWidget.CLOCK.ordinal || face.second == HalfWidget.CLOCK.ordinal)

    /** The colour under the face, for what is next to it. */
    fun ground(face: StandFace): Int =
        when (face.kind) {
            FaceKind.WEATHER -> skyColors(sky()).first().toArgb()
            FaceKind.PHOTOS -> 0xFF2C2C2E.toInt()
            else -> hue(face)?.takeIf { isLight(face) }?.ground ?: Color.BLACK
        }

    fun draw(canvas: Canvas, face: StandFace, now: ZonedDateTime) {
        pen.reset()
        pen.isAntiAlias = true
        pen.isFilterBitmap = true
        if (!isSample) canvas.drawColor(ground(face))
        when (face.kind) {
            FaceKind.MODULAR -> modular(canvas, face, now)
            FaceKind.ANALOG -> analog(canvas, face, now)
            FaceKind.DIGITAL -> digital(canvas, face, now)
            FaceKind.WEATHER -> weather(canvas, face, now)
            FaceKind.CALENDAR -> calendar(canvas, face, now)
            FaceKind.PHOTOS -> photo(canvas, face, now)
        }
    }

    // The words.

    private fun set(size: Float, weight: Int, color: Int, align: Paint.Align = Paint.Align.LEFT) {
        pen.shader = null
        pen.style = Paint.Style.FILL
        pen.color = color
        pen.textSize = size
        pen.textAlign = align
        pen.textScaleX = 1f
        pen.typeface = Typeface.create(Typeface.DEFAULT, weight, false)
        pen.letterSpacing = if (size > 60) -0.03f else 0f
    }

    private fun veil(color: Int, alpha: Float) =
        Color.argb((Color.alpha(color) * alpha).toInt(), Color.red(color), Color.green(color), Color.blue(color))

    private fun hour(now: ZonedDateTime) = if (isWhole) "%02d".format(now.hour) else ((now.hour + 11) % 12 + 1).toString()

    fun time(now: ZonedDateTime) = hour(now) + ":" + "%02d".format(now.minute)

    private fun day(now: ZonedDateTime) =
        now.dayOfWeek.getDisplayName(TextStyle.SHORT, locale).trimEnd('.').replaceFirstChar { it.uppercase() }

    private fun monthName(date: LocalDate, style: TextStyle) =
        date.month.getDisplayName(style, locale).trimEnd('.').replaceFirstChar { it.uppercase() }

    /** What a small widget says, and whether the sign of the sky goes before it. */
    private fun small(which: Int, now: ZonedDateTime): String? =
        when (SmallWidget.entries.getOrNull(which)) {
            SmallWidget.DATE -> day(now).uppercase(locale) + " %02d".format(now.dayOfMonth)
            SmallWidget.TIME -> time(now) + ":" + "%02d".format(now.second)
            SmallWidget.WEATHER -> sky()?.let { skyDegrees(it.degrees) } ?: "--"
            SmallWidget.BATTERY -> "${(charge * 100).toInt()}%"
            SmallWidget.ALARM -> alarm ?: context.getString(R.string.standby_no_alarm)
            else -> null
        }

    // Analog.

    private fun analog(canvas: Canvas, face: StandFace, now: ZonedDateTime) {
        val hue = hue(face) ?: HUES[0]
        val light = isLight(face)
        val ink = if (light) hue.ink else hue.night
        val script = Script.entries[face.script.coerceIn(0, 2)]
        val cx = across / 2
        val cy = HIGH / 2
        if (face.style == 2) spokes(canvas, ink) else edge(canvas, ink, face.style == 0)
        set(77f, 600, ink, Paint.Align.CENTER)
        pen.typeface = wide
        pen.letterSpacing = 0f
        val figures =
            when (face.style) {
                1 -> listOf(Triple(12, 408f, 91f), Triple(3, 643f, 189f), Triple(6, 408f, 287f), Triple(9, 173f, 189f))
                2 ->
                    listOf(
                        Triple(12, 406f, 55f), Triple(2, 621f, 74f), Triple(3, 726f, 190f), Triple(4, 613f, 304f),
                        Triple(6, 408f, 324f), Triple(8, 188f, 303f), Triple(9, 88f, 190f), Triple(10, 169f, 72f),
                    )
                else -> emptyList()
            }
        for ((n, x, y) in figures) canvas.drawText(script.write(n.toString()), x(x), y + 26.5f, pen)

        set(21f, 700, ink, Paint.Align.CENTER)
        val apart = if (face.style == 2) 152f else 141f
        small(face.first, now)?.let { canvas.drawText(script.write(it), cx - x(apart), cy + 7.5f, pen) }
        small(face.second, now)?.let { canvas.drawText(script.write(it), cx + x(apart), cy + 7.5f, pen) }

        val seconds = now.second + now.nano / 1e9f
        val minutes = now.minute + seconds / 60
        val hours = now.hour % 12 + minutes / 60
        pen.strokeCap = Paint.Cap.ROUND
        pen.color = Color.WHITE
        for ((at, long) in listOf(hours / 12 to 87f, minutes / 60 to 147f)) {
            pen.strokeWidth = 5f
            hand(canvas, cx, cy, at, 0f, 26f)
            pen.strokeWidth = 13f
            hand(canvas, cx, cy, at, 27f, long)
        }
        canvas.drawCircle(cx, cy, 8.5f, pen)
        val mark = if (light) hue.mark else veil(ink, 0.62f)
        pen.color = mark
        pen.strokeWidth = 2.8f
        hand(canvas, cx, cy, seconds / 60, -27f, 166f)
        canvas.drawCircle(cx, cy, 5.6f, pen)
        pen.color = if (light) hue.ground else Color.BLACK
        canvas.drawCircle(cx, cy, 2.8f, pen)
    }

    private fun hand(canvas: Canvas, x: Float, y: Float, turn: Float, from: Float, to: Float) {
        val angle = turn * 2 * PI
        val dx = sin(angle).toFloat()
        val dy = -cos(angle).toFloat()
        canvas.drawLine(x + dx * from, y + dy * from, x + dx * to, y + dy * to, pen)
    }

    /** The marks that end where the screen does. */
    private fun edge(canvas: Canvas, ink: Int, bare: Boolean) {
        val x = across / 2
        val y = HIGH / 2
        val halfW = x - across * 0.066f
        val halfH = y - HIGH * 0.068f
        pen.style = Paint.Style.STROKE
        pen.strokeCap = Paint.Cap.BUTT
        for (i in 0 until 60) {
            val angle = i / 60.0 * 2 * PI
            val dx = sin(angle).toFloat()
            val dy = -cos(angle).toFloat()
            val toSide = if (abs(dx) < 1e-4f) Float.MAX_VALUE else halfW / abs(dx)
            val toTop = if (abs(dy) < 1e-4f) Float.MAX_VALUE else halfH / abs(dy)
            val end = min(toSide, toTop)
            val lean = if (toSide < toTop) abs(dx) else abs(dy)
            val long =
                when {
                    i % 30 == 0 -> if (bare) 0.13f else 0.053f
                    i % 15 == 0 -> if (bare) 0.33f else 0.155f
                    i % 5 == 0 -> 0.182f
                    else -> 0.057f
                } * HIGH / lean
            pen.color = if (i % 5 == 0) ink else veil(ink, 0.6f)
            pen.strokeWidth = if (i % 5 == 0) 4f else 1.9f
            canvas.drawLine(x + dx * end, y + dy * end, x + dx * (end - long), y + dy * (end - long), pen)
        }
    }

    /** The lines between the eight figures. */
    private fun spokes(canvas: Canvas, ink: Int) {
        pen.style = Paint.Style.STROKE
        pen.strokeCap = Paint.Cap.BUTT
        pen.strokeWidth = 3.4f
        pen.color = veil(ink, 0.55f)
        for (side in floatArrayOf(-1f, 1f)) {
            for (part in floatArrayOf(-1f, 1f)) {
                fun at(from: Float, high: Float) = Pair(across / 2 + side * x(from), HIGH / 2 + part * high)
                for ((a, b) in listOf(at(172f, 98f) to at(142f, 82f), at(92f, 163f) to at(61f, 107f))) {
                    canvas.drawLine(a.first, a.second, b.first, b.second, pen)
                }
            }
            canvas.drawLine(across / 2 + side * x(268f), HIGH / 2, across / 2 + side * x(202f), HIGH / 2, pen)
        }
    }

    // Digital.

    private fun digital(canvas: Canvas, face: StandFace, now: ZonedDateTime) {
        val hue = hue(face) ?: HUES[11]
        val light = isLight(face)
        val ink = if (!light) hue.night else if (face.hue == 11) hue.mark else hue.ink
        val script = Script.entries[face.script.coerceIn(0, 2)]
        set(100f, 700, ink)
        pen.typeface = digits(face.style)
        pen.letterSpacing = 0f
        val text = script.write(time(now))
        // As high as the box, and then as narrow as it takes.
        box.set(x(100f), 58f, x(552f), 324f)
        stretch(canvas, text, box)
        set(22f, 700, ink)
        small(face.first, now)?.let { canvas.drawText(script.write(it), x(601f), 78f, pen) }
        pen.color = if (light) Color.WHITE else ink
        pen.textSize = 28f
        small(face.second, now)?.let { canvas.drawText(script.write(it), x(601f), 322f, pen) }
    }

    private fun digits(style: Int): Typeface =
        when (style) {
            0 -> bodoni
            1 -> Typeface.create(Typeface.create("angel-poster", Typeface.NORMAL), 900, false)
            2 -> wide
            3 -> Typeface.create(Typeface.DEFAULT, 800, false)
            else -> Typeface.create(Typeface.create("angel-outfit", Typeface.NORMAL), 700, false)
        }

    private fun stretch(canvas: Canvas, text: String, box: RectF) {
        pen.textSize = 200f
        pen.textScaleX = 1f
        pen.textAlign = Paint.Align.LEFT
        pen.getTextBounds("0", 0, 1, inside)
        pen.textSize = 200f * box.height() / inside.height()
        pen.getTextBounds(text, 0, text.length, inside)
        // One figure less doesn't make the others any wider.
        val share = if (text.length < 5) 0.8f else 1f
        val scale = box.width() * share / inside.width()
        canvas.save()
        canvas.translate(box.left + box.width() * (1 - share) / 2, box.bottom)
        canvas.scale(scale, 1f)
        canvas.drawText(text, -inside.left.toFloat(), 0f, pen)
        canvas.restore()
    }

    // The dashboard.

    private fun modular(canvas: Canvas, face: StandFace, now: ZonedDateTime) {
        val tone = Tone(face)
        val all = HalfWidget.entries
        for (side in 0..1) {
            val at = if (side == 0) face.first else face.second
            val part = if (isRolling) roll[side] else 0f
            canvas.save()
            canvas.translate(across / 2 * side, 0f)
            if (part != 0f) {
                canvas.clipRect(0f, 0f, across / 2, HIGH)
                canvas.save()
                canvas.translate(0f, (if (part > 0) 1 - part else -1 - part) * HIGH)
                half(canvas, all[Math.floorMod(at + if (part > 0) 1 else -1, all.size)], tone, now)
                canvas.restore()
                canvas.translate(0f, -part * HIGH)
            }
            half(canvas, all[Math.floorMod(at, all.size)], tone, now)
            canvas.restore()
            if (dots > 0) {
                pen.style = Paint.Style.FILL
                for (i in all.indices) {
                    pen.color = veil(if (i == Math.floorMod(at + Math.round(part), all.size)) tone.ink else tone.soft, dots)
                    canvas.drawCircle(across / 2 * side + x(362f), HIGH / 2 + (i - (all.size - 1) / 2f) * 9.6f, 2.4f, pen)
                }
            }
        }
    }

    /** What the dashboard is written with: each thing with its colour, or all with one. */
    private inner class Tone(face: StandFace) {
        private val hue = hue(face)
        val light = isLight(face) && hue != null
        val plain = hue == null
        val ink = if (light) hue!!.ink else Color.WHITE
        val head = if (light) hue!!.soft else hue?.night ?: RED
        val soft = if (light) veil(hue!!.ink, 0.55f) else GREY
        val hands = ink
        val sweep = if (light) hue!!.soft else hue?.night ?: ORANGE
        val circle = if (light) hue!!.soft else hue?.night ?: RED
        val inCircle = if (light) hue!!.ground else if (hue != null) Color.BLACK else Color.WHITE
    }

    /** One half of the dashboard, which starts at 0. */
    private fun half(canvas: Canvas, what: HalfWidget, tone: Tone, now: ZonedDateTime) {
        when (what) {
            HalfWidget.DATE -> date(canvas, tone, now)
            HalfWidget.CLOCK -> clock(canvas, tone, now)
            HalfWidget.MONTH -> month(canvas, tone, now.toLocalDate())
            HalfWidget.WEATHER -> now(canvas, tone)
            HalfWidget.FORECAST -> forecast(canvas, tone)
            HalfWidget.DIGITS -> figures(canvas, tone, now)
        }
    }

    private fun date(canvas: Canvas, tone: Tone, now: ZonedDateTime) {
        val middle = x(224f)
        val name = day(now)
        val month = " " + monthName(now.toLocalDate(), TextStyle.SHORT)
        set(65f, 700, tone.head)
        val start = middle - (pen.measureText(name) + pen.measureText(month)) / 2
        canvas.drawText(name, start, 107f, pen)
        val gap = pen.measureText(name)
        pen.color = tone.soft
        canvas.drawText(month, start + gap, 107f, pen)
        set(260f, 600, tone.ink, Paint.Align.CENTER)
        canvas.drawText(now.dayOfMonth.toString(), middle, 330f, pen)
    }

    private fun figures(canvas: Canvas, tone: Tone, now: ZonedDateTime) {
        set(190f, 700, tone.head, Paint.Align.CENTER)
        pen.fontFeatureSettings = "tnum"
        canvas.drawText(hour(now), x(204f), 174f, pen)
        pen.color = tone.ink
        canvas.drawText("%02d".format(now.minute), x(204f), 334f, pen)
        pen.fontFeatureSettings = null
    }

    private fun clock(canvas: Canvas, tone: Tone, now: ZonedDateTime) {
        val x = x(185f)
        val y = HIGH / 2
        pen.style = Paint.Style.STROKE
        pen.strokeCap = Paint.Cap.ROUND
        for (i in 0 until 60) {
            pen.color = if (i % 5 == 0) tone.ink else tone.soft
            pen.strokeWidth = if (i % 5 == 0) 3.6f else 2.6f
            hand(canvas, x, y, i / 60f, 138f, 147f)
        }
        set(37f, 600, tone.ink, Paint.Align.CENTER)
        for (i in 1..12) {
            val angle = i / 12.0 * 2 * PI
            canvas.drawText(i.toString(), x + (sin(angle) * 113).toFloat(), y - (cos(angle) * 113).toFloat() + 13.3f, pen)
        }
        val seconds = now.second + now.nano / 1e9f
        val minutes = now.minute + seconds / 60
        val hours = now.hour % 12 + minutes / 60
        pen.color = tone.hands
        for ((at, long) in listOf(hours / 12 to 82f, minutes / 60 to 140f)) {
            pen.strokeWidth = 4.4f
            hand(canvas, x, y, at, 0f, 25f)
            pen.strokeWidth = 9.6f
            hand(canvas, x, y, at, 25f, long)
        }
        canvas.drawCircle(x, y, 8f, pen)
        pen.color = tone.sweep
        pen.strokeWidth = 2.4f
        hand(canvas, x, y, seconds / 60, -22f, 147f)
        canvas.drawCircle(x, y, 5.6f, pen)
        pen.color = if (tone.light) tone.inCircle else Color.BLACK
        canvas.drawCircle(x, y, 2.7f, pen)
    }

    private fun isWeekend(day: DayOfWeek) = day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY

    private fun month(canvas: Canvas, tone: Tone, today: LocalDate) {
        val left = x(90f)
        val step = x(44.5f)
        set(23f, 700, tone.head)
        canvas.drawText(monthName(today, TextStyle.FULL_STANDALONE).uppercase(locale), left - 10, 55f, pen)
        val first = WeekFields.of(locale).firstDayOfWeek
        val skip = (today.withDayOfMonth(1).dayOfWeek.value - first.value + 7) % 7
        val rows = (skip + today.lengthOfMonth() + 6) / 7
        val pitch = if (rows > 5) 41f else 47f
        set(21f, 700, tone.ink, Paint.Align.CENTER)
        for (i in 0..6) {
            val day = first.plus(i.toLong())
            pen.color = if (isWeekend(day)) tone.soft else tone.ink
            canvas.drawText(day.getDisplayName(TextStyle.NARROW, locale), left + step * i, 101f, pen)
        }
        for (n in 1..today.lengthOfMonth()) {
            val at = skip + n - 1
            val x = left + step * (at % 7)
            val y = 101f + pitch * (at / 7 + 1)
            if (n == today.dayOfMonth) {
                pen.color = tone.circle
                canvas.drawCircle(x, y - 7.5f, 20f, pen)
            }
            pen.color =
                if (n == today.dayOfMonth) tone.inCircle
                else if (isWeekend(first.plus((at % 7).toLong()))) tone.soft
                else tone.ink
            canvas.drawText(n.toString(), x, y, pen)
        }
    }

    // The sky.

    private fun sky() = almanac.cities.firstOrNull()?.let { almanac.skies[it.key] }

    private fun sign(canvas: Canvas, code: Int, day: Boolean, x: Float, y: Float, size: Float, tint: Int?) {
        val image = signs.getOrPut(code * 2 + if (day) 1 else 0) { WeatherWidget.picture(code, day) }
        box.set(x - size / 2, y - size / 2, x + size / 2, y + size / 2)
        pen.shader = null
        pen.color = Color.WHITE
        pen.colorFilter = tint?.let { PorterDuffColorFilter(it, PorterDuff.Mode.SRC_IN) }
        canvas.drawBitmap(image, null, box, pen)
        pen.colorFilter = null
    }

    private fun city() = almanac.cities.firstOrNull()?.name ?: context.getString(R.string.weather)

    private fun fit(text: String, room: Float): String =
        android.text.TextUtils.ellipsize(text, android.text.TextPaint(pen), room, android.text.TextUtils.TruncateAt.END)
            .toString()

    private fun now(canvas: Canvas, tone: Tone) {
        val sky = sky()
        val left = x(31f)
        set(33f, 700, if (tone.plain) tone.ink else tone.head)
        canvas.drawText(fit(city(), x(320f)), left, 56f, pen)
        set(134f, 700, tone.ink)
        canvas.drawText(sky?.let { skyDegrees(it.degrees) } ?: "--", left - 4, 178f, pen)
        if (sky == null) return
        sign(canvas, sky.code, sky.day, left + 20, 262f, 46f, if (tone.plain) null else tone.ink)
        set(29f, 600, tone.ink)
        canvas.drawText(fit(context.getString(skyName(sky.code, sky.day)), x(340f)), left, 305f, pen)
        val today = sky.days.first()
        canvas.drawText(range(today), left, 341f, pen)
    }

    private fun range(day: Day) =
        context.getString(R.string.standby_range, skyDegrees(day.high), skyDegrees(day.low))

    private fun forecast(canvas: Canvas, tone: Tone) {
        val sky = sky()
        val left = x(31f)
        val right = x(340f)
        set(33f, 700, if (tone.plain) tone.ink else tone.head)
        canvas.drawText(fit(city(), x(240f)), left, 56f, pen)
        set(69f, 700, tone.ink)
        canvas.drawText(sky?.let { skyDegrees(it.degrees) } ?: "--", left - 2, 123f, pen)
        if (sky == null) return
        val tint = if (tone.plain) null else tone.ink
        sign(canvas, sky.code, sky.day, right - 17, 47f, 40f, tint)
        set(29f, 600, tone.ink, Paint.Align.RIGHT)
        val today = sky.days.first()
        canvas.drawText("↑" + skyDegrees(today.high), right, 89f, pen)
        pen.color = tone.soft
        canvas.drawText("↓" + skyDegrees(today.low), right, 125f, pen)
        sky.days.drop(1).take(4).forEachIndexed { i, day ->
            val y = 166f + 60f * i
            sign(canvas, day.code, true, x(132f), y - 10, 48f, tint)
            set(29f, 600, tone.ink)
            canvas.drawText(name(day), left, y, pen)
            pen.textAlign = Paint.Align.RIGHT
            canvas.drawText(skyDegrees(day.high), right, y, pen)
            pen.color = tone.soft
            canvas.drawText(skyDegrees(day.low).removeSuffix("°"), right - 62, y, pen)
        }
    }

    private fun name(day: Day) =
        day(ZonedDateTime.ofInstant(Instant.ofEpochMilli(day.at + 12 * 3600_000L), ZoneId.systemDefault()))

    private fun weather(canvas: Canvas, face: StandFace, now: ZonedDateTime) {
        val sky = sky()
        val colors = skyColors(sky).map { it.toArgb() }.toIntArray()
        pen.shader = LinearGradient(0f, 0f, 0f, HIGH, colors, null, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, across, HIGH, pen)
        if (sky != null && sky.day && sky.code <= 2) {
            // The sun, just out of the screen.
            pen.shader =
                RadialGradient(
                    across / 2, -10f, 190f,
                    intArrayOf(0xF2FFFFFF.toInt(), 0x66FFFFFF, 0x00FFFFFF), floatArrayOf(0f, 0.3f, 1f),
                    Shader.TileMode.CLAMP,
                )
            canvas.drawRect(0f, 0f, across, 200f, pen)
        }
        val left = x(60f)
        set(34f, 500, Color.WHITE, Paint.Align.RIGHT)
        canvas.drawText(time(now), x(757f), 74f, pen)
        if (sky == null) {
            set(24f, 600, Color.WHITE)
            canvas.drawText(city(), left, 68f, pen)
            set(170f, 700, 0xFF7CC8FF.toInt())
            canvas.drawText("--", left - 6, 318f, pen)
            return
        }
        sign(canvas, sky.code, sky.day, left + 11, 60f, 26f, null)
        set(23f, 600, Color.WHITE)
        canvas.drawText(context.getString(skyName(sky.code, sky.day)), left + 28, 68f, pen)
        pen.color = 0xD9FFFFFF.toInt()
        canvas.drawText(range(sky.days.first()), left, 97f, pen)
        val alone = face.style == 1
        set(if (alone) 250f else 176f, 700, 0xFF8FD2FF.toInt())
        canvas.drawText(skyDegrees(sky.degrees), left - 8, 318f, pen)
        if (alone) return
        val columns =
            when (face.info) {
                0 -> hours(sky)
                1 -> sky.days.drop(1).take(4).map { Column(name(it), it.code, true, skyDegrees(it.high), skyDegrees(it.low)) }
                else ->
                    listOf(
                        Column(null, sky.code, sky.day, skyDegrees(sky.feels), context.getString(R.string.standby_feels)),
                        Column(null, 1000, true, speed(sky.wind), context.getString(R.string.standby_wind)),
                        Column(null, 1001, true, "${sky.humidity}%", context.getString(R.string.standby_humidity)),
                        Column(null, 1002, true, "${sky.days.first().uv.toInt()}", context.getString(R.string.standby_uv)),
                    )
            }
        columns.forEachIndexed { i, one ->
            val x = x(466f + 84f * i)
            set(18f, 600, Color.WHITE, Paint.Align.CENTER)
            one.top?.let { canvas.drawText(it, x, 196f, pen) }
            if (one.code < 1000) sign(canvas, one.code, one.day, x, 240f, 38f, null) else gauge(canvas, one.code, x, 240f)
            set(18f, 600, Color.WHITE, Paint.Align.CENTER)
            canvas.drawText(one.middle, x, 291f, pen)
            pen.color = 0xB3FFFFFF.toInt()
            one.bottom?.let { canvas.drawText(it, x, 317f, pen) }
        }
    }

    private class Column(val top: String?, val code: Int, val day: Boolean, val middle: String, val bottom: String?)

    private fun hours(sky: Sky): List<Column> {
        val from = System.currentTimeMillis()
        return sky.hours.filter { it.at > from }.filterIndexed { i, _ -> i % 3 == 0 }.take(4).map {
            val at = ZonedDateTime.ofInstant(Instant.ofEpochMilli(it.at), sky.zone.toZoneId())
            Column(if (isWhole) "%02d".format(at.hour) else hour(at), it.code, it.day, skyDegrees(it.degrees), null)
        }
    }

    /** The wind, the water of the air and the strength of the sun. */
    private fun gauge(canvas: Canvas, which: Int, x: Float, y: Float) {
        pen.style = Paint.Style.STROKE
        pen.strokeCap = Paint.Cap.ROUND
        pen.strokeWidth = 2.6f
        pen.color = Color.WHITE
        path.rewind()
        when (which) {
            1000 -> {
                path.moveTo(x - 14, y - 3)
                path.lineTo(x + 4, y - 3)
                path.arcTo(x - 1, y - 14, x + 10, y - 3, 90f, -250f, false)
                path.moveTo(x - 10, y + 4)
                path.lineTo(x + 9, y + 4)
                path.arcTo(x + 3, y + 4, x + 14, y + 15, -90f, 240f, false)
            }
            1001 -> {
                path.moveTo(x, y - 14)
                path.cubicTo(x + 6, y - 6, x + 10, y, x + 10, y + 5)
                path.arcTo(x - 10, y - 5, x + 10, y + 15, 0f, 180f, false)
                path.cubicTo(x - 10, y, x - 6, y - 6, x, y - 14)
            }
            else -> {
                path.addCircle(x, y, 6f, Path.Direction.CW)
                for (i in 0 until 8) {
                    val dx = cos(i * PI / 4).toFloat()
                    val dy = sin(i * PI / 4).toFloat()
                    path.moveTo(x + dx * 10.5f, y + dy * 10.5f)
                    path.lineTo(x + dx * 14f, y + dy * 14f)
                }
            }
        }
        canvas.drawPath(path, pen)
        pen.style = Paint.Style.FILL
    }

    // Calendar.

    private fun calendar(canvas: Canvas, face: StandFace, now: ZonedDateTime) {
        val hue = hue(face) ?: HUES[16]
        val light = isLight(face)
        val script = Script.entries[face.script.coerceIn(0, 2)]
        val today = now.toLocalDate()
        val big = if (light) hue.soft else hue.night
        if (face.style < 2) {
            set(43f, 700, if (light) hue.soft else hue.night)
            if (face.style == 0) {
                val name = day(now)
                canvas.drawText(name, x(46f), 81f, pen)
                var at = x(46f) + pen.measureText("$name ")
                pen.color = Color.WHITE
                val sky = sky()
                if (sky == null) canvas.drawText(time(now), at, 81f, pen)
                else {
                    sign(canvas, sky.code, sky.day, at + 22, 66f, 50f, Color.WHITE)
                    at += 52
                    set(43f, 700, Color.WHITE)
                    canvas.drawText(skyDegrees(sky.degrees), at, 81f, pen)
                }
            } else {
                pen.color = Color.WHITE
                canvas.drawText(monthName(today, TextStyle.FULL_STANDALONE), x(46f), 81f, pen)
            }
            set(200f, 600, big)
            if (face.style == 1) pen.typeface = bodoni
            tall(canvas, script.write(today.dayOfMonth.toString()), across / 2, 46f, 318f)
            return
        }
        val ink = if (light) hue.ink else Color.WHITE
        val head = if (light) hue.mark else hue.night
        set(27f, 700, head)
        canvas.drawText(monthName(today, TextStyle.FULL_STANDALONE) + " " + today.year, x(45f), 68f, pen)
        canvas.drawText(time(now), x(45f), 105f, pen)
        set(200f, 600, veil(if (light) hue.mark else hue.night, if (light) 1f else 0.55f))
        tall(canvas, script.write(today.dayOfMonth.toString()), x(543f), 44f, 336f)
        val first = WeekFields.of(locale).firstDayOfWeek
        val start = today.withDayOfMonth(1)
        val skip = (start.dayOfWeek.value - first.value + 7) % 7
        set(26f, 700, ink, Paint.Align.CENTER)
        // The big figure is seen through the small ones.
        pen.blendMode = if (light) BlendMode.MULTIPLY else null
        for (i in 0..6) {
            canvas.drawText(first.plus(i.toLong()).getDisplayName(TextStyle.NARROW, locale), x(346f + 66f * i), 67f, pen)
        }
        for (at in 0 until 42) {
            val date = start.plusDays((at - skip).toLong())
            val x = x(346f + 66f * (at % 7))
            val y = 107f + 43.4f * (at / 7)
            val isToday = date == today
            if (isToday) {
                pen.blendMode = null
                pen.color = ink
                canvas.drawCircle(x, y - 9f, 24.5f, pen)
                pen.color = if (light) hue.ground else Color.BLACK
            } else {
                pen.blendMode = if (light) BlendMode.MULTIPLY else null
                pen.color = if (date.month == today.month) ink else veil(ink, 0.3f)
            }
            canvas.drawText(script.write(date.dayOfMonth.toString()), x, y, pen)
        }
        pen.blendMode = null
    }

    /** A word that goes from [top] to [bottom]. */
    private fun tall(canvas: Canvas, text: String, middle: Float, top: Float, bottom: Float) {
        pen.textAlign = Paint.Align.LEFT
        pen.textSize = 200f
        pen.getTextBounds(text, 0, text.length, inside)
        pen.textSize = 200f * (bottom - top) / inside.height()
        pen.getTextBounds(text, 0, text.length, inside)
        canvas.drawText(text, middle - inside.exactCenterX(), bottom - inside.bottom, pen)
    }

    // Photos.

    private fun photo(canvas: Canvas, face: StandFace, now: ZonedDateTime) {
        photos.draw(canvas, across.toInt() + 1, HIGH.toInt(), face.info)
        val script = Script.entries[face.script.coerceIn(0, 2)]
        val hours = script.write(if (isWhole) "%02d".format(now.hour) else hour(now))
        val minutes = script.write("%02d".format(now.minute))
        set(100f, 500, HUES.getOrNull(face.hue)?.night ?: 0x99FFFFFF.toInt())
        pen.typeface = Typeface.create(Typeface.create("angel-poster", Typeface.NORMAL), 500, false)
        when (face.style) {
            0 -> {
                box.set(across * 0.11f, 58f, across * 0.89f, 320f)
                stretch(canvas, "$hours $minutes", box)
            }
            1 -> {
                // One over the other, on the left.
                pen.textSize = 172f
                canvas.drawText(hours, x(86f), 176f, pen)
                canvas.drawText(minutes, x(86f), 312f, pen)
            }
            2 -> {
                pen.textSize = 92f
                canvas.drawText("$hours:$minutes", x(60f), 318f, pen)
            }
        }
    }

    companion object {
        const val HIGH = 378f
        const val ORANGE = 0xFFFF9F0A.toInt()
        const val RED = 0xFFFF3B40.toInt()
        const val GREY = 0xFF85848C.toInt()
    }
}
