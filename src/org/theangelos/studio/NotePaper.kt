/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.text.Editable
import android.text.InputType
import android.text.Spanned
import android.text.TextPaint
import android.text.TextWatcher
import android.text.style.MetricAffectingSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.inputmethod.InputMethodManager
import android.widget.EditText

/** How some letters are written. The capital ones are of whole lines, and those in [OWN] are never kept. */
internal class Ink(val kind: Char, private val faint: Int) : MetricAffectingSpan() {
    override fun updateMeasureState(paint: TextPaint) = shape(paint)

    override fun updateDrawState(paint: TextPaint) {
        shape(paint)
        when (kind) {
            'u' -> paint.isUnderlineText = true
            's' -> paint.isStrikeThruText = true
            'o', 'x' -> paint.color = faint
            'd' -> paint.color = HONEY
            in MARKERS -> {
                val color = colorOf(kind)
                paint.color = color
                paint.bgColor = color and 0xFFFFFF or 0x40000000
            }
        }
    }

    private fun shape(paint: TextPaint) {
        fun weigh(weight: Int) {
            val old = paint.typeface ?: Typeface.DEFAULT
            paint.typeface = Typeface.create(old, weight, old.isItalic)
        }
        when (kind) {
            'b' -> weigh(700)
            'i' -> paint.typeface = Typeface.create(paint.typeface, (paint.typeface ?: Typeface.DEFAULT).weight, true)
            TITLE, 't' -> {
                paint.textSize *= 28f / 17
                weigh(700)
            }
            HEADING -> {
                paint.textSize *= 22f / 17
                weigh(700)
            }
            SUBHEADING -> weigh(600)
            MONO -> {
                paint.typeface = Typeface.MONOSPACE
                paint.textSize *= 15f / 17
            }
            'o', 'd' -> paint.textSize *= 22f / 17
        }
    }

    companion object {
        const val TITLE = 'T'
        const val HEADING = 'H'
        const val SUBHEADING = 'S'
        const val BODY = 'B'
        const val MONO = 'M'

        /** Purple, pink, orange, mint and blue. */
        const val MARKERS = "12345"

        /** What the page puts by itself: the first line, the circles and what is done. */
        const val OWN = "todx"
        val HONEY = 0xFFFFCC00.toInt()

        fun colorOf(kind: Char) =
            when (kind) {
                '1' -> 0xFFB65CF2
                '2' -> 0xFFFF4F79
                '3' -> 0xFFFF8A2B
                '4' -> 0xFF22BFA8
                else -> 0xFF2E93FF
            }.toInt()
    }
}

/** What begins the lines of each list. */
internal const val DOT = "• "
internal const val DASH = "– "
private val NUMBER = Regex("^(\\d{1,3})\\. ")

/** Where a note is written, with its lists and its letters. */
internal class NotePaper(context: Context, private val ink: Int, private val faint: Int) : EditText(context) {
    private class Page(val text: String, val marks: String, val at: Int)

    /** Something changed: what is written, what is chosen or whether it is being written. */
    var onLook: () -> Unit = {}

    private val past = ArrayList<Page>()
    private var last = 0L
    private var busy = true

    /** What the next letters will have, or will not, against those before them. */
    private val wish = HashMap<Char, Boolean>()
    private var from = 0
    private var added = 0
    private var ticked = -1

    private val density = resources.displayMetrics.density

    init {
        background = null
        gravity = Gravity.TOP
        setTextColor(ink)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        typeface = Typeface.create("angel-inter", Typeface.NORMAL)
        val side = (20 * density).toInt()
        setPadding(side, (4 * density).toInt(), side, (80 * density).toInt())
        inputType =
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
                InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
        highlightColor = 0x4DFFCC00
        textCursorDrawable =
            GradientDrawable().apply {
                setColor(Ink.HONEY)
                setSize((2 * density).toInt(), 0)
                cornerRadius = density
            }
        for (handle in listOf(textSelectHandle, textSelectHandleLeft, textSelectHandleRight)) {
            handle?.mutate()?.setTint(Ink.HONEY)
        }
        setTextSelectHandle(textSelectHandle!!)
        setTextSelectHandleLeft(textSelectHandleLeft!!)
        setTextSelectHandleRight(textSelectHandleRight!!)
        addTextChangedListener(
            object : TextWatcher {
                override fun beforeTextChanged(text: CharSequence, start: Int, count: Int, after: Int) {
                    if (!busy) remember(false)
                }

                override fun onTextChanged(text: CharSequence, start: Int, before: Int, count: Int) {
                    from = start
                    added = count - before
                    // A keyboard writes the whole word again with each letter.
                    if (before > 0 && added > 0) from = start + before
                }

                override fun afterTextChanged(text: Editable) {
                    if (busy) return
                    busy = true
                    if (added > 0) {
                        val end = (from + added).coerceAtMost(text.length)
                        for ((kind, on) in wish) if (on) lay(kind, from, end) else lift(kind, from, end)
                        if (added == 1 && text[from] == '\n') follow(from + 1)
                    }
                    if (added != 0) wish.clear()
                    dress()
                    busy = false
                    onLook()
                }
            }
        )
        busy = false
    }

    val canUndo
        get() = past.isNotEmpty()

    fun load(words: String, marks: String) {
        busy = true
        setText(words)
        for (mark in marks.split(';')) {
            val parts = mark.split(':')
            if (parts.size != 3 || parts[0].length != 1) continue
            val start = parts[1].toIntOrNull() ?: continue
            val end = parts[2].toIntOrNull() ?: continue
            if (start in 0..end && end <= words.length) set(parts[0][0], start, end)
        }
        dress()
        busy = false
    }

    /** The letters that were changed, to keep them with the text. */
    fun marks(): String =
        text.getSpans(0, text.length, Ink::class.java)
            .filter { it.kind !in Ink.OWN }
            .map { "${it.kind}:${text.getSpanStart(it)}:${text.getSpanEnd(it)}" }
            .sorted()
            .joinToString(";")

    fun undo() {
        val page = past.removeLastOrNull() ?: return
        load(page.text, page.marks)
        setSelection(page.at.coerceAtMost(text.length))
        last = 0
        onLook()
    }

    /** What is written in a moment is undone at once. */
    private fun remember(alone: Boolean) {
        val now = SystemClock.uptimeMillis()
        if (alone || now - last > 700 || past.isEmpty()) {
            past += Page(text.toString(), marks(), selectionStart.coerceAtLeast(0))
            if (past.size > 60) past.removeAt(0)
        }
        last = if (alone) 0 else now
    }

    private fun change(what: () -> Unit) {
        remember(true)
        busy = true
        what()
        dress()
        busy = false
        onLook()
    }

    private fun isOfLine(kind: Char) = kind in 'A'..'Z'

    private fun set(kind: Char, start: Int, end: Int) =
        text.setSpan(Ink(kind, faint), start, end, if (isOfLine(kind)) Spanned.SPAN_INCLUSIVE_INCLUSIVE else Spanned.SPAN_EXCLUSIVE_INCLUSIVE)

    private fun lift(kind: Char, start: Int, end: Int) {
        for (span in text.getSpans(start, end, Ink::class.java)) {
            if (span.kind != kind) continue
            val a = text.getSpanStart(span)
            val b = text.getSpanEnd(span)
            if (b <= start || a >= end) continue
            text.removeSpan(span)
            if (a < start) set(kind, a, start)
            if (b > end) set(kind, end, b)
        }
    }

    private fun lay(kind: Char, start: Int, end: Int) {
        if (start >= end) return
        if (kind in Ink.MARKERS) for (other in Ink.MARKERS) lift(other, start, end)
        lift(kind, start, end)
        set(kind, start, end)
    }

    private fun covers(kind: Char, start: Int, end: Int) =
        (start until end).all { at ->
            text.getSpans(at, at + 1, Ink::class.java).any {
                it.kind == kind && text.getSpanStart(it) <= at && text.getSpanEnd(it) > at
            }
        }

    /** Whether what is chosen is written so, or what will be written next. */
    fun has(kind: Char): Boolean {
        val a = selectionStart.coerceAtLeast(0)
        val b = selectionEnd.coerceAtLeast(0)
        if (a != b) return covers(kind, minOf(a, b), maxOf(a, b))
        return wish[kind] ?: (a > 0 && covers(kind, a - 1, a))
    }

    fun turn(kind: Char) {
        val a = minOf(selectionStart, selectionEnd)
        val b = maxOf(selectionStart, selectionEnd)
        if (a < 0) return
        val on = !has(kind)
        if (a == b) {
            if (on && kind in Ink.MARKERS) for (other in Ink.MARKERS) wish[other] = false
            wish[kind] = on
            onLook()
            return
        }
        change { if (on) lay(kind, a, b) else lift(kind, a, b) }
    }

    /** Which color is on, or none. */
    fun marker() = Ink.MARKERS.firstOrNull { has(it) }

    private fun lineStart(at: Int) = if (at <= 0) 0 else text.lastIndexOf('\n', at - 1) + 1

    private fun lineEnd(at: Int) = text.indexOf('\n', at).let { if (it < 0) text.length else it }

    /** The beginnings of the lines that are chosen, the last one first. */
    private fun lines(): List<Int> {
        val first = lineStart(minOf(selectionStart, selectionEnd).coerceAtLeast(0))
        val all = ArrayList<Int>()
        var at = lineStart(maxOf(selectionStart, selectionEnd).coerceAtLeast(0))
        while (true) {
            all += at
            if (at <= first) return all
            at = lineStart(at - 1)
        }
    }

    private fun styleAt(start: Int): Char? {
        val end = lineEnd(start)
        return text.getSpans(start, end, Ink::class.java)
            .firstOrNull { isOfLine(it.kind) && text.getSpanStart(it) == start }
            ?.kind
    }

    /** The style of the line where the cursor is. */
    fun style(): Char {
        val start = lineStart(selectionStart.coerceAtLeast(0))
        return styleAt(start) ?: if (start == 0 && prefix(0) == null) Ink.TITLE else Ink.BODY
    }

    fun style(kind: Char) = change {
        for (start in lines()) {
            val end = lineEnd(start)
            for (span in text.getSpans(start, end, Ink::class.java)) {
                if (isOfLine(span.kind) && text.getSpanStart(span) == start) text.removeSpan(span)
            }
            if (kind != Ink.BODY || start == 0) set(kind, start, end)
        }
    }

    /** What makes a line one of a list, if it is. */
    private fun prefix(start: Int): String? {
        for (one in listOf(TASK, TASK_DONE, DOT, DASH)) if (text.startsWith(one, start)) return one
        return NUMBER.find(text.subSequence(start, minOf(start + 6, lineEnd(start))))?.value
    }

    /** The list of the line of the cursor: [TASK], [DOT], [DASH], "1. " or none. */
    fun list(): String? {
        val one = prefix(lineStart(selectionStart.coerceAtLeast(0))) ?: return null
        return if (one == TASK_DONE) TASK else if (one[0].isDigit()) "1. " else one
    }

    fun list(kind: String) {
        val off = list() == kind
        change {
            val all = lines()
            var number = all.size
            for (start in all) {
                val old = prefix(start).orEmpty()
                val next = if (off) "" else if (kind == "1. ") "$number. " else kind
                number--
                text.replace(start, start + old.length, next)
            }
        }
    }

    /** After one of a list comes another one, and an empty one ends it. */
    private fun follow(at: Int) {
        val before = lineStart(at - 1)
        val old = prefix(before) ?: return
        if (before + old.length == at - 1) {
            text.delete(before, at)
            return
        }
        val next =
            when {
                old == TASK_DONE -> TASK
                old[0].isDigit() -> "${old.dropLast(2).toInt() + 1}. "
                else -> old
            }
        text.insert(at, next)
    }

    /** The styles of the lines take all of them, and the page puts its own. */
    private fun dress() {
        val text = text
        for (span in text.getSpans(0, text.length, Ink::class.java)) {
            val start = text.getSpanStart(span)
            val end = text.getSpanEnd(span)
            when {
                span.kind in Ink.OWN -> text.removeSpan(span)
                isOfLine(span.kind) -> {
                    val a = lineStart(start)
                    val b = lineEnd(a)
                    if (a != start || b != end) {
                        text.removeSpan(span)
                        if (styleAt(a) == null) set(span.kind, a, b)
                    }
                }
                start == end -> text.removeSpan(span)
            }
        }
        var at = 0
        while (at <= text.length) {
            val end = lineEnd(at)
            val done = text.startsWith(TASK_DONE, at)
            if (done || text.startsWith(TASK, at)) {
                own(if (done) 'd' else 'o', at, at + 1)
                if (done) own('x', at + 2, end)
            } else if (at == 0 && end > 0 && prefix(0) == null && styleAt(0) == null) {
                own('t', 0, end)
            }
            at = end + 1
        }
    }

    private fun own(kind: Char, start: Int, end: Int) {
        if (start < end) text.setSpan(Ink(kind, faint), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    /** The circle of a task is ticked without starting to write. */
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> ticked = taskAt(event.x, event.y)
            MotionEvent.ACTION_CANCEL -> ticked = -1
            MotionEvent.ACTION_UP -> {
                val at = ticked
                if (at >= 0) {
                    ticked = -1
                    if (taskAt(event.x, event.y) == at) {
                        change { text.replace(at, at + 2, if (text.startsWith(TASK_DONE, at)) TASK else TASK_DONE) }
                        performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                    }
                    return true
                }
            }
        }
        return ticked >= 0 || super.onTouchEvent(event)
    }

    private fun taskAt(x: Float, y: Float): Int {
        val layout = layout ?: return -1
        val down = y - totalPaddingTop
        if (x > totalPaddingLeft + 26 * density || down < 0 || down > layout.height) return -1
        val start = layout.getLineStart(layout.getLineForVertical(down.toInt()))
        return if (text.startsWith(TASK, start) || text.startsWith(TASK_DONE, start)) start else -1
    }

    override fun onSelectionChanged(start: Int, end: Int) {
        super.onSelectionChanged(start, end)
        // It is called while it is being made too.
        @Suppress("SENSELESS_COMPARISON") if (wish != null && !busy) onLook()
    }

    override fun onFocusChanged(focused: Boolean, direction: Int, previous: android.graphics.Rect?) {
        super.onFocusChanged(focused, direction, previous)
        onLook()
    }

    private val keyboard
        get() = context.getSystemService(InputMethodManager::class.java)

    fun write() {
        requestFocus()
        showSoftInputOnFocus = true
        post { keyboard.showSoftInput(this, 0) }
    }

    /** The keyboard leaves its place to the styles, and the cursor stays. */
    fun rest() {
        keyboard.hideSoftInputFromWindow(windowToken, 0)
    }

    fun leave() {
        rest()
        clearFocus()
    }
}
