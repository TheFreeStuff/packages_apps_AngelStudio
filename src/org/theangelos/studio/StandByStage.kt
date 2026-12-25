/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.PathInterpolator
import androidx.core.graphics.ColorUtils
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The faces side by side. Held, they turn into cards, which can be changed, thrown away or
 * followed by new ones.
 */
internal class StandByStage(context: Context, private val photos: StandByPhotos, private val onLeave: () -> Unit) :
    View(context) {
    private enum class Mode { SHOW, CARDS, TUNE, SHOP }

    private val memory = context.getSharedPreferences(StandBy.MEMORY, Context.MODE_PRIVATE)
    private val painter = StandByPainter(context, photos)
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()
    private val path = Path()
    private val spring = PathInterpolator(0.2f, 0.9f, 0.25f, 1f)
    private val locale = Locale.getDefault()
    private val faces = (StandFace.read(memory) ?: StandFace.few(!photos.isEmpty)).toMutableList()

    private var mode = Mode.SHOW
    /** How much of each thing there is, from 0 to 1. */
    private var edit = 0f
    private var tune = 0f
    private var shop = 0f
    private var hint = 0f
    private var ring = 0f
    private var dots = 0f

    /** The face in the middle, with fractions while it moves. */
    private var at = memory.getInt("at", 0).coerceIn(0, faces.size - 1).toFloat()

    // While a face is changed.
    private var before: StandFace? = null
    private var tab = 0
    private var tabAt = 0f
    private var pick = 0f
    private var side = 0
    private var menu = false

    // The card that is about to go.
    private var lift = 0f

    // The gallery.
    private var shopY = 0f
    private val shopX = FloatArray(FaceKind.entries.size)

    private var tracker: VelocityTracker? = null
    private var downX = 0f
    private var downY = 0f
    private var from = 0f
    private var way = 0
    private var held = false
    private val moving = HashMap<String, ValueAnimator>()

    private val unit
        get() = height / HIGH

    private val across
        get() = if (height == 0) 817f else width / unit

    private val face
        get() = faces.getOrNull(at.roundToInt())

    init {
        setBackgroundColor(Color.BLACK)
        contentDescription = context.getString(R.string.ios_standby)
        painter.look()
        run("ring", 1f, 500) { ring = it }
        postDelayed({ run("ring", 0f, 500) { ring = it } }, 3500)
    }

    private fun value(name: String) =
        when (name) {
            "ring" -> ring
            "hint" -> hint
            "edit" -> edit
            "tune" -> tune
            "shop" -> shop
            "dots" -> dots
            "at" -> at
            "tab" -> tabAt
            "pick" -> pick
            "lift" -> lift
            "roll0" -> painter.roll[0]
            "roll1" -> painter.roll[1]
            "shopY" -> shopY
            else -> 0f
        }

    private fun run(name: String, to: Float, time: Long = 460, done: () -> Unit = {}, set: (Float) -> Unit) {
        moving.remove(name)?.cancel()
        val start = value(name)
        if (start == to) {
            done()
            return
        }
        moving[name] =
            ValueAnimator.ofFloat(start, to).apply {
                duration = time
                interpolator = spring
                addUpdateListener {
                    set(it.animatedValue as Float)
                    invalidate()
                    if (it.animatedFraction == 1f) done()
                }
                start()
            }
    }

    private fun save() {
        StandFace.write(memory, faces)
        memory.edit().putInt("at", at.roundToInt().coerceIn(0, faces.size - 1)).apply()
    }

    private val quiet = Runnable {
        run("hint", 0f) { hint = it }
        run("dots", 0f) { dots = it }
    }

    private fun tell() {
        removeCallbacks(quiet)
        run("hint", 1f) { hint = it }
        postDelayed(quiet, 2200)
    }

    private fun turn(to: Mode) {
        mode = to
        menu = false
        removeCallbacks(quiet)
        run("hint", 0f) { hint = it }
        run("dots", 0f) { dots = it }
        run("edit", if (to == Mode.SHOW) 0f else 1f) { edit = it }
        run("tune", if (to == Mode.TUNE) 1f else 0f) { tune = it }
        run("shop", if (to == Mode.SHOP) 1f else 0f) { shop = it }
        if (to != Mode.CARDS) run("lift", 0f) { lift = it }
    }

    // What is seen.

    override fun onDraw(canvas: Canvas) {
        if (height == 0) return
        val now = ZonedDateTime.now()
        painter.across = across
        canvas.save()
        canvas.scale(unit, unit)
        if (shop < 1f) cards(canvas, now)
        if (hint > 0) pages(canvas)
        if (ring > 0) ring(canvas)
        if (edit > 0 && tune < 1) buttons(canvas, edit * (1 - tune))
        if (tune > 0) tune(canvas, now)
        if (shop > 0) shop(canvas)
        canvas.restore()
        if (!isAttachedToWindow || moving.values.any { it.isRunning }) return
        if (shop < 1f && faces.withIndex().any { (i, one) -> abs(i - at) < 1.6f && painter.sweeps(one) }) {
            postInvalidateOnAnimation()
        } else {
            postInvalidateDelayed(1000 - System.currentTimeMillis() % 1000)
        }
    }

    private fun mix(a: Float, b: Float, part: Float) = a + (b - a) * part

    private val scale
        get() = mix(mix(mix(1f, 0.926f, hint), CARD, edit), TUNED, tune)

    private val pitch
        get() = mix(across, across * CARD + 35f, edit)

    private fun cards(canvas: Canvas, now: ZonedDateTime) {
        val s = scale
        // Nobody sees the hour while the face is changed, so it is always the same and fits.
        val shown = if (edit > 0.5f) now.with(LocalTime.of(9, 41, 21)) else now
        for (i in 0..faces.size) {
            val away = i - at
            val x = across / 2 + away * pitch
            val half = across * s / 2
            if (x + half < 0 || x - half > across) continue
            if (i == faces.size && edit == 0f) continue
            val alpha = if (abs(away) < 0.5f) 1f else 1 - tune
            if (alpha <= 0f) continue
            val up = if (abs(away) < 0.5f) lift * 78f else 0f
            box.set(x - half, HIGH / 2 * (1 - s) - up, x + half, HIGH / 2 * (1 + s) - up)
            val round = mix(mix(0f, 40f, hint), 36f, edit)
            canvas.save()
            path.rewind()
            path.addRoundRect(box, round, round, Path.Direction.CW)
            if (round > 0.5f) canvas.clipPath(path) else canvas.clipRect(box)
            if (i == faces.size) {
                canvas.drawColor(0xFF1C1C1E.toInt())
                canvas.restore()
                disc(canvas, x, HIGH / 2, 39f, 0xFF2C2C2E.toInt(), 1f)
                plus(canvas, x, HIGH / 2, 13f, 1f)
            } else {
                canvas.translate(box.left, box.top)
                canvas.scale(s, s)
                painter.dots = if (abs(away) < 0.5f) dots else 0f
                val isRolling = abs(away) < 0.5f && mode == Mode.SHOW
                painter.isRolling = isRolling
                painter.draw(canvas, faces[i], shown)
                canvas.restore()
                if (edit > 0) {
                    pen.shader = null
                    pen.style = Paint.Style.STROKE
                    if (tune > 0 && abs(away) < 0.5f) {
                        box.inset(-3f * tune, -3f * tune)
                        pen.strokeWidth = 2f
                        pen.color = fade(Color.WHITE, tune)
                        canvas.drawRoundRect(box, round * 0.9f, round * 0.9f, pen)
                        if (isSided()) sided(canvas)
                    } else {
                        pen.strokeWidth = 1.4f
                        pen.color = fade(0x40FFFFFF, edit)
                        canvas.drawRoundRect(box, round, round, pen)
                    }
                    pen.style = Paint.Style.FILL
                }
            }
            if (alpha < 1f) {
                pen.shader = null
                pen.color = fade(Color.BLACK, 1 - alpha)
                box.inset(-4f, -4f)
                canvas.drawRect(box, pen)
            }
            // Its name, over it.
            val said = edit * (1 - tune) * (1 - min(1f, abs(away) * 1.6f))
            if (said > 0) {
                val name = if (i == faces.size) R.string.standby_add else faces[i].kind.title
                words(15f, 700, fade(Color.WHITE, said), Paint.Align.CENTER)
                pen.letterSpacing = 0.02f
                canvas.drawText(context.getString(name).uppercase(locale), x, 45f, pen)
            }
        }
    }

    private fun isSided() = face?.tabs?.getOrNull(tab) == FaceTab.WIDGETS

    /** Which of the two widgets is being chosen. */
    private fun sided(canvas: Canvas) {
        val s = scale
        val middle = across / 2
        val kind = face?.kind
        val sign = if (side == 0) -1 else 1
        when (kind) {
            FaceKind.MODULAR -> {
                val far = across * s / 2 - 8
                box.set(min(middle, middle + sign * far) + 4, HIGH / 2 * (1 - s) + 8, max(middle, middle + sign * far) - 4, HIGH / 2 * (1 + s) - 8)
                canvas.drawRoundRect(box, 24f, 24f, pen)
            }
            FaceKind.ANALOG -> {
                val x = middle + sign * across * 0.18f * s
                box.set(x - 34, HIGH / 2 - 12, x + 34, HIGH / 2 + 12)
                canvas.drawRoundRect(box, 12f, 12f, pen)
            }
            else -> {
                val x = middle + (across * 0.735f - middle) * s
                val y = HIGH / 2 + (if (side == 0) 70f - HIGH / 2 else 312f - HIGH / 2) * s
                box.set(x - 7, y - 13, x + 74, y + 13)
                canvas.drawRoundRect(box, 12f, 12f, pen)
            }
        }
    }

    /** The faces that there are, as dots. The last ones are smaller if there are more. */
    private fun pages(canvas: Canvas) {
        val some = faces.size
        val wide = 14f * some + 11f
        val left = across / 2 - wide / 2
        pen.shader = null
        pen.style = Paint.Style.FILL
        pen.color = fade(0xB32C2C2E.toInt(), hint)
        box.set(left, 344f, left + wide, 366f)
        canvas.drawRoundRect(box, 11f, 11f, pen)
        for (i in 0 until some) {
            val near = 1 - min(1f, abs(i - at))
            pen.color = fade(ColorUtils.blendARGB(0x73FFFFFF, Color.WHITE, near), hint)
            val far = abs(i - at)
            val r = if (some > 5 && far > 4) 1.7f else if (some > 5 && far > 3) 2.7f else 3.8f
            canvas.drawCircle(left + 12.5f + 14f * i, 355f, r, pen)
        }
    }

    /** How charged it is, for a moment after it is put to charge. */
    private fun ring(canvas: Canvas) {
        val x = across - 51f
        pen.shader = null
        pen.style = Paint.Style.STROKE
        pen.strokeCap = Paint.Cap.ROUND
        pen.strokeWidth = 6f
        pen.color = fade(0x4030D158, ring)
        canvas.drawCircle(x, 43f, 27f, pen)
        pen.color = fade(0xFF30D158.toInt(), ring)
        box.set(x - 27, 16f, x + 27, 70f)
        canvas.drawArc(box, -90f, 360 * painter.charge * ring, false, pen)
        pen.style = Paint.Style.FILL
        path.rewind()
        path.moveTo(x + 2.5f, 31f)
        path.lineTo(x - 7.5f, 45.5f)
        path.lineTo(x - 0.8f, 45.5f)
        path.lineTo(x - 2.5f, 55f)
        path.lineTo(x + 7.5f, 40.5f)
        path.lineTo(x + 0.8f, 40.5f)
        path.close()
        canvas.drawPath(path, pen)
    }

    private fun words(size: Float, weight: Int, color: Int, align: Paint.Align) {
        pen.shader = null
        pen.style = Paint.Style.FILL
        pen.textSize = size
        pen.color = color
        pen.textAlign = align
        pen.letterSpacing = 0f
        pen.typeface = Typeface.create(Typeface.DEFAULT, weight, false)
    }

    private fun fade(color: Int, part: Float) =
        ColorUtils.setAlphaComponent(color, (Color.alpha(color) * part.coerceIn(0f, 1f)).toInt())

    private fun disc(canvas: Canvas, x: Float, y: Float, r: Float, color: Int, alpha: Float) {
        pen.shader = null
        pen.style = Paint.Style.FILL
        pen.color = fade(color, alpha)
        canvas.drawCircle(x, y, r, pen)
        rim(y - r, y + r, alpha)
        canvas.drawCircle(x, y, r - 0.6f, pen)
        pen.shader = null
        pen.style = Paint.Style.FILL
    }

    /** The light that the glass catches at its edge. */
    private fun rim(top: Float, bottom: Float, alpha: Float) {
        pen.style = Paint.Style.STROKE
        pen.strokeWidth = 1.2f
        pen.shader =
            LinearGradient(
                0f, top, 0f, bottom,
                intArrayOf(fade(0x59FFFFFF, alpha), fade(0x14FFFFFF, alpha), fade(0x33FFFFFF, alpha)), null,
                Shader.TileMode.CLAMP,
            )
    }

    private fun pill(canvas: Canvas, x: Float, y: Float, wide: Float, high: Float, color: Int, alpha: Float) {
        box.set(x - wide / 2, y - high / 2, x + wide / 2, y + high / 2)
        pen.shader = null
        pen.style = Paint.Style.FILL
        pen.color = fade(color, alpha)
        canvas.drawRoundRect(box, high / 2, high / 2, pen)
        rim(box.top, box.bottom, alpha)
        box.inset(0.6f, 0.6f)
        canvas.drawRoundRect(box, high / 2, high / 2, pen)
        pen.shader = null
        pen.style = Paint.Style.FILL
    }

    private fun strokes(canvas: Canvas, color: Int, wide: Float) {
        pen.shader = null
        pen.style = Paint.Style.STROKE
        pen.strokeCap = Paint.Cap.ROUND
        pen.strokeJoin = Paint.Join.ROUND
        pen.strokeWidth = wide
        pen.color = color
        canvas.drawPath(path, pen)
        pen.style = Paint.Style.FILL
    }

    private fun plus(canvas: Canvas, x: Float, y: Float, arm: Float, alpha: Float) {
        path.rewind()
        path.moveTo(x - arm, y)
        path.lineTo(x + arm, y)
        path.moveTo(x, y - arm)
        path.lineTo(x, y + arm)
        strokes(canvas, fade(Color.WHITE, alpha), 3.4f)
    }

    private fun cross(canvas: Canvas, x: Float, y: Float, arm: Float, alpha: Float) {
        path.rewind()
        path.moveTo(x - arm, y - arm)
        path.lineTo(x + arm, y + arm)
        path.moveTo(x + arm, y - arm)
        path.lineTo(x - arm, y + arm)
        strokes(canvas, fade(Color.WHITE, alpha), 2.8f)
    }

    private fun tick(canvas: Canvas, x: Float, y: Float, big: Float, alpha: Float) {
        path.rewind()
        path.moveTo(x - big, y + big * 0.1f)
        path.lineTo(x - big * 0.25f, y + big * 0.85f)
        path.lineTo(x + big, y - big * 0.85f)
        strokes(canvas, fade(Color.WHITE, alpha), 2.6f)
    }

    /** What is under the cards. */
    private fun buttons(canvas: Canvas, alpha: Float) {
        val one = face
        val near = 1 - min(1f, abs(at - at.roundToInt()) * 2)
        if (one != null) {
            val show = alpha * near * (1 - lift)
            // It takes something of the colour of its face.
            val color = ColorUtils.blendARGB(0xFF1C1C1E.toInt(), painter.ground(one), 0.14f)
            if (show > 0) {
                pill(canvas, across / 2, BUTTONS, 157f, 45f, color, show)
                words(15.5f, 600, fade(Color.WHITE, show), Paint.Align.CENTER)
                canvas.drawText(context.getString(R.string.standby_customize), across / 2, BUTTONS + 5.5f, pen)
                disc(canvas, across - 38, BUTTONS, 22.5f, color, show)
                plus(canvas, across - 38, BUTTONS, 8.5f, show)
            }
        }
        if (lift > 0) {
            disc(canvas, across / 2, 300f, 25f, 0xFFFF3B40.toInt(), alpha * lift)
            path.rewind()
            val x = across / 2
            path.moveTo(x - 9, 292f)
            path.lineTo(x + 9, 292f)
            path.moveTo(x - 3.5f, 292f)
            path.lineTo(x - 3.5f, 288.5f)
            path.lineTo(x + 3.5f, 288.5f)
            path.lineTo(x + 3.5f, 292f)
            path.moveTo(x - 7, 292f)
            path.lineTo(x - 6, 311f)
            path.lineTo(x + 6, 311f)
            path.lineTo(x + 7, 292f)
            strokes(canvas, fade(Color.WHITE, alpha * lift), 2.2f)
        }
    }

    // Changing one.

    /** How many answers the tab has at the side, and which one is worn. */
    private fun answers(one: StandFace, what: FaceTab): Int =
        when (what) {
            FaceTab.STYLE,
            FaceTab.POSITION -> StandFace.styles(one.kind)
            FaceTab.COLOR -> HUES.size + first(one)
            FaceTab.INFO -> if (one.style == 1) 0 else 3
            FaceTab.CONTENT -> StandByPhotos.ALBUMS.size
            FaceTab.WIDGETS -> if (one.kind == FaceKind.MODULAR) HalfWidget.entries.size else SmallWidget.entries.size
            FaceTab.NUMERALS -> 0
        }

    /** The dashboard and the photos have colours of their own before the others. */
    private fun first(one: StandFace) = if (one.kind == FaceKind.MODULAR || one.kind == FaceKind.PHOTOS) 1 else 0

    private fun worn(one: StandFace, what: FaceTab): Int =
        when (what) {
            FaceTab.STYLE,
            FaceTab.POSITION -> one.style
            FaceTab.COLOR -> max(0, one.hue + first(one))
            FaceTab.INFO,
            FaceTab.CONTENT -> one.info
            FaceTab.WIDGETS -> if (side == 0) one.first else one.second
            FaceTab.NUMERALS -> one.script
        }

    private fun wear(what: FaceTab, i: Int) {
        val index = at.roundToInt()
        val one = faces.getOrNull(index) ?: return
        if (worn(one, what) == i && !(what == FaceTab.COLOR && one.hue + first(one) != i)) return
        faces[index] =
            when (what) {
                FaceTab.STYLE,
                FaceTab.POSITION -> one.copy(style = i)
                FaceTab.COLOR -> one.copy(hue = i - first(one))
                FaceTab.INFO,
                FaceTab.CONTENT -> one.copy(info = i)
                FaceTab.WIDGETS -> if (side == 0) one.copy(first = i) else one.copy(second = i)
                FaceTab.NUMERALS -> one.copy(script = i)
            }
        performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
    }

    private fun begin(isNew: Boolean) {
        before = if (isNew) null else face
        tab = 0
        tabAt = 0f
        side = 0
        pick = face?.let { worn(it, it.tabs[0]).toFloat() } ?: 0f
        turn(Mode.TUNE)
    }

    private fun go(to: Int) {
        val one = face ?: return
        tab = to.coerceIn(0, one.tabs.size - 1)
        menu = false
        run("tab", tab.toFloat()) { tabAt = it }
        moving.remove("pick")?.cancel()
        pick = worn(one, one.tabs[tab]).toFloat()
    }

    private fun apart(what: FaceTab) =
        when (what) {
            FaceTab.STYLE,
            FaceTab.POSITION -> 62f
            else -> 41f
        }

    private fun tune(canvas: Canvas, now: ZonedDateTime) {
        val one = face ?: return
        val tabs = one.tabs
        tabs(canvas, tabs)
        val what = tabs[tab.coerceIn(0, tabs.size - 1)]
        val x = across / 2 + 282f
        val some = answers(one, what)
        val step = apart(what)
        for (i in 0 until some) {
            val y = HIGH / 2 + (i - pick) * step
            val far = abs(y - HIGH / 2)
            if (far > 130) continue
            val alpha = tune * (1 - ((far - 70) / 55).coerceIn(0f, 1f))
            val near = 1 - min(1f, abs(i - pick) * 2)
            when (what) {
                FaceTab.STYLE,
                FaceTab.POSITION -> sample(canvas, one, i, x, y, alpha, near, now)
                FaceTab.COLOR -> swatch(canvas, one, i, x, y, alpha, near)
                else -> chip(canvas, name(one, what, i), x, y, alpha, near)
            }
        }
        if (some == 0 && what != FaceTab.NUMERALS || what == FaceTab.NUMERALS && one.kind == FaceKind.PHOTOS && one.style == 3) {
            pen.shader = null
            val s = scale
            box.set(across / 2 * (1 - s), HIGH / 2 * (1 - s), across / 2 * (1 + s), HIGH / 2 * (1 + s))
            pen.color = fade(0xB3000000.toInt(), tune)
            canvas.drawRoundRect(box, 34f, 34f, pen)
            words(16f, 500, fade(Color.WHITE, tune), Paint.Align.CENTER)
            canvas.drawText(context.getString(R.string.standby_not_here), across / 2, HIGH / 2 + 5, pen)
        }
        disc(canvas, 44f, 332f, 20.5f, 0xFF1C1C1E.toInt(), tune)
        cross(canvas, 44f, 332f, 6.6f, tune)
        disc(canvas, across - 45, 332f, 20.5f, 0xFF0A57B5.toInt(), tune)
        tick(canvas, across - 45, 332f, 8f, tune)
        val said = below(one, what) ?: return
        words(16f, 500, Color.WHITE, Paint.Align.LEFT)
        val wide = pen.measureText(said) + 50
        pill(canvas, across / 2, 332f, wide, 32f, 0xFF1C1C1E.toInt(), tune)
        val left = across / 2 - wide / 2
        half(canvas, left + 20, 332f, tune, what == FaceTab.NUMERALS)
        words(16f, 500, fade(Color.WHITE, tune), Paint.Align.LEFT)
        canvas.drawText(said, left + 36, 337.5f, pen)
        if (menu) menu(canvas, one, what)
    }

    /** What the pill under the card says: the light of the face or its figures. */
    private fun below(one: StandFace, what: FaceTab) =
        when {
            what == FaceTab.COLOR && one.kind != FaceKind.PHOTOS && !(one.kind == FaceKind.MODULAR && one.hue < 0) ->
                context.getString(SHADES[one.shade.coerceIn(0, 2)])
            what == FaceTab.NUMERALS -> context.getString(Script.entries[one.script.coerceIn(0, 2)].title)
            else -> null
        }

    private fun half(canvas: Canvas, x: Float, y: Float, alpha: Float, isWorld: Boolean) {
        pen.style = Paint.Style.STROKE
        pen.strokeWidth = 1.7f
        pen.color = fade(Color.WHITE, alpha)
        canvas.drawCircle(x, y, 7.4f, pen)
        if (isWorld) {
            box.set(x - 3.4f, y - 7.4f, x + 3.4f, y + 7.4f)
            pen.strokeWidth = 1.3f
            canvas.drawOval(box, pen)
            canvas.drawLine(x - 7.4f, y, x + 7.4f, y, pen)
            pen.style = Paint.Style.FILL
        } else {
            pen.style = Paint.Style.FILL
            box.set(x - 4.6f, y - 4.6f, x + 4.6f, y + 4.6f)
            canvas.drawArc(box, -90f, 180f, true, pen)
        }
    }

    private fun options(what: FaceTab) =
        if (what == FaceTab.NUMERALS) Script.entries.map { context.getString(it.title) } else SHADES.map(context::getString)

    private fun menu(canvas: Canvas, one: StandFace, what: FaceTab) {
        val all = options(what)
        val high = all.size * ROW + 14f
        box.set(across / 2 - 100, 312f - high, across / 2 + 100, 312f)
        pen.shader = null
        pen.style = Paint.Style.FILL
        pen.color = 0xFA2A2A2D.toInt()
        canvas.drawRoundRect(box, 22f, 22f, pen)
        rim(box.top, box.bottom, 1f)
        canvas.drawRoundRect(box, 22f, 22f, pen)
        val chosen = if (what == FaceTab.NUMERALS) one.script else one.shade
        all.forEachIndexed { i, name ->
            val y = 312f - high + 7 + ROW * (i + 0.5f)
            words(16.5f, 400, Color.WHITE, Paint.Align.LEFT)
            canvas.drawText(name, across / 2 - 62, y + 5.8f, pen)
            if (i == chosen) tick(canvas, across / 2 - 80, y, 6f, 1f)
        }
    }

    private fun tabs(canvas: Canvas, tabs: List<FaceTab>) {
        words(16.5f, 700, Color.WHITE, Paint.Align.LEFT)
        pen.letterSpacing = 0.02f
        val names = tabs.map { context.getString(it.title).uppercase(locale) }
        val wide = names.map(pen::measureText)
        val middles = FloatArray(names.size)
        var x = 0f
        for (i in names.indices) {
            middles[i] = x + wide[i] / 2
            x += wide[i] + 60
        }
        val low = tabAt.toInt().coerceIn(0, names.size - 1)
        val high = min(names.size - 1, low + 1)
        val middle = mix(middles[low], middles[high], tabAt - low)
        for (i in names.indices) {
            val near = 1 - min(1f, abs(i - tabAt))
            val left = across / 2 - middle + middles[i] - wide[i] / 2
            val edge = min(1f, max(0f, min(left - 4, across - left - wide[i] - 4)) / 60 + 0.25f)
            pen.color = fade(Color.WHITE, tune * mix(0.33f, 1f, near) * edge)
            canvas.drawText(names[i], left, 57f, pen)
        }
    }

    /** The face with that style, very small and without colours. */
    private fun sample(
        canvas: Canvas, one: StandFace, i: Int, x: Float, y: Float, alpha: Float, near: Float, now: ZonedDateTime,
    ) {
        val wide = 112f + 2 * near
        val high = 50f + 2 * near
        box.set(x - wide / 2, y - high / 2, x + wide / 2, y + high / 2)
        canvas.saveLayerAlpha(box.left - 5, box.top - 5, box.right + 5, box.bottom + 5, (alpha * 255).toInt())
        path.rewind()
        path.addRoundRect(box, 9f, 9f, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(path)
        canvas.drawColor(0xFF242426.toInt())
        if (one.kind == FaceKind.PHOTOS) {
            position(canvas, i, x, y)
        } else {
            canvas.translate(box.left, box.top)
            canvas.scale(wide / across, high / HIGH)
            painter.isSample = true
            painter.isRolling = false
            painter.draw(canvas, one.copy(style = i, hue = 0, shade = 1, first = 0, second = 0), now.with(LocalTime.of(9, 41, 21)))
            painter.isSample = false
        }
        canvas.restore()
        if (near > 0) {
            pen.shader = null
            pen.style = Paint.Style.STROKE
            pen.strokeWidth = 1.8f
            pen.color = fade(Color.WHITE, near)
            box.inset(-3f, -3f)
            canvas.drawRoundRect(box, 11f, 11f, pen)
            pen.style = Paint.Style.FILL
        }
        canvas.restore()
    }

    private fun position(canvas: Canvas, i: Int, x: Float, y: Float) {
        words(if (i == 0) 34f else 14f, 600, Color.WHITE, Paint.Align.CENTER)
        when (i) {
            0 -> canvas.drawText("09:41", x, y + 12, pen)
            1 -> {
                canvas.drawText("09", x - 38, y - 4, pen)
                canvas.drawText("41", x - 38, y + 11, pen)
            }
            2 -> canvas.drawText("09:41", x - 30, y + 18, pen)
            else -> {
                pen.style = Paint.Style.STROKE
                pen.strokeWidth = 2f
                canvas.drawCircle(x, y, 9f, pen)
                canvas.drawLine(x - 6, y + 6, x + 6, y - 6, pen)
                pen.style = Paint.Style.FILL
            }
        }
    }

    private fun swatch(canvas: Canvas, one: StandFace, i: Int, x: Float, y: Float, alpha: Float, near: Float) {
        val r = 13.5f + 3f * near
        val hue = HUES.getOrNull(i - first(one))
        val isLight = painter.isLight(one)
        pen.shader = null
        pen.style = Paint.Style.FILL
        val base = if (hue == null) 0xFF3A3A3C.toInt() else if (isLight || one.kind == FaceKind.PHOTOS) hue.ground else hue.night
        pen.color = fade(base, alpha)
        canvas.drawCircle(x, y, r, pen)
        if (hue != null && isLight && one.kind != FaceKind.PHOTOS) {
            pen.color = fade(hue.ink, alpha)
            box.set(x - r, y - r, x + r, y + r)
            canvas.drawArc(box, -45f, 180f, false, pen)
        } else if (hue == null) {
            pen.color = fade(0xFFFF3B40.toInt(), alpha)
            canvas.drawCircle(x, y, r * 0.36f, pen)
        }
        if (near > 0) {
            pen.style = Paint.Style.STROKE
            pen.strokeWidth = 2f
            pen.color = fade(Color.WHITE, alpha * near)
            canvas.drawCircle(x, y, 20f, pen)
            pen.style = Paint.Style.FILL
        }
    }

    private fun name(one: StandFace, what: FaceTab, i: Int): String =
        context.getString(
            when (what) {
                FaceTab.INFO -> INFO[i]
                FaceTab.CONTENT -> StandByPhotos.ALBUMS[i]
                else -> if (one.kind == FaceKind.MODULAR) HalfWidget.entries[i].title else SmallWidget.entries[i].title
            }
        )

    private fun chip(canvas: Canvas, name: String, x: Float, y: Float, alpha: Float, near: Float) {
        box.set(x - 58, y - 16, x + 58, y + 16)
        pen.shader = null
        pen.style = Paint.Style.FILL
        pen.color = fade(0xFF242426.toInt(), alpha)
        canvas.drawRoundRect(box, 10f, 10f, pen)
        words(13.5f, 600, fade(Color.WHITE, alpha * mix(0.6f, 1f, near)), Paint.Align.CENTER)
        while (pen.measureText(name) > 106 && pen.textSize > 9) pen.textSize -= 0.5f
        canvas.drawText(name, x, y + 4.8f, pen)
        if (near > 0) {
            pen.style = Paint.Style.STROKE
            pen.strokeWidth = 1.6f
            pen.color = fade(Color.WHITE, alpha * near)
            box.inset(-3f, -3f)
            canvas.drawRoundRect(box, 12.5f, 12.5f, pen)
            pen.style = Paint.Style.FILL
        }
    }

    // The gallery.

    private val shelves = FaceKind.entries.filter { it != FaceKind.PHOTOS || !photos.isEmpty }
    private val featured = shelves.map { StandFace.offers(it).first() }

    /** Where each kind begins, from the top of the page. */
    private fun shelfTop(i: Int) = 96f + ((featured.size + 2) / 3) * 134f + 34f + i * SHELF

    private val shopEnd
        get() = max(0f, shelfTop(shelves.size) + 20 - HIGH)

    private fun shop(canvas: Canvas) {
        canvas.save()
        canvas.translate(0f, HIGH * (1 - shop))
        pen.shader = null
        pen.style = Paint.Style.FILL
        pen.color = Color.BLACK
        canvas.drawRect(0f, 0f, across, HIGH, pen)
        val now = ZonedDateTime.now().with(LocalTime.of(9, 41, 21))
        canvas.save()
        canvas.translate(0f, -shopY)
        words(20f, 700, Color.WHITE, Paint.Align.LEFT)
        canvas.drawText(context.getString(R.string.standby_featured), 67f, 92f, pen)
        featured.forEachIndexed { i, one ->
            val x = SHELF_LEFT + i % 3 * THUMB_STEP
            val y = 106f + i / 3 * 134f
            thumb(canvas, one, x, y, now)
            words(12.5f, 500, Color.WHITE, Paint.Align.CENTER)
            canvas.drawText(context.getString(one.kind.title), x + THUMB_WIDE / 2, y + 129f, pen)
        }
        shelves.forEachIndexed { i, kind ->
            val top = shelfTop(i)
            if (top - shopY > HIGH || top + SHELF - shopY < 0) return@forEachIndexed
            pen.shader = null
            pen.color = 0x29FFFFFF
            canvas.drawRect(SHELF_LEFT, top, across, top + 0.8f, pen)
            words(20f, 700, Color.WHITE, Paint.Align.LEFT)
            canvas.drawText(context.getString(kind.title), 67f, top + 28, pen)
            words(16.5f, 400, 0xFFE6E6EA.toInt(), Paint.Align.LEFT)
            lines(context.getString(kind.says), 420f).forEachIndexed { n, line ->
                canvas.drawText(line, 67f, top + 59 + 20.5f * n, pen)
            }
            StandFace.offers(kind).forEachIndexed { n, one ->
                val x = SHELF_LEFT + n * THUMB_STEP - shopX[i]
                if (x < across && x + THUMB_WIDE > 0) thumb(canvas, one, x, top + THUMB_TOP, now)
            }
        }
        canvas.restore()
        // What passes under the title fades away.
        pen.shader =
            LinearGradient(
                0f, 0f, 0f, 78f, intArrayOf(0xF2060606.toInt(), 0xE6060606.toInt(), 0x00060606),
                floatArrayOf(0f, 0.72f, 1f), Shader.TileMode.CLAMP,
            )
        canvas.drawRect(0f, 0f, across, 78f, pen)
        words(20f, 700, Color.WHITE, Paint.Align.CENTER)
        canvas.drawText(context.getString(R.string.standby_new), across / 2, 47f, pen)
        disc(canvas, 51f, 40f, 19f, 0xFF242426.toInt(), 1f)
        cross(canvas, 51f, 40f, 6.4f, 1f)
        canvas.restore()
    }

    private fun lines(text: String, room: Float): List<String> {
        val lines = ArrayList<String>()
        var line = ""
        for (word in text.split(' ')) {
            val longer = if (line.isEmpty()) word else "$line $word"
            if (pen.measureText(longer) > room && line.isNotEmpty()) {
                lines += line
                line = word
            } else line = longer
        }
        return lines + line
    }

    private fun thumb(canvas: Canvas, one: StandFace, x: Float, y: Float, now: ZonedDateTime) {
        box.set(x, y, x + THUMB_WIDE, y + THUMB_HIGH)
        pen.shader = null
        pen.style = Paint.Style.STROKE
        pen.strokeWidth = 1.8f
        pen.color = 0xFF3A3A3C.toInt()
        canvas.drawRoundRect(box, 23f, 23f, pen)
        pen.style = Paint.Style.FILL
        box.inset(7f, 6.5f)
        path.rewind()
        path.addRoundRect(box, 16f, 16f, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(path)
        canvas.translate(box.left, box.top)
        canvas.scale(box.width() / across, box.height() / HIGH)
        painter.isRolling = false
        painter.dots = 0f
        painter.draw(canvas, one, now)
        canvas.restore()
    }

    // The finger.

    private val hold = Runnable {
        held = true
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        turn(Mode.CARDS)
    }

    @Suppress("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x / unit
        val y = event.y / unit
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                tracker = VelocityTracker.obtain()
                downX = x
                downY = y
                way = 0
                held = false
                if (mode == Mode.SHOW) postDelayed(hold, ViewConfiguration.getLongPressTimeout() + 100L)
                if (mode == Mode.SHOP) moving.remove("shopY")?.cancel()
            }
            MotionEvent.ACTION_MOVE -> {
                if (way == 0 && max(abs(x - downX), abs(y - downY)) > 9 && !held) {
                    removeCallbacks(hold)
                    way = if (abs(x - downX) > abs(y - downY)) 1 else 2
                    grab()
                }
                if (way != 0) drag(x - downX, y - downY)
            }
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(hold)
                tracker?.addMovement(event)
                tracker?.computeCurrentVelocity(1000)
                if (way == 0 && !held && max(abs(x - downX), abs(y - downY)) > 9) {
                    // So fast that nothing was told between its start and its end.
                    way = if (abs(x - downX) > abs(y - downY)) 1 else 2
                    grab()
                    drag(x - downX, y - downY)
                }
                val fastX = (tracker?.xVelocity ?: 0f) / unit
                val fastY = (tracker?.yVelocity ?: 0f) / unit
                tracker?.recycle()
                tracker = null
                if (way != 0) drop(x - downX, y - downY, fastX, fastY)
                else if (!held && event.actionMasked == MotionEvent.ACTION_UP) tap(x, y)
                invalidate()
                return true
            }
        }
        tracker?.addMovement(event)
        return true
    }

    private fun half() = if (downX < across / 2) 0 else 1

    private fun shelfAt(y: Float) =
        shelves.indices.firstOrNull { y + shopY > shelfTop(it) + THUMB_TOP && y + shopY < shelfTop(it) + THUMB_TOP + THUMB_HIGH } ?: -1

    private var shelf = -1

    private fun grab() {
        when (mode) {
            Mode.SHOW ->
                if (way == 1) {
                    moving.remove("at")?.cancel()
                    from = at
                    tell()
                    removeCallbacks(quiet)
                } else {
                    moving.remove("roll${half()}")?.cancel()
                    if (face?.kind == FaceKind.MODULAR) {
                        removeCallbacks(quiet)
                        run("dots", 1f, 200) { dots = it }
                    }
                }
            Mode.CARDS -> from = if (way == 1) at else lift
            Mode.TUNE -> from = if (way == 1) tabAt else pick
            Mode.SHOP -> {
                shelf = shelfAt(downY)
                from = if (way == 1 && shelf >= 0) shopX[shelf] else shopY
            }
        }
    }

    private fun resist(value: Float, last: Float) =
        if (value < 0) value * 0.3f else if (value > last) last + (value - last) * 0.3f else value

    private fun drag(dx: Float, dy: Float) {
        when (mode) {
            Mode.SHOW ->
                if (way == 1) at = resist(from - dx / across, faces.size - 1f)
                else if (face?.kind == FaceKind.MODULAR && downY < HIGH - 34) painter.roll[half()] = (-dy / HIGH).coerceIn(-1f, 1f)
            Mode.CARDS ->
                if (way == 1) at = resist(from - dx / pitch, faces.size.toFloat())
                else if (face != null && faces.size > 1) lift = (from - dy / 78f).coerceIn(0f, 1.15f)
            Mode.TUNE -> {
                val one = face ?: return
                if (way == 1) tabAt = resist(from - dx / 220f, one.tabs.size - 1f)
                else {
                    val what = one.tabs[tab]
                    val some = answers(one, what)
                    if (some > 0) {
                        pick = resist(from - dy / apart(what), some - 1f)
                        wear(what, pick.roundToInt().coerceIn(0, some - 1))
                    }
                }
            }
            Mode.SHOP ->
                if (way == 1 && shelf >= 0) shopX[shelf] = resist(from - dx, shelfEnd(shelf))
                else if (way == 2) shopY = resist(from - dy, shopEnd)
        }
        invalidate()
    }

    private fun shelfEnd(i: Int) = max(0f, 2 * SHELF_LEFT + StandFace.offers(shelves[i]).size * THUMB_STEP - 18 - across)

    private fun aim(now: Float, start: Float, speed: Float, last: Int): Int {
        val first = start.roundToInt()
        val moved = now - start
        // A last tremble backwards does not undo the way that was made.
        val to = if (speed > 450 && moved > 0) first + 1 else if (speed < -450 && moved < 0) first - 1 else now.roundToInt()
        return to.coerceIn(0, last)
    }

    private fun drop(dx: Float, dy: Float, fastX: Float, fastY: Float) {
        when (mode) {
            Mode.SHOW ->
                if (way == 1) {
                    val to = aim(at, from, -fastX, faces.size - 1)
                    run("at", to.toFloat(), done = ::save) { at = it }
                    postDelayed(quiet, 1800)
                } else if (downY > HIGH - 34) {
                    if (dy < -50) onLeave()
                } else if (face?.kind == FaceKind.MODULAR) roll(half(), dy, fastY)
            Mode.CARDS ->
                if (way == 1) {
                    run("lift", 0f) { lift = it }
                    run("at", aim(at, from, -fastX, faces.size).toFloat()) { at = it }
                } else if (faces.size > 1) run("lift", if (lift > 0.5f || fastY < -450) 1f else 0f) { lift = it }
            Mode.TUNE -> {
                val one = face ?: return
                if (way == 1) go(aim(tabAt, from, -fastX, one.tabs.size - 1))
                else {
                    val what = one.tabs[tab]
                    val some = answers(one, what)
                    if (some > 0) {
                        val to = (pick - fastY * 0.12f / apart(what)).roundToInt().coerceIn(0, some - 1)
                        run("pick", to.toFloat()) {
                            pick = it
                            wear(what, it.roundToInt().coerceIn(0, some - 1))
                        }
                    }
                }
            }
            Mode.SHOP ->
                if (way == 1 && shelf >= 0) {
                    val row = shelf
                    val to = (shopX[row] - fastX * 0.25f).coerceIn(0f, shelfEnd(row))
                    val start = shopX[row]
                    moving.remove("shelf")?.cancel()
                    moving["shelf"] =
                        ValueAnimator.ofFloat(start, to).apply {
                            duration = 520
                            interpolator = spring
                            addUpdateListener {
                                shopX[row] = it.animatedValue as Float
                                invalidate()
                            }
                            start()
                        }
                } else if (way == 2) run("shopY", (shopY - fastY * 0.3f).coerceIn(0f, shopEnd), 620) { shopY = it }
        }
    }

    /** One widget more, or one less, in that half of the dashboard. */
    private fun roll(half: Int, dy: Float, fast: Float) {
        val index = at.roundToInt()
        val to = if (dy < -HIGH / 4 || fast < -450) 1 else if (dy > HIGH / 4 || fast > 450) -1 else 0
        val end = {
            val one = faces.getOrNull(index)
            if (one != null && to != 0) {
                val some = HalfWidget.entries.size
                faces[index] =
                    if (half == 0) one.copy(first = Math.floorMod(one.first + to, some))
                    else one.copy(second = Math.floorMod(one.second + to, some))
                save()
            }
            painter.roll[half] = 0f
        }
        run("roll$half", to.toFloat(), 420, end) { painter.roll[half] = it }
        postDelayed(quiet, 1500)
    }

    private fun near(x: Float, y: Float, x0: Float, y0: Float, room: Float) = abs(x - x0) < room && abs(y - y0) < room

    private fun tap(x: Float, y: Float) {
        when (mode) {
            Mode.SHOW -> {
                tell()
                painter.look()
                run("ring", 1f, 400) { ring = it }
                postDelayed({ run("ring", 0f, 500) { ring = it } }, 2600)
            }
            Mode.CARDS -> tapCards(x, y)
            Mode.TUNE -> tapTune(x, y)
            Mode.SHOP -> tapShop(x, y)
        }
    }

    private fun tapCards(x: Float, y: Float) {
        if (lift > 0.5f) {
            if (near(x, y, across / 2, 300f, 30f)) {
                val index = at.roundToInt()
                if (index < faces.size && faces.size > 1) faces.removeAt(index)
                lift = 0f
                if (index >= faces.size) run("at", faces.size - 1f) { at = it }
                save()
            } else run("lift", 0f) { lift = it }
            return
        }
        if (face != null) {
            if (near(x, y, across - 38, BUTTONS, 28f)) {
                openShop()
                return
            }
            if (abs(x - across / 2) < 85 && abs(y - BUTTONS) < 27) {
                begin(false)
                return
            }
        }
        if (y > HIGH * 0.2f && y < HIGH * 0.8f) {
            val to = at.roundToInt() + ((x - across / 2) / pitch).roundToInt()
            if (to == faces.size) openShop()
            else if (to in faces.indices) {
                if (to != at.roundToInt()) run("at", to.toFloat()) { at = it }
                else {
                    save()
                    turn(Mode.SHOW)
                }
            }
        }
    }

    private fun openShop() {
        shopY = 0f
        shopX.fill(0f)
        turn(Mode.SHOP)
    }

    private fun tapTune(x: Float, y: Float) {
        val index = at.roundToInt()
        val one = faces.getOrNull(index) ?: return
        val what = one.tabs[tab]
        if (menu) {
            val all = options(what)
            val row = ((y - (312f - all.size * ROW - 7f)) / ROW).toInt()
            menu = false
            if (abs(x - across / 2) < 100 && y < 312 && row in all.indices) {
                faces[index] = if (what == FaceTab.NUMERALS) one.copy(script = row) else one.copy(shade = row)
                performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
            }
            return
        }
        when {
            near(x, y, 44f, 332f, 27f) -> {
                val old = before
                if (old != null) faces[index] = old
                else if (faces.size > 1) {
                    faces.removeAt(index)
                    at = max(0f, at - 1)
                }
                turn(Mode.CARDS)
            }
            near(x, y, across - 45, 332f, 27f) -> {
                save()
                // The new one is put on; the others go back to their place.
                turn(if (before == null) Mode.SHOW else Mode.CARDS)
            }
            abs(x - across / 2) < 80 && abs(y - 332) < 22 && below(one, what) != null -> menu = true
            y < 80 -> {
                if (x > across / 2 + 50) go(tab + 1) else if (x < across / 2 - 50) go(tab - 1)
            }
            x > across / 2 + 210 -> {
                val some = answers(one, what)
                val to = (pick + (y - HIGH / 2) / apart(what)).roundToInt()
                if (to in 0 until some) {
                    run("pick", to.toFloat()) { pick = it }
                    wear(what, to)
                }
            }
            what == FaceTab.WIDGETS && abs(x - across / 2) < across * TUNED / 2 -> {
                side = if (one.kind == FaceKind.DIGITAL) (if (y < HIGH / 2) 0 else 1) else if (x < across / 2) 0 else 1
                run("pick", worn(one, what).toFloat()) { pick = it }
            }
        }
    }

    private fun tapShop(x: Float, y: Float) {
        if (near(x, y, 51f, 40f, 28f)) {
            turn(Mode.CARDS)
            return
        }
        val deep = y + shopY
        val row = shelfAt(y)
        val column: Int
        val chosen =
            if (row >= 0) {
                column = ((x - SHELF_LEFT + shopX[row]) / THUMB_STEP).toInt()
                StandFace.offers(shelves[row]).getOrNull(column)
            } else if (deep > 106 && deep < shelfTop(0)) {
                column = ((x - SHELF_LEFT) / THUMB_STEP).toInt()
                if (column in 0..2) featured.getOrNull(((deep - 106) / 134f).toInt() * 3 + column) else null
            } else null
        if (chosen == null) return
        val to = min(faces.size, at.roundToInt() + 1)
        faces.add(to, chosen)
        moving.remove("at")?.cancel()
        at = to.toFloat()
        begin(true)
    }

    override fun onDetachedFromWindow() {
        moving.values.forEach { it.cancel() }
        photos.close()
        super.onDetachedFromWindow()
    }

    private companion object {
        const val HIGH = StandByPainter.HIGH
        const val CARD = 0.589f
        const val TUNED = 0.51f
        const val BUTTONS = 338f
        const val ROW = 38f
        const val SHELF = 240f
        const val SHELF_LEFT = 54f
        const val THUMB_WIDE = 225f
        const val THUMB_HIGH = 110f
        const val THUMB_STEP = 243f
        const val THUMB_TOP = 115f
        val SHADES = listOf(R.string.standby_automatic, R.string.standby_dark, R.string.standby_light)
        val INFO = listOf(R.string.standby_hourly, R.string.standby_daily, R.string.standby_details)
    }
}
