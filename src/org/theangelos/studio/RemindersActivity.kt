/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.os.Bundle
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar
import java.util.Date
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.theangelos.ui.components.AngelText
import org.theangelos.ui.theme.AngelTheme

private val Blue = Color(0xFF0088FF)
private val Red = Color(0xFFFF383C)
private val Orange = Color(0xFFFF8D28)
private val Grey = Color(0xFF8E8E93)
private val PAINTS =
    listOf(Red, Orange, Color(0xFFFFCC00), Color(0xFF34C759), Color(0xFF00C0E8), Blue, Color(0xFF6155F5), Color(0xFFFF2D55), Color(0xFFCB30E0), Color(0xFFAC7F5E))

/** The groups that are made by themselves. Below 0 not to be mistaken for a list. */
private const val HOME = 0L
private const val TODAY = -1L
private const val SCHEDULED = -2L
private const val ALL = -3L
private const val FLAGGED = -4L
private const val COMPLETED = -5L
private const val ADDING = -6L

/** What is to be done, for the iOS UltraTheme. */
class RemindersActivity : ComponentActivity() {
    private var place by mutableStateOf(HOME)
    /** Whether the page starts writing a new one. */
    private var writes = false

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        place = savedInstanceState?.getLong("place") ?: HOME
        val agenda = Agenda.of(this)
        setContent {
            AngelTheme {
                BackHandler(place != HOME) { place = HOME }
                AnimatedContent(
                    place,
                    Modifier.background(pageGround),
                    transitionSpec = {
                        val enters = targetState != HOME
                        val move = spring<IntOffset>(1f, 380f)
                        slideInHorizontally(move) { if (enters) it else -it / 3 }
                            .togetherWith(slideOutHorizontally(move) { if (enters) -it / 3 else it })
                            .apply { targetContentZIndex = if (enters) 1f else 0f }
                    },
                    label = "place",
                ) { at ->
                    when (at) {
                        HOME ->
                            Desk(agenda, { place = it }) {
                                writes = true
                                place = agenda.lists.first().id
                            }
                        ADDING -> NewList(agenda) { place = HOME }
                        else -> {
                            val now = remember { writes.also { writes = false } }
                            Page(agenda, at, now) { place = HOME }
                        }
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong("place", place)
    }
}

private fun dayStart(days: Int = 0): Long =
    Calendar.getInstance().run {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_YEAR, days)
        timeInMillis
    }

private fun Agenda.at(place: Long): List<Reminder> {
    val open = all.filter { it.done == 0L }
    return when (place) {
        TODAY -> open.filter { it.due != 0L && it.due < dayStart(1) }.sortedBy { it.due }
        SCHEDULED -> open.filter { it.due != 0L }.sortedBy { it.due }
        ALL -> open
        FLAGGED -> open.filter { it.flagged }
        COMPLETED -> all.filter { it.done != 0L }.sortedByDescending { it.done }
        else -> open.filter { it.list == place }
    }
}

@Composable
private fun nameOf(agenda: Agenda, place: Long): String =
    when (place) {
        TODAY -> stringResource(R.string.reminders_today)
        SCHEDULED -> stringResource(R.string.reminders_scheduled)
        ALL -> stringResource(R.string.reminders_all)
        FLAGGED -> stringResource(R.string.reminders_flagged)
        COMPLETED -> stringResource(R.string.reminders_completed)
        else -> agenda.lists.firstOrNull { it.id == place }?.name.orEmpty()
    }

private fun colorOf(agenda: Agenda, place: Long): Color =
    when (place) {
        TODAY -> Blue
        SCHEDULED -> Red
        ALL -> Grey
        FLAGGED -> Orange
        COMPLETED -> Grey
        else -> Color(agenda.lists.firstOrNull { it.id == place }?.color ?: Agenda.BLUE)
    }

/** The first page: the groups in cards of two and the lists under them. */
@Composable
private fun Desk(agenda: Agenda, onOpen: (Long) -> Unit, onNew: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 26.dp, bottom = 130.dp),
            Arrangement.spacedBy(12.dp),
        ) {
            for (pair in listOf(TODAY to SCHEDULED, ALL to FLAGGED, COMPLETED to HOME)) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                    Card(agenda, pair.first, Modifier.weight(1f), onOpen)
                    if (pair.second == HOME) Spacer(Modifier.weight(1f))
                    else Card(agenda, pair.second, Modifier.weight(1f), onOpen)
                }
            }
            AngelText(
                stringResource(R.string.reminders_lists),
                Modifier.padding(start = 4.dp, top = 14.dp),
                size = 22.sp,
                weight = FontWeight.Bold,
            )
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(pagePaper)) {
                agenda.lists.forEachIndexed { index, list ->
                    Swipe({ if (agenda.lists.size > 1) agenda.removeList(list.id) }, agenda.lists.size > 1) {
                        Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpen(list.id) }) {
                            if (index > 0) {
                                Box(Modifier.padding(start = 62.dp).fillMaxWidth().height(0.5.dp).background(pageLine))
                            }
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp),
                                Arrangement.spacedBy(14.dp),
                                Alignment.CenterVertically,
                            ) {
                                Badge(PageSign.LIST, Color(list.color), 32)
                                AngelText(list.name, Modifier.weight(1f), size = 17.sp, maxLines = 1)
                                AngelText(
                                    agenda.at(list.id).size.toString(),
                                    color = AngelTheme.colors.textSecondary,
                                    size = 17.sp,
                                )
                            }
                        }
                    }
                }
            }
        }
        Row(
            Modifier.align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
            Arrangement.SpaceBetween,
        ) {
            PageRound(PageSign.LIST, stringResource(R.string.reminders_add_list)) { onOpen(ADDING) }
            PageRound(PageSign.PLUS, stringResource(R.string.reminders_new), Blue, Color.White, onNew)
        }
    }
}

@Composable
private fun Badge(sign: PageSign, color: Color, size: Int) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(color), Alignment.Center) {
        PageMark(sign, Color.White, Modifier.size((size * 0.56f).dp))
    }
}

@Composable
private fun Card(agenda: Agenda, place: Long, modifier: Modifier, onOpen: (Long) -> Unit) {
    val sign =
        when (place) {
            TODAY, SCHEDULED -> PageSign.CALENDAR
            FLAGGED -> PageSign.FLAG
            COMPLETED -> PageSign.TICK
            else -> PageSign.LIST
        }
    Column(
        modifier
            .clip(RoundedCornerShape(22.dp))
            .background(pagePaper)
            .clickable(role = Role.Button) { onOpen(place) }
            .padding(12.dp),
        Arrangement.spacedBy(9.dp),
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Badge(sign, colorOf(agenda, place), 34)
            if (place != COMPLETED) {
                AngelText(agenda.at(place).size.toString(), size = 26.sp, weight = FontWeight.Bold)
            }
        }
        AngelText(
            nameOf(agenda, place),
            color = AngelTheme.colors.textSecondary,
            size = 16.sp,
            weight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

/** Uncovers a red button to its right when it slides to the left. */
@Composable
private fun Swipe(onDelete: () -> Unit, enabled: Boolean = true, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val aside = remember { Animatable(0f) }
    val room = with(LocalDensity.current) { 84.dp.toPx() }
    val name = stringResource(R.string.notes_delete)
    fun rest(to: Float) = scope.launch { aside.animateTo(to, spring(0.9f, 420f)) }
    Box(Modifier.fillMaxWidth()) {
        if (aside.value < 0f) {
            Box(
                Modifier.matchParentSize().background(Red).semantics { contentDescription = name }.clickable {
                    onDelete()
                    rest(0f)
                },
                Alignment.CenterEnd,
            ) {
                PageMark(PageSign.BIN, Color.White, Modifier.padding(end = 31.dp).size(22.dp))
            }
        }
        Box(
            Modifier.offset { IntOffset(aside.value.roundToInt(), 0) }
                .fillMaxWidth()
                .background(pagePaper)
                .draggable(
                    rememberDraggableState { scope.launch { aside.snapTo((aside.value + it).coerceAtMost(0f)) } },
                    Orientation.Horizontal,
                    enabled,
                    onDragStopped = { speed -> rest(if (aside.value < -room / 2 || speed < -900) -room else 0f) },
                )
        ) {
            content()
        }
    }
}

/** One of the lists or of the groups, where they are written and ticked. */
@Composable
private fun Page(agenda: Agenda, place: Long, startsWriting: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val color = colorOf(agenda, place)
    var writing by remember { mutableStateOf<Long?>(null) }
    /** The one just added, that asks for the keyboard. */
    var asks by remember { mutableStateOf<Long?>(null) }
    /** Those ticked here stay a moment before they leave. */
    var leaving by remember { mutableStateOf(emptySet<Long>()) }
    val shown = agenda.at(place)
    val seen = if (place == COMPLETED) shown else shown + agenda.all.filter { it.id in leaving && it !in shown && belongs(it, place) }
    val rows = if (place == COMPLETED || place == TODAY || place == SCHEDULED) seen else seen.sortedBy { it.id }

    fun add() {
        val reminder =
            Reminder(
                System.currentTimeMillis(),
                if (place > 0) place else agenda.lists.first().id,
                "",
                due = if (place == TODAY || place == SCHEDULED) dayStart() else 0,
                flagged = place == FLAGGED,
            )
        agenda.put(reminder)
        asks = reminder.id
    }
    LaunchedEffect(Unit) {
        if (startsWriting) {
            delay(320)
            add()
        }
    }

    Column(Modifier.fillMaxSize().background(if (AngelTheme.colors.isDark) Color.Black else Color.White).statusBarsPadding().imePadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 7.dp),
            Arrangement.SpaceBetween,
        ) {
            PageRound(PageSign.BACK, stringResource(R.string.notes_back), onClick = onBack)
            if (writing != null) {
                PageRound(PageSign.TICK, stringResource(R.string.notes_done), color, Color.White) { focus.clearFocus() }
            }
        }
        AngelText(
            nameOf(agenda, place),
            Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            color = color,
            size = 34.sp,
            weight = FontWeight.Bold,
        )
        Box(Modifier.weight(1f)) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 90.dp)) {
                items(rows, key = { it.id }) { reminder ->
                    Box(Modifier.animateItem()) {
                        Swipe({ agenda.remove(reminder.id) }) {
                            Line(
                                agenda,
                                reminder,
                                asks == reminder.id,
                                onAsked = { asks = null },
                                onWriting = { on ->
                                    if (on) writing = reminder.id
                                    else {
                                        if (writing == reminder.id) writing = null
                                        // One that is left blank is not kept.
                                        if (agenda[reminder.id]?.text?.isBlank() == true) agenda.remove(reminder.id)
                                    }
                                },
                                onTick = {
                                    val done = reminder.done == 0L
                                    if (done) leaving = leaving + reminder.id
                                    agenda.put(reminder.copy(done = if (done) System.currentTimeMillis() else 0))
                                },
                                onLeave = { leaving = leaving - reminder.id },
                                isLeaving = reminder.id in leaving,
                                onNext = { if (place != COMPLETED) add() },
                            )
                        }
                    }
                }
                if (place != COMPLETED) {
                    item(key = "rest") {
                        // Below the last one a new one is written.
                        Box(
                            Modifier.fillMaxWidth().height(420.dp).clickable(null, null) {
                                if (writing != null) focus.clearFocus() else add()
                            }
                        )
                    }
                }
            }
            if (rows.isEmpty()) {
                AngelText(
                    stringResource(if (place == COMPLETED) R.string.reminders_none_done else R.string.reminders_none),
                    Modifier.align(Alignment.Center).padding(bottom = 90.dp),
                    color = AngelTheme.colors.textSecondary,
                    size = 17.sp,
                    align = TextAlign.Center,
                )
            }
            if (writing == null && place != COMPLETED) {
                Row(
                    Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 24.dp, bottom = 12.dp)
                ) {
                    PageRound(PageSign.PLUS, stringResource(R.string.reminders_new), color, Color.White) { add() }
                }
            }
        }
        writing?.let { id -> agenda[id]?.let { Shelf(context, it, color) { new -> agenda.put(new) } } }
    }
}

private fun belongs(reminder: Reminder, place: Long) =
    when (place) {
        TODAY -> reminder.due != 0L && reminder.due < dayStart(1)
        SCHEDULED -> reminder.due != 0L
        ALL -> true
        FLAGGED -> reminder.flagged
        else -> reminder.list == place
    }

/** One of them: its circle, its words and when it is. */
@Composable
private fun Line(
    agenda: Agenda,
    reminder: Reminder,
    asks: Boolean,
    onAsked: () -> Unit,
    onWriting: (Boolean) -> Unit,
    onTick: () -> Unit,
    onLeave: () -> Unit,
    isLeaving: Boolean,
    onNext: () -> Unit,
) {
    val context = LocalContext.current
    val color = colorOf(agenda, reminder.list)
    val asked = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    val done = reminder.done != 0L
    LaunchedEffect(asks) {
        if (asks) {
            asked.requestFocus()
            onAsked()
        }
    }
    LaunchedEffect(isLeaving, done) {
        if (isLeaving) {
            delay(if (done) 1300 else 0)
            onLeave()
        }
    }
    val faint = AngelTheme.colors.textSecondary
    val mark = stringResource(R.string.reminders_mark)
    Row(
        Modifier.fillMaxWidth()
            .background(if (AngelTheme.colors.isDark) Color.Black else Color.White)
            .padding(start = 20.dp),
        Arrangement.spacedBy(12.dp),
    ) {
        Canvas(
            Modifier.padding(top = 10.dp)
                .size(24.dp)
                .semantics { contentDescription = mark }
                .clickable(null, null, role = Role.Checkbox, onClick = onTick)
        ) {
            val radius = 11.dp.toPx()
            drawCircle(if (done) color else Grey.copy(alpha = 0.7f), radius, style = Stroke(1.5.dp.toPx()))
            if (done) drawCircle(color, radius - 3.dp.toPx())
        }
        Column(Modifier.weight(1f)) {
            Row(Modifier.padding(top = 11.dp, end = 16.dp), Arrangement.spacedBy(8.dp)) {
                BasicTextField(
                    reminder.text,
                    { agenda.put(reminder.copy(text = it)) },
                    Modifier.weight(1f).focusRequester(asked).onFocusChanged {
                        if (it.isFocused != focused) {
                            focused = it.isFocused
                            onWriting(focused)
                        }
                    },
                    textStyle =
                        TextStyle(
                            if (done) faint else AngelTheme.colors.textPrimary,
                            17.sp,
                            fontFamily = AngelTheme.type.text,
                        ),
                    cursorBrush = SolidColor(color),
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { if (reminder.text.isNotBlank()) onNext() }),
                    singleLine = true,
                )
                if (reminder.flagged) PageMark(PageSign.FLAG, Orange, Modifier.size(17.dp))
            }
            if (reminder.due != 0L) {
                val late = !done && if (reminder.timed) reminder.due < System.currentTimeMillis() else reminder.due < dayStart()
                AngelText(
                    whenOf(context, reminder),
                    Modifier.padding(top = 1.dp),
                    color = if (late) Red else faint,
                    size = 15.sp,
                )
            }
            Box(Modifier.padding(top = 11.dp).fillMaxWidth().height(0.5.dp).background(pageLine))
        }
    }
}

private fun whenOf(context: Context, reminder: Reminder): String {
    val day =
        when (reminder.due) {
            in dayStart()..<dayStart(1) -> context.getString(R.string.reminders_today)
            in dayStart(1)..<dayStart(2) -> context.getString(R.string.reminders_tomorrow)
            in dayStart(-1)..<dayStart() -> context.getString(R.string.notes_yesterday)
            else -> DateUtils.formatDateTime(context, reminder.due, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NUMERIC_DATE)
        }
    return if (reminder.timed) "$day, ${DateFormat.getTimeFormat(context).format(Date(reminder.due))}" else day
}

/** Over the keyboard: when it is, at what time, and whether it has a flag. */
@Composable
private fun Shelf(context: Context, reminder: Reminder, color: Color, onChange: (Reminder) -> Unit) {
    val ask =
        androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
        ) {}
    fun set(due: Long, timed: Boolean) {
        if (due != 0L) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        onChange(reminder.copy(due = due, timed = timed))
    }
    fun pickDay() {
        val at = Calendar.getInstance()
        if (reminder.due != 0L) at.timeInMillis = reminder.due
        DatePickerDialog(
                context,
                { _, year, month, day ->
                    if (!reminder.timed) {
                        at.set(year, month, day, 0, 0, 0)
                        at.set(Calendar.MILLISECOND, 0)
                    } else {
                        at.set(year, month, day)
                    }
                    set(at.timeInMillis, reminder.timed)
                },
                at.get(Calendar.YEAR),
                at.get(Calendar.MONTH),
                at.get(Calendar.DAY_OF_MONTH),
            )
            .show()
    }
    fun pickHour() {
        val at = Calendar.getInstance()
        val soon = at.get(Calendar.HOUR_OF_DAY) + 1
        if (reminder.due != 0L) at.timeInMillis = reminder.due
        if (!reminder.timed) {
            at.set(Calendar.HOUR_OF_DAY, soon.coerceAtMost(23))
            at.set(Calendar.MINUTE, 0)
        }
        TimePickerDialog(
                context,
                { _, hour, minute ->
                    at.set(Calendar.HOUR_OF_DAY, hour)
                    at.set(Calendar.MINUTE, minute)
                    at.set(Calendar.SECOND, 0)
                    at.set(Calendar.MILLISECOND, 0)
                    set(at.timeInMillis, true)
                },
                at.get(Calendar.HOUR_OF_DAY),
                at.get(Calendar.MINUTE),
                DateFormat.is24HourFormat(context),
            )
            .show()
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        Chip(stringResource(R.string.reminders_today), reminder.due == dayStart()) {
            set(if (reminder.due == dayStart()) 0 else dayStart(), false)
        }
        Chip(stringResource(R.string.reminders_tomorrow), reminder.due == dayStart(1)) {
            set(if (reminder.due == dayStart(1)) 0 else dayStart(1), false)
        }
        Chip(stringResource(R.string.reminders_hour), reminder.timed) { pickHour() }
        Spacer(Modifier.weight(1f))
        PageRound(PageSign.CALENDAR, stringResource(R.string.reminders_date), ink = color) { pickDay() }
        PageRound(
            PageSign.FLAG,
            stringResource(R.string.reminders_flagged),
            ink = if (reminder.flagged) Orange else AngelTheme.colors.textPrimary,
        ) {
            onChange(reminder.copy(flagged = !reminder.flagged))
        }
    }
}

@Composable
private fun Chip(name: String, chosen: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.height(36.dp)
            .clip(CircleShape)
            .background(if (chosen) Blue else AngelTheme.colors.textPrimary.copy(alpha = 0.12f))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 13.dp),
        Alignment.Center,
    ) {
        AngelText(name, color = if (chosen) Color.White else AngelTheme.colors.textPrimary, size = 15.sp, maxLines = 1)
    }
}

/** The name and the color of a new list. */
@Composable
private fun NewList(agenda: Agenda, onBack: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var color by remember { mutableStateOf(Blue) }
    val asked = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(320)
        asked.requestFocus()
    }
    fun keep() {
        if (name.isBlank()) return
        agenda.add(ReminderList(System.currentTimeMillis(), name.trim(), color.value.shr(32).toInt()))
        onBack()
    }
    Column(
        Modifier.fillMaxSize().background(pageGround).statusBarsPadding().padding(horizontal = 16.dp),
        Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            PageRound(PageSign.CROSS, stringResource(R.string.notes_back), onClick = onBack)
            AngelText(stringResource(R.string.reminders_new_list), size = 17.sp, weight = FontWeight.SemiBold)
            PageRound(
                PageSign.TICK,
                stringResource(R.string.notes_done),
                if (name.isBlank()) Color.Unspecified else Blue,
                if (name.isBlank()) AngelTheme.colors.textSecondary else Color.White,
            ) {
                keep()
            }
        }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(pagePaper).padding(16.dp),
            Arrangement.spacedBy(16.dp),
            Alignment.CenterHorizontally,
        ) {
            Badge(PageSign.LIST, color, 84)
            Box(
                Modifier.fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(AngelTheme.colors.textPrimary.copy(alpha = 0.09f)),
                Alignment.Center,
            ) {
                if (name.isEmpty()) {
                    AngelText(
                        stringResource(R.string.reminders_list_name),
                        color = AngelTheme.colors.textSecondary,
                        size = 20.sp,
                        weight = FontWeight.SemiBold,
                    )
                }
                BasicTextField(
                    name,
                    { name = it },
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp).focusRequester(asked),
                    textStyle =
                        TextStyle(color, 20.sp, FontWeight.SemiBold, fontFamily = AngelTheme.type.text, textAlign = TextAlign.Center),
                    cursorBrush = SolidColor(color),
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { keep() }),
                    singleLine = true,
                )
            }
        }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(pagePaper).padding(14.dp),
            Arrangement.spacedBy(14.dp),
        ) {
            for (row in PAINTS.chunked(5)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    for (paint in row) {
                        Box(
                            Modifier.size(48.dp)
                                .then(
                                    if (paint == color) {
                                        Modifier.border(3.dp, AngelTheme.colors.textPrimary.copy(alpha = 0.3f), CircleShape)
                                    } else Modifier
                                )
                                .padding(5.dp)
                                .clip(CircleShape)
                                .background(paint)
                                .clickable(role = Role.RadioButton) { color = paint }
                        )
                    }
                }
            }
        }
    }
}
