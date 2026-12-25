/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.content.ComponentName
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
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
import android.view.WindowInsets
import android.view.WindowInsetsController
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * What the phone shows while it charges lying on its side: the faces that were chosen, one beside
 * the other.
 */
class StandBy : DreamService(), SensorEventListener {
    private val handler = Handler(Looper.getMainLooper())
    private var face: StandByStage? = null
    private var isInTheDark = false
    private var isNight = false
    private var lying: Boolean? = null
    private val memory by lazy { getSharedPreferences(MEMORY, Context.MODE_PRIVATE) }
    private var isDark = false
    private var still = 0f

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
        val photos = StandByPhotos(this)
        val view = StandByStage(this, photos) { wakeUp() }
        photos.changed = { view.postInvalidateOnAnimation() }
        face = view
        setContentView(view)
        view.windowInsetsController?.apply {
            hide(WindowInsets.Type.systemBars())
            systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        view.alpha = 0f
        // The window is still upright for a moment, and nothing would be in its place.
        view.addOnLayoutChangeListener(
            object : android.view.View.OnLayoutChangeListener {
                override fun onLayoutChange(v: android.view.View, l: Int, t: Int, r: Int, b: Int, ol: Int, ot: Int, or: Int, ob: Int) {
                    if (r - l < b - t) return
                    v.removeOnLayoutChangeListener(this)
                    v.animate().alpha(1f).setDuration(700).start()
                }
            }
        )
        look.run()
        rest()
    }

    private val darken = Runnable {
        val waits = memory.getInt(OFF, AUTOMATIC)
        // By itself it only goes off when there is no light around either.
        if (waits == NEVER) return@Runnable
        if (waits == AUTOMATIC && !isInTheDark) {
            rest()
            return@Runnable
        }
        light(false)
    }

    /** Counts again from now until the screen goes off. */
    private fun rest() {
        handler.removeCallbacks(darken)
        when (memory.getInt(OFF, AUTOMATIC)) {
            AUTOMATIC -> handler.postDelayed(darken, 5 * 60_000L)
            SOON -> handler.postDelayed(darken, 20_000L)
        }
    }

    private fun light(on: Boolean) {
        isDark = !on
        face?.animate()?.alpha(if (on) 1f else 0f)?.setDuration(if (on) 300 else 900)?.start()
        window.attributes = window.attributes.apply { screenBrightness = if (on) -1f else 0f }
        if (on) rest()
    }

    override fun dispatchTouchEvent(event: android.view.MotionEvent): Boolean {
        if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN) {
            if (isDark) {
                // This finger only wants to see.
                light(true)
                return false
            }
            rest()
        }
        return super.dispatchTouchEvent(event)
    }

    /** In the dark everything turns red, which does not wake anybody. */
    private fun redden(value: Boolean) {
        val view = face ?: return
        if (isNight == value) return
        isNight = value
        view.setLayerType(
            android.view.View.LAYER_TYPE_HARDWARE,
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

    /** What the sky does, every half an hour while it is seen. */
    private val look =
        object : Runnable {
            override fun run() {
                val almanac = Almanac.of(this@StandBy)
                almanac.cities.firstOrNull()?.let { city ->
                    scope.launch {
                        almanac.look(city)
                        face?.invalidate()
                    }
                }
                handler.postDelayed(this, 30 * 60_000L)
            }
        }
    private val scope = MainScope()

    private fun leave() {
        getSystemService(PowerManager::class.java)
            .goToSleep(SystemClock.uptimeMillis(), PowerManager.GO_TO_SLEEP_REASON_TIMEOUT, PowerManager.GO_TO_SLEEP_FLAG_NO_DOZE)
        finish()
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacksAndMessages(null)
        scope.cancel()
        getSystemService(SensorManager::class.java).unregisterListener(this)
        super.onDetachedFromWindow()
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type == Sensor.TYPE_LIGHT) {
            isInTheDark = event.values[0] < if (isInTheDark) 6f else 2f
            redden(isInTheDark && memory.getBoolean(NIGHT, true))
            return
        }
        val force = abs(event.values[0]) + abs(event.values[1]) + abs(event.values[2])
        if (isDark && still != 0f && abs(force - still) > 1.1f && memory.getBoolean(MOTION, true)) light(true)
        still = force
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
        const val MEMORY = "standby"
        /** When the screen goes off, and the three answers. */
        const val OFF = "off"
        const val AUTOMATIC = 0
        const val SOON = 1
        const val NEVER = 2
        const val NIGHT = "night"
        const val MOTION = "motion"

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

/** The photos of an album in no order, each for a while and then the next one over it. */
internal class StandByPhotos(private val context: Context) {
    private val worker = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val pen = Paint(Paint.FILTER_BITMAP_FLAG)
    private val reels = arrayOfNulls<Reel>(ALBUMS.size)

    /** What is asked to draw again when there is another photo. */
    var changed: () -> Unit = {}

    val isEmpty
        get() = reel(0).names.isEmpty()

    private fun reel(album: Int) = reels[album] ?: Reel(find(album)).also { reels[album] = it }

    private fun find(album: Int): List<android.net.Uri> {
        val images = android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val found = ArrayList<android.net.Uri>()
        val which =
            when (album) {
                1 -> "width >= 800 AND is_favorite = 1"
                2 -> "width >= 800 AND bucket_display_name = 'Camera'"
                else -> "width >= 800"
            }
        try {
            context.contentResolver
                .query(images, arrayOf("_id"), which, null, "date_added DESC")
                ?.use { while (it.moveToNext() && found.size < 300) found += android.content.ContentUris.withAppendedId(images, it.getLong(0)) }
        } catch (_: SecurityException) {
            // Nobody has allowed them, so the face is not there.
        }
        return found.shuffled()
    }

    fun draw(canvas: Canvas, width: Int, height: Int, album: Int) {
        val chosen = reel(album.coerceIn(0, ALBUMS.size - 1))
        // An album with nothing in it shows all of them.
        (if (chosen.names.isEmpty()) reel(0) else chosen).draw(canvas, width, height)
    }

    fun close() {
        worker.shutdownNow()
    }

    private inner class Reel(val names: List<android.net.Uri>) {
        private var at = 0
        private var before: android.graphics.Bitmap? = null
        private var now: android.graphics.Bitmap? = null
        private var since = 0L
        private var isLoading = false

        private fun load() {
            if (isLoading || worker.isShutdown || names.isEmpty()) return
            isLoading = true
            val screen = context.resources.displayMetrics
            val width = maxOf(screen.widthPixels, screen.heightPixels)
            val height = min(screen.widthPixels, screen.heightPixels)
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
            if (now == null || age > STAY) load()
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
    }

    companion object {
        val ALBUMS = listOf(R.string.standby_album_all, R.string.standby_album_favourites, R.string.standby_album_camera)
        private const val STAY = 15_000L
        private const val FADE = 900f
    }
}
