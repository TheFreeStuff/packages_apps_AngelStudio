/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.Manifest
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.DateFormatSymbols
import java.util.Calendar
import java.util.Date
import kotlin.math.abs
import kotlinx.coroutines.launch
import org.theangelos.ui.components.AngelSwitch
import org.theangelos.ui.components.AngelText
import org.theangelos.ui.theme.AngelTheme

private val Blue = Color(0xFF0088FF)

/** A new reminder, over the page where it was asked for. Nothing is kept until it is accepted. */
@Composable
internal fun ReminderSheet(agenda: Agenda, list: Long, words: String, old: Reminder? = null, due: Long = 0, timed: Boolean = false, onEnd: () -> Unit) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val away = remember { Animatable(1f) }
    val asked = remember { FocusRequester() }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val start = remember {
        // The address has no place of its own: it goes with the notes.
        old?.copy(notes = listOf(old.notes, old.url).filter { it.isNotBlank() }.joinToString("\n"), url = "")
            ?: Reminder(System.currentTimeMillis(), list, words, due, timed)
    }
    var one by remember { mutableStateOf(start) }
    /** Which of the rows shows where it is chosen. */
    var open by remember { mutableStateOf(0) }
    /** Its parts, kept with it when it is accepted. */
    var parts by remember { mutableStateOf(agenda.parts(start.id)) }

    LaunchedEffect(Unit) {
        launch { away.animateTo(0f, spring(0.95f, 320f)) }
        if (old == null) asked.requestFocus()
    }
    fun leave() {
        focus.clearFocus()
        scope.launch {
            away.animateTo(1f, spring(1f, 420f, 0.002f))
            onEnd()
        }
    }
    fun keep() {
        if (one.text.isBlank() || away.targetValue == 1f) return
        if (one.due != 0L) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        agenda.put(one.copy(text = one.text.trim(), notes = one.notes.trim(), url = one.url.trim()))
        val kept = parts.filter { it.text.isNotBlank() }
        for (gone in agenda.parts(one.id)) if (kept.none { it.id == gone.id }) agenda.remove(gone.id)
        for (part in kept) agenda.put(part.copy(text = part.text.trim(), list = one.list))
        leave()
    }
    BackHandler { leave() }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer { alpha = 1 - away.value.coerceIn(0f, 1f) }
                .background(Color.Black.copy(alpha = 0.3f))
                .clickable(null, null) { leave() }
        )
        Column(
            Modifier.statusBarsPadding()
                .padding(top = 6.dp)
                .fillMaxSize()
                .graphicsLayer { translationY = size.height * away.value }
                .clip(RoundedCornerShape(topStart = 38.dp, topEnd = 38.dp))
                .background(if (AngelTheme.colors.isDark) Color(0xFF1C1C1E) else pageGround)
                .clickable(null, null) { focus.clearFocus() }
        ) {
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                Arrangement.SpaceBetween,
                Alignment.CenterVertically,
            ) {
                PageRound(PageSign.CROSS, stringResource(R.string.notes_back), size = 42) { leave() }
                AngelText(stringResource(if (old == null) R.string.reminders_new else R.string.reminders_details), size = 17.sp, weight = FontWeight.SemiBold)
                val ready = one.text.isNotBlank()
                PageRound(
                    PageSign.TICK,
                    stringResource(R.string.notes_done),
                    if (ready) Blue else Color.Unspecified,
                    if (ready) Color.White else AngelTheme.colors.textSecondary,
                    42,
                ) {
                    keep()
                }
            }
            Column(
                Modifier.weight(1f)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp)
            ) {
                Paper {
                    Field(one.text, R.string.reminders_describe, 17.sp, Modifier.focusRequester(asked), lines = 6) {
                        one = one.copy(text = it)
                    }
                }
                Box(Modifier.height(12.dp))
                Paper {
                    Field(one.notes, R.string.reminders_notes_url, 17.sp, lines = 8) { one = one.copy(notes = it) }
                }
                Title(R.string.reminders_date_time)
                Paper {
                    val day = one.due != 0L
                    Choice(
                        PageSign.CALENDAR,
                        R.string.reminders_date,
                        if (day) dayOf(context, one.due) else null,
                        day,
                        { if (day) open = if (open == 1) 0 else 1 },
                    ) { on ->
                        focus.clearFocus()
                        one = if (on) one.copy(due = midnight()) else one.copy(due = 0, timed = false, urgent = false, repeats = 0, until = 0, early = 0)
                        open = if (on) 1 else 0
                    }
                    if (day && open == 1) Month(one.due) { one = one.copy(due = it) }
                    Rule(52)
                    Choice(
                        PageSign.CLOCK,
                        R.string.reminders_hour,
                        if (one.timed) DateFormat.getTimeFormat(context).format(Date(one.due)) else null,
                        one.timed,
                        { if (one.timed) open = if (open == 2) 0 else 2 },
                    ) { on ->
                        focus.clearFocus()
                        one = if (on) timed(one) else one.copy(due = midnight(one.due), timed = false, urgent = false)
                        open = if (on) 2 else 0
                    }
                    if (one.timed && open == 2) Hour(one.due) { one = one.copy(due = it) }
                    Rule(52)
                    Choice(PageSign.ALARM, R.string.reminders_urgent, null, one.urgent, {}) { on ->
                        focus.clearFocus()
                        one = (if (on && !one.timed) timed(one) else one).copy(urgent = on)
                    }
                }
                AngelText(
                    stringResource(R.string.reminders_urgent_about),
                    Modifier.padding(start = 16.dp, end = 16.dp, top = 7.dp),
                    color = AngelTheme.colors.textSecondary,
                    size = 13.sp,
                )
                if (one.due != 0L) {
                    Box(Modifier.height(16.dp))
                    Paper {
                        Down(PageSign.REPEAT, R.string.reminders_repeat, stringResource(REPEATS[one.repeats]), {
                            REPEATS.mapIndexed { i, name ->
                                Pick(stringResource(name), chosen = i == one.repeats, apart = i == 1) {
                                    one = one.copy(repeats = i, until = if (i == 0) 0 else one.until)
                                }
                            }
                        })
                        if (one.repeats > 0) {
                            Rule(52)
                            Down(PageSign.REPEAT, R.string.reminders_end, stringResource(if (one.until == 0L) R.string.reminders_never else R.string.reminders_end_date), {
                                listOf(
                                    Pick(stringResource(R.string.reminders_never), chosen = one.until == 0L) { one = one.copy(until = 0) },
                                    Pick(stringResource(R.string.reminders_end_date), chosen = one.until != 0L) {
                                        if (one.until == 0L) one = one.copy(until = midnight(one.due + 30 * DateUtils.DAY_IN_MILLIS))
                                        open = 5
                                    },
                                )
                            })
                            if (one.until != 0L) {
                                Rule(52)
                                Row(
                                    Modifier.fillMaxWidth()
                                        .clickable(role = Role.Button) { open = if (open == 5) 0 else 5 }
                                        .padding(start = 50.dp, end = 16.dp)
                                        .height(52.dp),
                                    Arrangement.SpaceBetween,
                                    Alignment.CenterVertically,
                                ) {
                                    AngelText(stringResource(R.string.reminders_end_day), size = 17.sp)
                                    AngelText(dayOf(context, one.until), color = Blue, size = 17.sp, maxLines = 1)
                                }
                                if (open == 5) Month(one.until) { one = one.copy(until = midnight(it)) }
                            }
                        }
                        Rule(52)
                        Down(PageSign.BELL, R.string.reminders_early, stringResource(EARLY.first { it.first == one.early }.second), {
                            EARLY.mapIndexed { i, (many, name) ->
                                Pick(stringResource(name), chosen = many == one.early, apart = i == 1) { one = one.copy(early = many) }
                            }
                        })
                    }
                }
                Title(if (old == null) R.string.reminders_more_options else R.string.reminders_organization)
                Paper {
                    val all = agenda.lists
                    val now = all.firstOrNull { it.id == one.list } ?: all.first()
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable(role = Role.Button) {
                                if (all.size > 1) open = if (open == 3) 0 else 3
                            }
                            .padding(horizontal = 16.dp)
                            .height(52.dp),
                        Arrangement.spacedBy(12.dp),
                        Alignment.CenterVertically,
                    ) {
                        Badge(PageSign.ROWS, Color(now.color), 24)
                        AngelText(stringResource(R.string.reminders_list), Modifier.weight(1f), size = 17.sp)
                        AngelText(now.name, color = AngelTheme.colors.textSecondary, size = 17.sp, maxLines = 1)
                    }
                    if (open == 3) {
                        for (other in all) {
                            Rule(52)
                            Row(
                                Modifier.fillMaxWidth()
                                    .clickable(role = Role.RadioButton) {
                                        one = one.copy(list = other.id)
                                        open = 0
                                    }
                                    .padding(start = 52.dp, end = 16.dp)
                                    .height(48.dp),
                                Arrangement.SpaceBetween,
                                Alignment.CenterVertically,
                            ) {
                                AngelText(other.name, size = 17.sp, maxLines = 1)
                                if (other.id == one.list) PageMark(PageSign.TICK, Blue, Modifier.size(18.dp))
                            }
                        }
                    }
                    Rule(52)
                    val tagged = one.tags.joinToString(" ") { "#$it" }
                    Into(PageSign.HASH, R.string.reminders_tags, tagged) { open = if (open == 6) 0 else 6 }
                    if (open == 6) {
                        val known = (agenda.tags + one.tags).distinct()
                        if (known.isNotEmpty()) {
                            Tags(known, one.tags, Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp).fillMaxWidth()) { tag ->
                                one = one.copy(tags = if (tag in one.tags) one.tags - tag else one.tags + tag)
                            }
                        }
                        Entry(R.string.reminders_add_tag) { words ->
                            tagOf(words)?.let { one = one.copy(tags = (one.tags + it).distinct()) }
                        }
                    }
                    // A part has no parts of its own.
                    if (one.parent == 0L) {
                        Rule(52)
                        Into(PageSign.LIST, R.string.reminders_subtasks, parts.size.toString()) { open = if (open == 7) 0 else 7 }
                        if (open == 7) {
                            for (part in parts) {
                                Row(
                                    Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    val done = part.done != 0L
                                    Box(
                                        Modifier.size(20.dp)
                                            .clip(CircleShape)
                                            .background(if (done) Blue else AngelTheme.colors.textSecondary.copy(alpha = 0.35f))
                                            .clickable(role = Role.Checkbox) {
                                                val now = if (done) 0L else System.currentTimeMillis()
                                                parts = parts.map { if (it.id == part.id) it.copy(done = now) else it }
                                            }
                                    )
                                    Box(Modifier.weight(1f)) {
                                        Field(part.text, R.string.reminders_add_subtask, 17.sp) { words ->
                                            parts = parts.map { if (it.id == part.id) it.copy(text = words) else it }
                                        }
                                    }
                                    Box(
                                        Modifier.size(40.dp).clickable(null, null, role = Role.Button) { parts = parts - part },
                                        Alignment.Center,
                                    ) {
                                        PageMark(PageSign.CROSS, AngelTheme.colors.textSecondary, Modifier.size(15.dp))
                                    }
                                }
                            }
                            Entry(R.string.reminders_add_subtask) {
                                parts = parts + Reminder(System.currentTimeMillis(), one.list, it.trim(), parent = one.id)
                            }
                        }
                    }
                    Rule(52)
                    Choice(PageSign.FLAG, R.string.reminders_flag, null, one.flagged, {}) {
                        one = one.copy(flagged = it)
                    }
                }
            }
        }
    }
}

private fun midnight(at: Long = System.currentTimeMillis()): Long =
    Calendar.getInstance().run {
        timeInMillis = at
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        timeInMillis
    }

/** At the next hour, of today if it had no day. */
private fun timed(one: Reminder): Reminder {
    if (one.timed) return one
    val at = Calendar.getInstance()
    val hour = (at.get(Calendar.HOUR_OF_DAY) + 1).coerceAtMost(23)
    if (one.due != 0L) at.timeInMillis = one.due
    at.set(Calendar.HOUR_OF_DAY, hour)
    at.set(Calendar.MINUTE, 0)
    at.set(Calendar.SECOND, 0)
    at.set(Calendar.MILLISECOND, 0)
    return one.copy(due = at.timeInMillis, timed = true)
}

private fun dayOf(context: android.content.Context, due: Long): String =
    when (midnight(due)) {
        midnight() -> context.getString(R.string.reminders_today)
        midnight(System.currentTimeMillis() + DateUtils.DAY_IN_MILLIS) -> context.getString(R.string.reminders_tomorrow)
        else ->
            DateUtils.formatDateTime(
                context,
                due,
                DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_SHOW_YEAR,
            )
    }

@Composable
private fun Paper(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(if (AngelTheme.colors.isDark) Color(0xFF2C2C2E) else Color.White)
            .animateContentSize(spring(1f, 420f))
    ) {
        content()
    }
}

/** A row that opens what it has under it. */
@Composable
private fun Into(sign: PageSign, name: Int, value: String, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen).padding(horizontal = 16.dp).height(52.dp),
        Arrangement.spacedBy(14.dp),
        Alignment.CenterVertically,
    ) {
        PageMark(sign, AngelTheme.colors.textSecondary, Modifier.size(20.dp))
        AngelText(stringResource(name), size = 17.sp, maxLines = 1)
        AngelText(value, Modifier.weight(1f), color = AngelTheme.colors.textSecondary, size = 17.sp, align = TextAlign.End, maxLines = 1)
        PageMark(PageSign.CHEVRON, AngelTheme.colors.textSecondary.copy(alpha = 0.6f), Modifier.size(14.dp))
    }
}

/** Where one more is written, that is left blank for the next. */
@Composable
private fun Entry(name: Int, onAdd: (String) -> Unit) {
    var words by remember { mutableStateOf("") }
    Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 13.dp)) {
        if (words.isEmpty()) AngelText(stringResource(name), color = Blue, size = 17.sp)
        BasicTextField(
            words,
            { words = it },
            Modifier.fillMaxWidth(),
            textStyle = TextStyle(AngelTheme.colors.textPrimary, 17.sp, fontFamily = AngelTheme.type.text),
            cursorBrush = SolidColor(Blue),
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = androidx.compose.ui.text.input.ImeAction.Done),
            keyboardActions =
                androidx.compose.foundation.text.KeyboardActions(
                    onDone = {
                        if (words.isNotBlank()) onAdd(words)
                        words = ""
                    }
                ),
            singleLine = true,
        )
    }
}

/** A row whose value is chosen in a menu that comes out of it. */
@Composable
private fun Down(sign: PageSign, name: Int, value: String, picks: @Composable () -> List<Pick>) {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth()
            .clickable(role = Role.Button) { open = !open }
            .padding(horizontal = 16.dp)
            .height(52.dp),
        Arrangement.spacedBy(14.dp),
        Alignment.CenterVertically,
    ) {
        PageMark(sign, AngelTheme.colors.textSecondary, Modifier.size(20.dp))
        AngelText(stringResource(name), Modifier.weight(1f), size = 17.sp, maxLines = 1)
        Box {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                AngelText(value, color = AngelTheme.colors.textSecondary, size = 17.sp, maxLines = 1)
                PageMark(PageSign.UP_DOWN, AngelTheme.colors.textSecondary, Modifier.size(15.dp))
            }
            if (open) Menu(picks(), atEnd = true) { open = false }
        }
    }
}

@Composable
private fun Rule(start: Int) {
    Box(Modifier.padding(start = start.dp, end = 16.dp).fillMaxWidth().height(0.5.dp).background(pageLine))
}

@Composable
private fun Title(name: Int) {
    AngelText(
        stringResource(name),
        Modifier.padding(start = 16.dp, top = 24.dp, bottom = 9.dp),
        color = AngelTheme.colors.textSecondary,
        size = 17.sp,
        weight = FontWeight.SemiBold,
    )
}

@Composable
private fun Field(
    text: String,
    name: Int,
    size: TextUnit,
    modifier: Modifier = Modifier,
    lines: Int = 1,
    type: KeyboardType = KeyboardType.Text,
    onChange: (String) -> Unit,
) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        if (text.isEmpty()) {
            AngelText(
                stringResource(name),
                color = AngelTheme.colors.textSecondary.copy(alpha = 0.6f),
                size = size,
            )
        }
        // What comes written is followed from its end.
        var field by remember { mutableStateOf(TextFieldValue(text, TextRange(text.length))) }
        BasicTextField(
            if (field.text == text) field else TextFieldValue(text, TextRange(text.length)),
            {
                field = it
                if (it.text != text) onChange(it.text)
            },
            modifier.fillMaxWidth(),
            textStyle = TextStyle(AngelTheme.colors.textPrimary, size, fontFamily = AngelTheme.type.text),
            cursorBrush = SolidColor(Blue),
            keyboardOptions =
                KeyboardOptions(
                    if (type == KeyboardType.Uri) KeyboardCapitalization.None else KeyboardCapitalization.Sentences,
                    keyboardType = type,
                ),
            maxLines = lines,
            singleLine = lines == 1,
        )
    }
}

@Composable
private fun Choice(
    sign: PageSign,
    name: Int,
    value: String?,
    on: Boolean,
    onOpen: () -> Unit,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(null, null, onClick = onOpen).padding(horizontal = 16.dp).height(52.dp),
        Arrangement.spacedBy(14.dp),
        Alignment.CenterVertically,
    ) {
        PageMark(sign, AngelTheme.colors.textSecondary, Modifier.size(20.dp))
        Column(Modifier.weight(1f)) {
            AngelText(stringResource(name), size = 17.sp, maxLines = 1)
            if (value != null) AngelText(value, color = Blue, size = 13.sp, maxLines = 1)
        }
        AngelSwitch(on, onChange, stringResource(name))
    }
}

/** The days of a month, to touch one. */
@Composable
private fun Month(due: Long, onChange: (Long) -> Unit) {
    val context = LocalContext.current
    val now = remember(due) { Calendar.getInstance().apply { timeInMillis = due } }
    var page by remember { mutableStateOf(now.get(Calendar.YEAR) * 12 + now.get(Calendar.MONTH)) }
    val first =
        remember(page) {
            Calendar.getInstance().apply {
                clear()
                set(page / 12, page % 12, 1)
            }
        }
    val start = Calendar.getInstance().firstDayOfWeek
    val lead = (first.get(Calendar.DAY_OF_WEEK) - start + 7) % 7
    val days = first.getActualMaximum(Calendar.DAY_OF_MONTH)
    val today = remember { midnight() }
    Column(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 8.dp)) {
        Row(Modifier.padding(horizontal = 8.dp).height(44.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            AngelText(
                DateUtils.formatDateTime(
                        context,
                        first.timeInMillis,
                        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_NO_MONTH_DAY,
                    )
                    .replaceFirstChar(Char::titlecase),
                Modifier.weight(1f),
                size = 17.sp,
                weight = FontWeight.SemiBold,
            )
            for ((sign, by) in listOf(PageSign.BACK to -1, PageSign.CHEVRON to 1)) {
                Box(Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button) { page += by }, Alignment.Center) {
                    PageMark(sign, Blue, Modifier.size(20.dp))
                }
            }
        }
        val names = remember { DateFormatSymbols().shortWeekdays }
        Row {
            for (i in 0 until 7) {
                AngelText(
                    names[(start - 1 + i) % 7 + 1].uppercase(),
                    Modifier.weight(1f),
                    color = AngelTheme.colors.textSecondary.copy(alpha = 0.6f),
                    size = 12.sp,
                    weight = FontWeight.SemiBold,
                    align = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
        for (week in 0 until (lead + days + 6) / 7) {
            Row {
                for (i in 0 until 7) {
                    val day = week * 7 + i - lead + 1
                    if (day !in 1..days) {
                        Spacer(Modifier.weight(1f))
                        continue
                    }
                    val at = remember(page, day, due) {
                        (now.clone() as Calendar).run {
                            set(page / 12, page % 12, day)
                            timeInMillis
                        }
                    }
                    val chosen = midnight(at) == midnight(due)
                    val isToday = midnight(at) == today
                    Box(Modifier.weight(1f).height(44.dp), Alignment.Center) {
                        Box(
                            Modifier.size(40.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        chosen && isToday -> Blue
                                        chosen -> Blue.copy(alpha = 0.16f)
                                        else -> Color.Transparent
                                    }
                                )
                                .clickable(role = Role.RadioButton) { onChange(at) },
                            Alignment.Center,
                        ) {
                            AngelText(
                                day.toString(),
                                color =
                                    when {
                                        chosen && isToday -> Color.White
                                        chosen || isToday -> Blue
                                        else -> AngelTheme.colors.textPrimary
                                    },
                                size = 20.sp,
                                weight = if (chosen) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The hour in wheels. */
@Composable
private fun Hour(due: Long, onChange: (Long) -> Unit) {
    val whole = DateFormat.is24HourFormat(LocalContext.current)
    val now = remember(due) { Calendar.getInstance().apply { timeInMillis = due } }
    val last by rememberUpdatedState(due)
    fun change(field: Int, value: Int) {
        val at = Calendar.getInstance().apply { timeInMillis = last }
        at.set(field, value)
        if (at.timeInMillis != last) onChange(at.timeInMillis)
    }
    Box(Modifier.fillMaxWidth().height(180.dp), Alignment.Center) {
        Box(
            Modifier.padding(horizontal = 16.dp)
                .fillMaxWidth()
                .height(36.dp)
                .clip(CircleShape)
                .background(AngelTheme.colors.textPrimary.copy(alpha = 0.08f))
        )
        Row {
            if (whole) {
                Drum(List(24) { "%02d".format(it) }, now.get(Calendar.HOUR_OF_DAY)) { change(Calendar.HOUR_OF_DAY, it) }
            } else {
                Drum(List(12) { if (it == 0) "12" else it.toString() }, now.get(Calendar.HOUR)) { change(Calendar.HOUR, it) }
            }
            Drum(List(60) { "%02d".format(it) }, now.get(Calendar.MINUTE)) { change(Calendar.MINUTE, it) }
            if (!whole) {
                Drum(DateFormatSymbols().amPmStrings.toList(), now.get(Calendar.AM_PM)) { change(Calendar.AM_PM, it) }
            }
        }
    }
}

@Composable
private fun Drum(names: List<String>, at: Int, onChange: (Int) -> Unit) {
    val state = rememberLazyListState(at)
    val change by rememberUpdatedState(onChange)
    val middle = remember(state) {
        {
            val info = state.layoutInfo
            val centre = (info.viewportStartOffset + info.viewportEndOffset) / 2
            info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - centre) }?.index
        }
    }
    LaunchedEffect(state) {
        snapshotFlow { if (state.isScrollInProgress) null else middle() }.collect { if (it != null) change(it) }
    }
    LazyColumn(
        Modifier.width(72.dp).height(180.dp),
        state,
        contentPadding = PaddingValues(vertical = 72.dp),
        flingBehavior = rememberSnapFlingBehavior(state),
    ) {
        items(names.size) { index ->
            Box(
                Modifier.fillMaxWidth().height(36.dp).graphicsLayer {
                    // Each one turns away as it leaves the middle, like on a drum.
                    val info = state.layoutInfo
                    val mine = info.visibleItemsInfo.firstOrNull { it.index == index } ?: return@graphicsLayer
                    val centre = (info.viewportStartOffset + info.viewportEndOffset) / 2f
                    val far = (mine.offset + mine.size / 2f - centre) / centre.coerceAtLeast(1f)
                    rotationX = -far * 62
                    alpha = (1 - abs(far) * 0.85f).coerceIn(0f, 1f)
                },
                Alignment.Center,
            ) {
                AngelText(names[index], size = 22.sp, maxLines = 1)
            }
        }
    }
}
