/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.animation.ValueAnimator
import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.util.Log
import android.view.Choreographer
import android.view.MotionEvent
import android.view.SurfaceHolder
import androidx.annotation.DrawableRes
import java.io.File
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

/** The paintings whose eyes can move, and the same eyes without pupils. */
internal enum class Sitter(val picture: String, @DrawableRes val eyes: Int) {
    LISA("angel_lisa", R.drawable.living_angel_lisa),
    LISA_DUSK("angel_lisa_dusk", R.drawable.living_angel_lisa_dusk);

    fun load(context: Context, config: Bitmap.Config): LivingPainting? {
        val options =
            BitmapFactory.Options().apply {
                inPreferredConfig = config
                inScaled = false
            }
        val painting = BitmapFactory.decodeFile("$PAINTINGS/$picture.webp", options) ?: return null
        val bare = BitmapFactory.decodeResource(context.resources, eyes, options) ?: return null
        return LivingPainting(painting, bare)
    }

    companion object {
        private const val PAINTINGS = "/product/media/angel/wallpapers"
        private const val KEY = "sitter"

        /** The wallpaper has to find it before the first unlock. */
        fun preferences(context: Context): SharedPreferences =
            context
                .createDeviceProtectedStorageContext()
                .getSharedPreferences("living", Context.MODE_PRIVATE)

        fun current(context: Context): Sitter {
            val name = preferences(context).getString(KEY, null)
            return entries.firstOrNull { it.name == name } ?: LISA
        }

        /** Hangs [sitter] on the home and lock screens. Returns whether it worked. */
        fun hang(context: Context, sitter: Sitter): Boolean {
            preferences(context).edit().putString(KEY, sitter.name).apply()
            val manager = context.getSystemService(WallpaperManager::class.java) ?: return false
            return manager.setWallpaperComponentWithFlags(
                ComponentName(context, LivingWallpaper::class.java),
                WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK,
            )
        }
    }
}

/**
 * A painting of La Lisa that can look elsewhere and close its eyes.
 *
 * Everything that moves is a piece of the painting itself, so the strokes are never lost. The
 * geometry is in pixels of the painting.
 */
internal class LivingPainting(private val painting: Bitmap, private val bare: Bitmap) {
    /** From -1 to 1 on each axis. Zero is how it was painted. */
    var gazeX = 0f
    var gazeY = 0f
    /** Zero is how it was painted, and one is closed. */
    var closed = 0f

    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val edge =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF2B331F.toInt()
            strokeWidth = 5f
        }
    private val target = RectF()

    /** Covers [width] by [height] from the center, as Android does with still wallpapers. */
    fun draw(canvas: Canvas, width: Float, height: Float) {
        val scale = scale(width, height)
        canvas.save()
        canvas.translate(
            (width - painting.width * scale) / 2,
            (height - painting.height * scale) / 2,
        )
        canvas.scale(scale, scale)
        canvas.drawBitmap(painting, 0f, 0f, paint)
        // Untouched while it rests.
        if (gazeX != 0f || gazeY != 0f) {
            canvas.drawBitmap(bare, null, EYES, paint)
            Eyes.forEach { canvas.pupil(it) }
        }
        if (closed > 0f) Eyes.forEach { canvas.lid(it) }
        canvas.restore()
    }

    /** Where the point between the eyes is once drawn at that size. */
    fun eyesAt(width: Float, height: Float): Pair<Float, Float> {
        val scale = scale(width, height)
        return width / 2 + (EYES.centerX() - painting.width / 2f) * scale to
            height / 2 + (EYES.centerY() - painting.height / 2f) * scale
    }

    fun scale(width: Float, height: Float) =
        max(width / painting.width, height / painting.height)

    private fun Canvas.pupil(eye: Eye) {
        val aside = gazeX * if (gazeX < 0) eye.left else eye.right
        save()
        clipPath(eye.white)
        // The top stays under the eyelid, so it gets longer or shorter.
        target.set(eye.pupil)
        target.offset(aside, 0f)
        target.bottom += gazeY * 22
        drawBitmap(painting, eye.pupil, target, paint)
        restore()
    }

    private fun Canvas.lid(eye: Eye) {
        val rim = eye.lid.bottom + (eye.bottom - eye.lid.bottom) * closed
        save()
        clipPath(eye.whole)
        target.set(eye.lid)
        target.bottom = rim
        drawBitmap(painting, eye.lid, target, paint)
        drawLine(target.left, rim, target.right, rim, edge)
        restore()
    }

    private class Eye(
        outline: List<Pair<Int, Int>>,
        val pupil: Rect,
        /** The part of the eyelid that is stretched, down to just above its rim. */
        val lid: Rect,
        val bottom: Float,
        /** How far the pupil goes to each side. */
        val left: Float,
        val right: Float,
    ) {
        val white = outline.path(0)
        /** Includes the rim of the eyelid, which goes down with it. */
        val whole = Path(white).apply { op(outline.path(-14), Path.Op.UNION) }

        private fun List<Pair<Int, Int>>.path(shift: Int) =
            Path().apply {
                forEachIndexed { i, (x, y) ->
                    if (i == 0) moveTo(x.toFloat(), y + shift.toFloat())
                    else lineTo(x.toFloat(), y + shift.toFloat())
                }
                close()
            }
    }

    private companion object {
        /** The box of the images without pupils, as in vendor/angel/art/living.py. */
        val EYES = Rect(270, 1770, 650, 1980)

        val Eyes =
            listOf(
                Eye(
                    listOf(294 to 1794, 425 to 1793, 426 to 1863, 400 to 1871, 355 to 1878, 312 to 1898, 301 to 1880),
                    pupil = Rect(369, 1790, 416, 1874),
                    lid = Rect(286, 1740, 430, 1784),
                    bottom = 1896f,
                    left = 62f,
                    right = 5f,
                ),
                Eye(
                    listOf(
                        431 to 1797, 525 to 1791, 631 to 1808, 623 to 1868, 608 to 1900, 585 to 1930,
                        555 to 1947, 515 to 1952, 475 to 1937, 448 to 1900, 436 to 1865,
                    ),
                    pupil = Rect(528, 1790, 586, 1900),
                    lid = Rect(430, 1735, 640, 1782),
                    bottom = 1951f,
                    left = 82f,
                    right = 30f,
                ),
            )
    }
}

/**
 * La Lisa keeps an eye on whoever uses the phone: it follows the finger, glances around when bored
 * and closes its eyes if poked.
 *
 * A frame is drawn only while something moves, which is well under a second each time.
 */
class LivingWallpaper : WallpaperService() {
    override fun onCreateEngine(): Engine = Sitting()

    private inner class Sitting :
        Engine(), Choreographer.FrameCallback, SharedPreferences.OnSharedPreferenceChangeListener {
        private val handler = Handler(Looper.getMainLooper())
        private val preferences = Sitter.preferences(this@LivingWallpaper)
        private val power = getSystemService(PowerManager::class.java)
        private var sitter = Sitter.current(this@LivingWallpaper)
        private var painting: LivingPainting? = null
        private var width = 0f
        private var height = 0f

        private var targetX = 0f
        private var targetY = 0f
        /** When the current blink began, in the time of the frames, and how long it takes. */
        private var blinkStart = 0L
        private var blinkLength = 0L
        private var lastFrame = 0L
        private var running = false

        private val idle = Runnable { wander() }
        private val rest = Runnable { look(0f, 0f) }

        override fun onCreate(holder: SurfaceHolder) {
            super.onCreate(holder)
            setTouchEventsEnabled(true)
            preferences.registerOnSharedPreferenceChangeListener(this)
            load()
        }

        override fun onDestroy() {
            super.onDestroy()
            preferences.unregisterOnSharedPreferenceChangeListener(this)
            stop()
        }

        override fun onSharedPreferenceChanged(from: SharedPreferences, key: String?) {
            val next = Sitter.current(this@LivingWallpaper)
            if (next == sitter) return
            sitter = next
            load()
            draw()
            note()
            notifyColorsChanged()
        }

        private fun load() {
            painting = sitter.load(this@LivingWallpaper, Bitmap.Config.HARDWARE)
            if (painting == null) Log.e(TAG, "${sitter.picture} is missing")
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            this.width = width.toFloat()
            this.height = height.toFloat()
            draw()
        }

        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) {
            super.onSurfaceRedrawNeeded(holder)
            draw()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            super.onSurfaceDestroyed(holder)
            stop()
            width = 0f
        }

        override fun onVisibilityChanged(visible: Boolean) {
            super.onVisibilityChanged(visible)
            stop()
            painting?.run {
                gazeX = 0f
                gazeY = 0f
                closed = 0f
            }
            targetX = 0f
            targetY = 0f
            if (visible) {
                note()
                draw()
                handler.postDelayed(idle, 1200)
            }
        }

        override fun onComputeColors(): WallpaperColors? {
            val options = BitmapFactory.Options().apply { inSampleSize = 8 }
            val file = File("/product/media/angel/wallpapers/${sitter.picture}.webp")
            return BitmapFactory.decodeFile(file.path, options)?.let(WallpaperColors::fromBitmap)
        }

        override fun onTouchEvent(event: MotionEvent) {
            val painting = painting ?: return
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN,
                MotionEvent.ACTION_MOVE -> {
                    val (eyesX, eyesY) = painting.eyesAt(width, height)
                    val x = event.x - eyesX
                    val y = event.y - eyesY
                    val near = 150 * painting.scale(width, height)
                    if (event.actionMasked == MotionEvent.ACTION_DOWN && x * x + y * y < near * near) {
                        blink(POKED)
                    } else {
                        look(x / (width * 0.4f), y / (height * 0.35f))
                    }
                }
                MotionEvent.ACTION_UP,
                MotionEvent.ACTION_CANCEL -> handler.postDelayed(rest, 1800)
            }
        }

        /** Something small to do now and then. */
        private fun wander() {
            if (!isVisible) return
            handler.postDelayed(idle, Random.nextLong(3500, 9000))
            // Nothing that is not asked for while saving battery or without animations.
            if (power?.isPowerSaveMode == true || !ValueAnimator.areAnimatorsEnabled()) return
            if (targetX == 0f && targetY == 0f && Random.nextInt(4) == 0) {
                look(-Random.nextFloat(), Random.nextFloat() * 1.4f - 1f)
                handler.postDelayed(rest, Random.nextLong(900, 2200))
            } else {
                blink(BLINK)
            }
        }

        private fun look(x: Float, y: Float) {
            handler.removeCallbacks(rest)
            targetX = x.coerceIn(-1f, 1f)
            targetY = y.coerceIn(-1f, 1f)
            run()
        }

        private fun blink(length: Long) {
            if (blinkLength != 0L) return
            blinkStart = SystemClock.uptimeMillis()
            blinkLength = length
            run()
        }

        private fun run() {
            if (running || !isVisible) return
            running = true
            lastFrame = 0L
            Choreographer.getInstance().postFrameCallback(this)
        }

        private fun stop() {
            running = false
            blinkLength = 0L
            handler.removeCallbacks(idle)
            handler.removeCallbacks(rest)
            Choreographer.getInstance().removeFrameCallback(this)
        }

        override fun doFrame(nanos: Long) {
            if (!running) return
            val painting = painting ?: return stop()
            val now = nanos / 1_000_000
            val passed = if (lastFrame == 0L) 16L else (now - lastFrame).coerceIn(1, 50)
            lastFrame = now

            // The same speed whatever the refresh rate is.
            val step = 1 - exp(-passed / 90f)
            painting.gazeX = approach(painting.gazeX, targetX, step)
            painting.gazeY = approach(painting.gazeY, targetY, step)
            if (blinkLength != 0L) {
                val done = (now - blinkStart).coerceAtLeast(0) / blinkLength.toFloat()
                // Goes over the top, so that they stay closed for a moment.
                painting.closed = (sin(done.coerceAtMost(1f) * Math.PI.toFloat()) * 1.3f).coerceIn(0f, 1f)
                if (done >= 1f) {
                    painting.closed = 0f
                    blinkLength = 0L
                }
            }
            draw()
            val still =
                painting.gazeX == targetX && painting.gazeY == targetY && blinkLength == 0L
            if (still) running = false else Choreographer.getInstance().postFrameCallback(this)
        }

        private fun approach(from: Float, to: Float, step: Float): Float {
            val next = from + (to - from) * step
            return if (abs(to - next) < 0.01f) to else next
        }

        private fun draw() {
            val painting = painting ?: return
            if (width <= 0f || !surfaceHolder.surface.isValid) return
            try {
                val canvas = surfaceHolder.lockHardwareCanvas() ?: return
                try {
                    painting.draw(canvas, width, height)
                } finally {
                    surfaceHolder.unlockCanvasAndPost(canvas)
                }
            } catch (e: IllegalStateException) {
                // The surface went away between the check and the drawing.
                Log.w(TAG, "Could not draw", e)
            }
        }

        /** Tells SystemUI which figure the clock of the lock screen stands behind. */
        private fun note() {
            if (isPreview) return
            val manager = getSystemService(WallpaperManager::class.java) ?: return
            val lock = manager.getWallpaperId(WallpaperManager.FLAG_LOCK)
            val id =
                when {
                    lock < 0 -> manager.getWallpaperId(WallpaperManager.FLAG_SYSTEM)
                    wallpaperFlags and WallpaperManager.FLAG_LOCK != 0 -> lock
                    // Something else is on the lock screen.
                    else -> return
                }
            if (id > 0) Figure.note(this@LivingWallpaper, id, sitter.picture)
        }
    }

    private companion object {
        const val TAG = "AngelStudio"
        const val BLINK = 420L
        const val POKED = 1500L
    }
}
