/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.content.ComponentName
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.service.dreams.DreamService
import android.text.format.DateFormat
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.animation.PathInterpolator
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * What the phone shows while it charges lying on its side: a clock beside the month or, one page
 * further, a clock alone. Each page keeps several faces, one under the other.
 */
class StandBy : DreamService(), SensorEventListener {
    private val handler = Handler(Looper.getMainLooper())
    private var face: StandByView? = null
    private var lying: Boolean? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = true
        isFullscreen = true
        isScreenBright = false
        window.setBackgroundDrawableResource(android.R.color.black)
        val sensors = getSystemService(SensorManager::class.java)
        sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
            sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
        sensors.getDefaultSensor(Sensor.TYPE_LIGHT)?.let {
            sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
        // Standing up, or flat on a table, it is a phone that sleeps.
        handler.postDelayed({ if (face == null) leave() }, PATIENCE)
    }

    private fun begin() {
        if (face != null) return
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        val view = StandByView(this) { wakeUp() }
        face = view
        setContentView(view)
        view.windowInsetsController?.apply {
            hide(WindowInsets.Type.systemBars())
            systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        view.alpha = 0f
        view.animate().alpha(1f).setDuration(700).start()
    }

    private fun leave() {
        getSystemService(PowerManager::class.java)
            .goToSleep(SystemClock.uptimeMillis(), PowerManager.GO_TO_SLEEP_REASON_TIMEOUT, PowerManager.GO_TO_SLEEP_FLAG_NO_DOZE)
        finish()
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacksAndMessages(null)
        getSystemService(SensorManager::class.java).unregisterListener(this)
        super.onDetachedFromWindow()
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type == Sensor.TYPE_LIGHT) {
            face?.setNight(event.values[0] < if (face?.night == true) 6f else 2f)
            return
        }
        val x = abs(event.values[0])
        val y = abs(event.values[1])
        val now = x > 5.5f && x > y * 1.6f
        if (now == lying) return
        lying = now
        handler.removeCallbacks(turned)
        if (now) begin() else if (face != null) handler.postDelayed(turned, PATIENCE)
    }

    private val turned = Runnable { if (lying == false) leave() }

    companion object {
        private const val PATIENCE = 1500L

        fun isOn(context: Context): Boolean {
            val resolver = context.contentResolver
            return Settings.Secure.getInt(resolver, Settings.Secure.SCREENSAVER_ENABLED, 0) == 1 &&
                Settings.Secure.getInt(resolver, Settings.Secure.SCREENSAVER_ACTIVATE_ON_SLEEP, 0) == 1 &&
                isChosen(context)
        }

        /** Whether it is the one of the phone, turned on or off. */
        fun isChosen(context: Context) =
            Settings.Secure.getString(context.contentResolver, Settings.Secure.SCREENSAVER_COMPONENTS) == name(context)

        fun turn(context: Context, on: Boolean) {
            val resolver = context.contentResolver
            if (on) Settings.Secure.putString(resolver, Settings.Secure.SCREENSAVER_COMPONENTS, name(context))
            Settings.Secure.putInt(resolver, Settings.Secure.SCREENSAVER_ENABLED, if (on) 1 else 0)
            Settings.Secure.putInt(resolver, Settings.Secure.SCREENSAVER_ACTIVATE_ON_SLEEP, if (on) 1 else 0)
            // In the dark the system would put a clock of its own instead.
            Settings.Secure.putInt(resolver, "low_light_display_behavior_enabled", if (on) 0 else 1)
        }

        private fun name(context: Context) = ComponentName(context, StandBy::class.java).flattenToString()
    }
}

/** The photos of the phone in no order, each for a while and then the next one over it. */
private class StandByPhotos(private val context: Context, private val changed: () -> Unit) {
    private val worker = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val pen = Paint(Paint.FILTER_BITMAP_FLAG)
    private val names = find()
    private var at = 0
    private var before: android.graphics.Bitmap? = null
    private var now: android.graphics.Bitmap? = null
    private var since = 0L
    private var isLoading = false

    val isEmpty
        get() = names.isEmpty()

    private fun find(): List<android.net.Uri> {
        val images = android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val found = ArrayList<android.net.Uri>()
        try {
            context.contentResolver
                .query(images, arrayOf("_id"), "width >= 800", null, "date_added DESC")
                ?.use { while (it.moveToNext() && found.size < 300) found += android.content.ContentUris.withAppendedId(images, it.getLong(0)) }
        } catch (_: SecurityException) {
            // Nobody has allowed them, so the page is not there.
        }
        return found.shuffled()
    }

    private fun load(width: Int, height: Int) {
        if (isLoading || worker.isShutdown) return
        isLoading = true
        val uri = names[at++ % names.size]
        worker.execute {
            val image =
                try {
                    android.graphics.ImageDecoder.decodeBitmap(
                        android.graphics.ImageDecoder.createSource(context.contentResolver, uri)
                    ) { decoder, info, _ ->
                        val scale = maxOf(width / info.size.width.toFloat(), height / info.size.height.toFloat())
                        if (scale < 1f) {
                            decoder.setTargetSize(
                                (info.size.width * scale).roundToInt().coerceAtLeast(1),
                                (info.size.height * scale).roundToInt().coerceAtLeast(1),
                            )
                        }
                    }
                } catch (_: java.io.IOException) {
                    null
                }
            main.post {
                isLoading = false
                if (image != null) {
                    before = now
                    now = image
                }
                since = SystemClock.uptimeMillis()
                changed()
            }
        }
    }

    fun draw(canvas: Canvas, width: Int, height: Int) {
        val age = SystemClock.uptimeMillis() - since
        if (now == null || age > STAY) load(width, height)
        val shown = (age / FADE).coerceIn(0f, 1f)
        if (shown < 1f) before?.let { put(canvas, it, width, height, 1f) } else before = null
        now?.let { put(canvas, it, width, height, shown) }
        if (shown < 1f) changed()
    }

    private fun put(canvas: Canvas, image: android.graphics.Bitmap, width: Int, height: Int, alpha: Float) {
        val scale = maxOf(width / image.width.toFloat(), height / image.height.toFloat())
        pen.alpha = (alpha * 255).roundToInt()
        canvas.save()
        canvas.clipRect(0, 0, width, height)
        canvas.translate((width - image.width * scale) / 2, (height - image.height * scale) / 2)
        canvas.scale(scale, scale)
        canvas.drawBitmap(image, 0f, 0f, pen)
        canvas.restore()
    }

    fun close() {
        worker.shutdownNow()
    }

    private companion object {
        const val STAY = 15_000L
        const val FADE = 900f
    }
}

/** Pages side by side, each with its faces from top to bottom: squares, photos and clocks. */
internal class StandByView(context: Context, private val onLeave: () -> Unit) : View(context) {
    private val memory = context.getSharedPreferences("standby", Context.MODE_PRIVATE)
    private val unit = resources.displayMetrics.density
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()
    private val spring = PathInterpolator(0.2f, 0.9f, 0.25f, 1f)
    private val photos = StandByPhotos(context) { postInvalidateOnAnimation() }
    private val pages = if (photos.isEmpty) intArrayOf(PAIR, CLOCK) else intArrayOf(PAIR, PHOTO, CLOCK)
    private val faces = IntArray(pages.size) { if (pages[it] == PAIR) LEFT.size else if (pages[it] == CLOCK) CLOCKS else 1 }
    private var tracker: VelocityTracker? = null

    /** Where it is, with fractions while it moves. */
    private var across = pages.indexOf(memory.getInt("page", PAIR)).coerceAtLeast(0).toFloat()
    private val down = FloatArray(pages.size) { memory.getInt("face${pages[it]}", 0).toFloat() }
    private var downX = 0f
    private var downY = 0f
    private var fromAcross = 0f
    private var fromDown = 0f
    private var way = 0
    private var moving: android.animation.ValueAnimator? = null

    var night = false
        private set

    init {
        setBackgroundColor(Color.BLACK)
    }

    /** In the dark everything turns red, which does not wake anybody. */
    fun setNight(value: Boolean) {
        if (night == value) return
        night = value
        setLayerType(
            LAYER_TYPE_HARDWARE,
            if (!value) null
            else
                Paint().apply {
                    colorFilter =
                        ColorMatrixColorFilter(
                            ColorMatrix(
                                floatArrayOf(
                                    0.27f, 0.45f, 0.13f, 0f, 0f,
                                    0.02f, 0.03f, 0.01f, 0f, 0f,
                                    0f, 0f, 0f, 0f, 0f,
                                    0f, 0f, 0f, 1f, 0f,
                                )
                            )
                        )
                },
        )
    }

    private val page
        get() = across.roundToInt().coerceIn(0, pages.size - 1)

    @Suppress("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                moving?.cancel()
                tracker = VelocityTracker.obtain()
                downX = event.x
                downY = event.y
                fromAcross = across
                fromDown = down[page]
                way = 0
            }
            MotionEvent.ACTION_MOVE -> {
                val x = event.x - downX
                val y = event.y - downY
                if (way == 0 && maxOf(abs(x), abs(y)) > 10 * unit) way = if (abs(x) > abs(y)) 1 else 2
                if (way == 1) across = resist(fromAcross - x / width, pages.size - 1)
                if (way == 2) down[page] = resist(fromDown - y / height, faces[page] - 1)
                invalidate()
            }
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> {
                tracker?.addMovement(event)
                tracker?.computeCurrentVelocity(1000)
                val fast = 500 * unit
                if (way == 0 && event.actionMasked == MotionEvent.ACTION_UP) onLeave()
                if (way == 1) {
                    val speed = -(tracker?.xVelocity ?: 0f)
                    settle(across, aim(across, fromAcross, speed, fast, pages.size - 1)) { across = it }
                }
                if (way == 2) {
                    val at = page
                    val speed = -(tracker?.yVelocity ?: 0f)
                    settle(down[at], aim(down[at], fromDown, speed, fast, faces[at] - 1)) { down[at] = it }
                }
                tracker?.recycle()
                tracker = null
                return true
            }
        }
        tracker?.addMovement(event)
        return true
    }

    private fun resist(value: Float, last: Int) =
        when {
            value < 0 -> value * 0.3f
            value > last -> last + (value - last) * 0.3f
            else -> value
        }

    private fun aim(now: Float, from: Float, speed: Float, fast: Float, last: Int): Int {
        val start = from.roundToInt()
        val to = if (speed > fast) start + 1 else if (speed < -fast) start - 1 else now.roundToInt()
        return to.coerceIn(0, last)
    }

    private fun settle(from: Float, to: Int, set: (Float) -> Unit) {
        moving =
            android.animation.ValueAnimator.ofFloat(from, to.toFloat()).apply {
                duration = 420
                interpolator = spring
                addUpdateListener {
                    set(it.animatedValue as Float)
                    invalidate()
                }
                start()
            }
        val at = page
        postDelayed({
            memory.edit().putInt("page", pages[page]).putInt("face${pages[at]}", down[at].roundToInt()).apply()
        }, 500)
    }

    override fun onDraw(canvas: Canvas) {
        val now = ZonedDateTime.now()
        for (page in pages.indices) {
            val x = (page - across) * width
            if (abs(x) >= width) continue
            for (face in 0 until faces[page]) {
                val y = (face - down[page]) * height
                if (abs(y) >= height) continue
                canvas.save()
                canvas.translate(x, y)
                when (pages[page]) {
                    PAIR -> pair(canvas, now, LEFT[face])
                    PHOTO -> photo(canvas, now)
                    else -> clock(canvas, now, face)
                }
                canvas.restore()
            }
        }
        if (isAttachedToWindow) {
            // The hand of the seconds never stops, and the rest only has to be on time.
            if (sweeps()) postInvalidateOnAnimation()
            else postInvalidateDelayed(1000 - System.currentTimeMillis() % 1000)
        }
    }

    private fun sweeps() =
        pages[page] == PAIR || pages[page] == CLOCK && down[page].roundToInt() == 1 || across % 1f != 0f

    /** One photo after another, with the time in a corner. */
    private fun photo(canvas: Canvas, now: ZonedDateTime) {
        photos.draw(canvas, width, height)
        font(30 * unit, 600)
        pen.color = Color.WHITE
        pen.textAlign = Paint.Align.RIGHT
        pen.setShadowLayer(8 * unit, 0f, 0f, 0x80000000.toInt())
        canvas.drawText(hour(now) + ":" + "%02d".format(now.minute), width - 34 * unit, 50 * unit, pen)
        pen.clearShadowLayer()
    }

    override fun onDetachedFromWindow() {
        photos.close()
        super.onDetachedFromWindow()
    }

    // Two squares.

    private fun pair(canvas: Canvas, now: ZonedDateTime, digital: Boolean) {
        val side = min(height * 0.82f, width * 0.42f)
        val gap = (width - 2 * side) / 3
        val top = (height - side) / 2
        canvas.save()
        canvas.translate(gap, top)
        if (digital) numbers(canvas, now, side) else hands(canvas, now, side / 2, side / 2, side / 2, true)
        canvas.restore()
        canvas.save()
        canvas.translate(2 * gap + side, top)
        month(canvas, now.toLocalDate(), side)
        canvas.restore()
    }

    private fun numbers(canvas: Canvas, now: ZonedDateTime, side: Float) {
        pen.color = ORANGE
        font(side * 0.52f, 700)
        val line = side * 0.46f
        canvas.drawText(hour(now), side / 2, line, pen)
        pen.color = Color.WHITE
        canvas.drawText("%02d".format(now.minute), side / 2, line + side * 0.46f, pen)
    }

    private fun hour(now: ZonedDateTime) =
        if (DateFormat.is24HourFormat(context)) "%02d".format(now.hour)
        else ((now.hour + 11) % 12 + 1).toString()

    private fun font(size: Float, weight: Int) {
        pen.style = Paint.Style.FILL
        pen.textSize = size
        pen.textAlign = Paint.Align.CENTER
        pen.typeface = Typeface.create(Typeface.DEFAULT, weight, false)
        pen.fontFeatureSettings = "tnum"
        pen.letterSpacing = if (size > 60 * unit) -0.04f else 0f
    }

    private fun month(canvas: Canvas, today: LocalDate, side: Float) {
        val locale = Locale.getDefault()
        val cell = side / 7
        font(side * 0.085f, 700)
        pen.color = RED
        pen.textAlign = Paint.Align.LEFT
        canvas.drawText(today.month.getDisplayName(TextStyle.FULL_STANDALONE, locale).uppercase(locale), cell * 0.22f, side * 0.1f, pen)
        val first = WeekFields.of(locale).firstDayOfWeek
        val start = today.withDayOfMonth(1)
        val skip = (start.dayOfWeek.value - first.value + 7) % 7
        val rows = (skip + today.lengthOfMonth() + 6) / 7
        val step = side * 0.86f / (rows + 1)
        font(side * 0.068f, 600)
        for (i in 0..6) {
            val day = first.plus(i.toLong())
            pen.color = if (day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY) GREY else Color.WHITE
            canvas.drawText(day.getDisplayName(TextStyle.NARROW, locale), cell * (i + 0.5f), side * 0.16f + step * 0.5f, pen)
        }
        for (n in 1..today.lengthOfMonth()) {
            val at = skip + n - 1
            val x = cell * (at % 7 + 0.5f)
            val y = side * 0.16f + step * (at / 7 + 1.5f)
            val day = first.plus((at % 7).toLong())
            if (n == today.dayOfMonth) {
                pen.color = RED
                canvas.drawCircle(x, y - side * 0.024f, side * 0.062f, pen)
            }
            pen.color =
                if (n == today.dayOfMonth) Color.WHITE
                else if (day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY) GREY
                else Color.WHITE
            canvas.drawText(n.toString(), x, y, pen)
        }
    }

    // Clocks alone.

    private fun clock(canvas: Canvas, now: ZonedDateTime, face: Int) {
        when (face) {
            0 -> big(canvas, now, intArrayOf(0xFFFF9F0A.toInt(), 0xFFFFD60A.toInt()))
            1 -> hands(canvas, now, width / 2f, height / 2f, height * 0.44f, false)
            2 -> big(canvas, now, intArrayOf(0xFFFF375F.toInt(), 0xFF5E5CE6.toInt()))
            else -> floating(canvas, now)
        }
        if (face == 3) return
        font(13 * unit, 600)
        pen.color = Color.WHITE
        pen.textAlign = Paint.Align.RIGHT
        val locale = Locale.getDefault()
        if (face == 1) {
            val pattern = DateFormat.getBestDateTimePattern(locale, "EEEd")
            canvas.drawText(
                java.time.format.DateTimeFormatter.ofPattern(pattern, locale).format(now),
                width - 40 * unit,
                height / 2f + 5 * unit,
                pen,
            )
        }
    }

    /** Four figures as wide as the screen. */
    private fun big(canvas: Canvas, now: ZonedDateTime, colors: IntArray) {
        val text = hour(now) + ":" + "%02d".format(now.minute)
        font(100f, 700)
        val size = min(100f * width * 0.86f / pen.measureText(text), height * 1.05f)
        font(size, 700)
        pen.shader =
            android.graphics.LinearGradient(
                0f, height * 0.15f, 0f, height * 0.85f, colors[0], colors[1],
                android.graphics.Shader.TileMode.CLAMP,
            )
        canvas.drawText(text, width / 2f, height / 2f + size * 0.36f, pen)
        pen.shader = null
    }

    /** Figures of colors that lean one over the other. */
    private fun floating(canvas: Canvas, now: ZonedDateTime) {
        val text = hour(now) + "%02d".format(now.minute)
        val size = height * 0.95f
        font(size, 800)
        val step = width * 0.86f / text.length
        text.forEachIndexed { i, figure ->
            val x = width * 0.07f + step * (i + 0.5f)
            pen.color = FLOAT[i % FLOAT.size]
            pen.alpha = 225
            canvas.save()
            canvas.rotate(if (i % 2 == 0) -5f else 6f, x, height / 2f)
            canvas.drawText(figure.toString(), x, height / 2f + size * 0.36f + (if (i % 2 == 0) -6 else 6) * unit, pen)
            canvas.restore()
        }
    }

    private fun hands(canvas: Canvas, now: ZonedDateTime, x: Float, y: Float, radius: Float, plate: Boolean) {
        val inside = if (plate) radius * 0.9f else radius
        if (plate) {
            box.set(x - radius, y - radius, x + radius, y + radius)
            pen.color = 0xFF1C1C1E.toInt()
            canvas.drawRoundRect(box, radius * 0.3f, radius * 0.3f, pen)
            pen.color = Color.WHITE
            canvas.drawCircle(x, y, inside, pen)
        }
        val ink = if (plate) Color.BLACK else Color.WHITE
        for (i in 0 until 60) {
            pen.strokeCap = Paint.Cap.ROUND
            pen.strokeWidth = inside * if (i % 5 == 0) 0.022f else 0.011f
            pen.color = if (i % 5 == 0) ink else GREY
            line(canvas, x, y, i / 60f, inside * 0.9f, inside * 0.96f)
        }
        font(inside * 0.21f, 600)
        pen.color = ink
        for (i in 1..12) {
            val angle = i / 12.0 * 2 * PI
            canvas.drawText(
                i.toString(),
                x + (sin(angle) * inside * 0.74).toFloat(),
                y - (cos(angle) * inside * 0.74).toFloat() + inside * 0.075f,
                pen,
            )
        }
        val seconds = now.second + now.nano / 1e9f
        val minutes = now.minute + seconds / 60
        val hours = now.hour % 12 + minutes / 60
        pen.color = ink
        for ((at, long) in listOf(hours / 12 to 0.5f, minutes / 60 to 0.86f)) {
            pen.strokeWidth = inside * 0.03f
            line(canvas, x, y, at, 0f, inside * 0.18f)
            pen.strokeWidth = inside * 0.066f
            line(canvas, x, y, at, inside * 0.18f, inside * long)
        }
        canvas.drawCircle(x, y, inside * 0.05f, pen)
        pen.color = ORANGE
        pen.strokeWidth = inside * 0.018f
        line(canvas, x, y, seconds / 60, -inside * 0.16f, inside * 0.92f)
        canvas.drawCircle(x, y, inside * 0.034f, pen)
        pen.color = if (plate) Color.WHITE else Color.BLACK
        canvas.drawCircle(x, y, inside * 0.015f, pen)
    }

    private fun line(canvas: Canvas, x: Float, y: Float, turn: Float, from: Float, to: Float) {
        val angle = turn * 2 * PI
        val dx = sin(angle).toFloat()
        val dy = -cos(angle).toFloat()
        canvas.drawLine(x + dx * from, y + dy * from, x + dx * to, y + dy * to, pen)
    }

    private companion object {
        const val PAIR = 0
        const val PHOTO = 1
        const val CLOCK = 2
        const val CLOCKS = 4
        const val ORANGE = 0xFFFF9F0A.toInt()
        const val RED = 0xFFFF453A.toInt()
        const val GREY = 0xFF8E8E93.toInt()

        /** Whether the clock of each pair is written with figures. */
        val LEFT = booleanArrayOf(false, true)
        val FLOAT =
            intArrayOf(0xFFFF375F.toInt(), 0xFFFF9F0A.toInt(), 0xFF30D158.toInt(), 0xFF0A84FF.toInt())
    }
}
