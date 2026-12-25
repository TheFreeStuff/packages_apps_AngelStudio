/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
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

/** From here down, those of the tags. */
private const val TAGS = -1000L

private fun placeOf(tag: String) = TAGS - (tag.hashCode().toLong() and 0xFFFFFFFFL)

private fun Agenda.tagAt(place: Long) = if (place > TAGS) null else tags.firstOrNull { placeOf(it) == place }

/** What is to be done, for the iOS UltraTheme. */
class RemindersActivity : ComponentActivity() {
    private var place by mutableStateOf(HOME)
    /** The list that a new one is being written for, if any. */
    private var writes by mutableStateOf<Long?>(null)
    /** What it says already: Calendar sends here the title written in it. */
    private var words = ""
    /** And when it is for, if Messages read it. */
    private var due = 0L
    private var timed = false
    private var took: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        place = savedInstanceState?.getLong("place") ?: HOME
        val agenda = Agenda.of(this)
        // It may come back with another thing to write, or with the one that it had.
        took = savedInstanceState?.getString("took")
        if (intent.getStringExtra(Intent.EXTRA_TITLE) != took) take(agenda, intent)
        setContent {
            AngelTheme {
                Box(Modifier.fillMaxSize()) {
                    Stack(
                        place,
                        parent = { if (it == HOME) null else HOME },
                        depth = { if (it == HOME) 0 else 1 },
                        go = { place = it },
                        Modifier.background(pageGround),
                    ) { at ->
                        when (at) {
                            HOME -> Desk(agenda, { place = it }) { writes = agenda.lists.first().id }
                            ADDING -> NewList(agenda) { place = HOME }
                            else ->
                                Page(agenda, at, { writes = if (at > 0) at else agenda.lists.first().id }) {
                                    place = HOME
                                }
                        }
                    }
                    writes?.let { list ->
                        ReminderSheet(agenda, list, remember { words.also { words = "" } }, due = due, timed = timed) {
                            writes = null
                            due = 0
                            timed = false
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        take(Agenda.of(this), intent)
    }

    private fun take(agenda: Agenda, intent: Intent) {
        words = intent.getStringExtra(Intent.EXTRA_TITLE) ?: return
        took = words
        due = intent.getLongExtra("due", 0)
        timed = intent.getBooleanExtra("timed", false)
        writes = agenda.lists.first().id
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong("place", place)
        outState.putString("took", took)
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
        else -> open.filter { belongs(it, place) }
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
        else -> agenda.tagAt(place)?.let { "#$it" } ?: agenda.lists.firstOrNull { it.id == place }?.name.orEmpty()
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
    var editing by remember { mutableStateOf(false) }
    var seeking by remember { mutableStateOf<String?>(null) }
    BackHandler(editing || seeking != null) {
        editing = false
        seeking = null
    }
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp).verticalScroll(rememberScrollState())
        ) {
            Row(Modifier.fillMaxWidth().padding(top = 7.dp, bottom = 14.dp), Arrangement.End) {
                val seek = seeking
                if (seek != null) Seek(seek, { seeking = it }) { seeking = null }
                else if (editing) {
                    PageRound(PageSign.TICK, stringResource(R.string.notes_done), Blue, Color.White, 42) { editing = false }
                } else {
                    Row(Modifier.pageGlass(42).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Tool(PageSign.SEARCH, R.string.reminders_search) { seeking = "" }
                        Tool(PageSign.LIST_ADD, R.string.reminders_add_list) { onOpen(ADDING) }
                        Tool(PageSign.MORE, R.string.reminders_edit_lists) { editing = true }
                    }
                }
            }
            val seek = seeking
            if (seek != null) {
                val found = if (seek.isBlank()) emptyList() else agenda.all.filter { it.text.contains(seek.trim(), true) }
                for (one in found) {
                    Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpen(one.list) }) {
                        AngelText(one.text, Modifier.padding(top = 11.dp), size = 17.sp, maxLines = 1)
                        AngelText(
                            nameOf(agenda, one.list),
                            Modifier.padding(bottom = 10.dp),
                            color = colorOf(agenda, one.list),
                            size = 14.sp,
                        )
                        Box(Modifier.fillMaxWidth().height(0.5.dp).background(pageLine))
                    }
                }
                return@Column
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (pair in listOf(TODAY to SCHEDULED, ALL to FLAGGED, COMPLETED to HOME)) {
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                        Card(agenda, pair.first, Modifier.weight(1f), onOpen)
                        if (pair.second == HOME) Spacer(Modifier.weight(1f))
                        else Card(agenda, pair.second, Modifier.weight(1f), onOpen)
                    }
                }
            }
            AngelText(
                stringResource(R.string.reminders_lists),
                Modifier.padding(start = 16.dp, top = 24.dp, bottom = 10.dp),
                size = 20.sp,
                weight = FontWeight.Bold,
            )
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(pagePaper)) {
                agenda.lists.forEachIndexed { index, list ->
                    Swipe({ if (agenda.lists.size > 1) agenda.removeList(list.id) }, agenda.lists.size > 1) {
                        Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpen(list.id) }) {
                            if (index > 0) {
                                Box(Modifier.padding(start = 56.dp, end = 16.dp).fillMaxWidth().height(0.5.dp).background(pageLine))
                            }
                            Row(
                                Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 16.dp),
                                Arrangement.spacedBy(13.dp),
                                Alignment.CenterVertically,
                            ) {
                                if (editing && agenda.lists.size > 1) {
                                    val name = stringResource(R.string.notes_delete)
                                    Canvas(
                                        Modifier.size(22.dp).semantics { contentDescription = name }.clickable(null, null) {
                                            agenda.removeList(list.id)
                                        }
                                    ) {
                                        drawCircle(Red)
                                        val edge = 6.dp.toPx()
                                        drawLine(Color.White, Offset(edge, center.y), Offset(size.width - edge, center.y), 2.dp.toPx(), StrokeCap.Round)
                                    }
                                }
                                Badge(PageSign.ROWS, Color(list.color), 27)
                                AngelText(list.name, Modifier.weight(1f), size = 17.sp, maxLines = 1)
                                AngelText(
                                    agenda.at(list.id).size.toString(),
                                    color = AngelTheme.colors.textSecondary,
                                    size = 17.sp,
                                )
                                PageMark(PageSign.CHEVRON, AngelTheme.colors.textSecondary.copy(alpha = 0.6f), Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }
            val tags = agenda.tags
            if (tags.isNotEmpty()) {
                AngelText(
                    stringResource(R.string.reminders_tags),
                    Modifier.padding(start = 16.dp, top = 24.dp, bottom = 10.dp),
                    size = 20.sp,
                    weight = FontWeight.Bold,
                )
                Tags(tags, emptyList(), Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(pagePaper).padding(14.dp)) {
                    onOpen(placeOf(it))
                }
            }
            Spacer(Modifier.height(130.dp))
        }
        Box(Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 24.dp, bottom = 12.dp)) {
            PageRound(PageSign.PLUS, stringResource(R.string.reminders_new), Blue, Color.White, 44, onNew)
        }
    }
}

@Composable
private fun Tool(sign: PageSign, name: Int, onClick: () -> Unit) {
    val words = stringResource(name)
    Box(
        Modifier.width(50.dp).height(42.dp).semantics { contentDescription = words }
            .clickable(null, null, role = Role.Button, onClick = onClick),
        Alignment.Center,
    ) {
        PageMark(sign, AngelTheme.colors.textPrimary)
    }
}

@Composable
private fun Seek(text: String, onChange: (String) -> Unit, onEnd: () -> Unit) {
    val asked = remember { FocusRequester() }
    LaunchedEffect(Unit) { asked.requestFocus() }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).pageGlass(42).padding(horizontal = 12.dp),
            Arrangement.spacedBy(8.dp),
            Alignment.CenterVertically,
        ) {
            PageMark(PageSign.SEARCH, AngelTheme.colors.textSecondary, Modifier.size(19.dp))
            Box(Modifier.weight(1f)) {
                if (text.isEmpty()) {
                    AngelText(stringResource(R.string.reminders_search), color = AngelTheme.colors.textSecondary, size = 17.sp)
                }
                BasicTextField(
                    text,
                    onChange,
                    Modifier.fillMaxWidth().focusRequester(asked),
                    textStyle = TextStyle(AngelTheme.colors.textPrimary, 17.sp, fontFamily = AngelTheme.type.text),
                    cursorBrush = SolidColor(Blue),
                    singleLine = true,
                )
            }
        }
        PageRound(PageSign.CROSS, stringResource(R.string.notes_back), size = 42, onClick = onEnd)
    }
}

@Composable
internal fun Badge(sign: PageSign, color: Color, size: Int) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(color), Alignment.Center) {
        PageMark(sign, Color.White, Modifier.size((size * 0.56f).dp))
    }
}

/** A group: its color, a sign and its name in white, and how many there are. */
@Composable
private fun Card(agenda: Agenda, place: Long, modifier: Modifier, onOpen: (Long) -> Unit) {
    val sign =
        when (place) {
            TODAY, SCHEDULED -> PageSign.CALENDAR
            FLAGGED -> PageSign.FLAG
            COMPLETED -> PageSign.TICK
            ALL -> PageSign.TRAY
            else -> PageSign.ROWS
        }
    val (above, below) =
        when (place) {
            TODAY -> Color(0xFF55BEF8) to Color(0xFF2E9CF6)
            SCHEDULED -> Color(0xFFFF7387) to Color(0xFFFB4660)
            ALL -> if (AngelTheme.colors.isDark) Color(0xFF48484C) to Color(0xFF343438) else Color(0xFF34343A) to Color(0xFF141418)
            FLAGGED -> Color(0xFFFCB25F) to Color(0xFFF99A35)
            COMPLETED -> Color(0xFF9A9AAE) to Color(0xFF7E7E93)
            else -> colorOf(agenda, place).let { it.copy(alpha = 0.8f) to it }
        }
    Box(
        modifier
            .height(74.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(Brush.verticalGradient(listOf(above, below)))
            .clickable(role = Role.Button) { onOpen(place) }
    ) {
        PageMark(sign, Color.White, Modifier.padding(start = 12.dp, top = 10.dp).size(25.dp))
        if (place != COMPLETED) {
            AngelText(
                agenda.at(place).size.toString(),
                Modifier.align(Alignment.TopEnd).padding(end = 10.dp, top = 5.dp),
                color = Color.White,
                size = 27.sp,
                weight = FontWeight.Bold,
            )
        }
        AngelText(
            nameOf(agenda, place),
            Modifier.align(Alignment.BottomStart).padding(start = 11.dp, bottom = 6.dp, end = 10.dp),
            color = Color.White,
            size = 16.sp,
            weight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

/** Uncovers a red button to its right when it slides to the left. */
@Composable
private fun Swipe(onDelete: () -> Unit, enabled: Boolean = true, onIndent: (() -> Unit)? = null, content: @Composable () -> Unit) {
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
                    rememberDraggableState { scope.launch { aside.snapTo((aside.value + it).coerceAtMost(if (onIndent != null) room / 2 else 0f)) } },
                    Orientation.Horizontal,
                    enabled,
                    onDragStopped = { speed ->
                        if (aside.value > room * 0.3f) onIndent?.invoke()
                        rest(if (aside.value < -room / 2 || speed < -900) -room else 0f)
                    },
                )
        ) {
            content()
        }
    }
}

/** One of the lists or of the groups, where they are written and ticked. */
@Composable
private fun Page(agenda: Agenda, place: Long, onNew: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val color = colorOf(agenda, place)
    var writing by remember { mutableStateOf<Long?>(null) }
    /** The one just added, that asks for the keyboard. */
    var asks by remember { mutableStateOf<Long?>(null) }
    /** Those ticked here stay a moment before they leave. */
    var leaving by remember { mutableStateOf(emptySet<Long>()) }
    /** Whether the menu is open, and whether those done are seen too. */
    var menu by remember { mutableStateOf(false) }
    var past by remember { mutableStateOf(false) }
    /** The one whose details are being changed. */
    var details by remember { mutableStateOf<Long?>(null) }
    val shown = agenda.at(place) + if (past) agenda.all.filter { it.done != 0L && belongs(it, place) } else emptyList()
    val seen = if (place == COMPLETED) shown else shown + agenda.all.filter { it.id in leaving && it !in shown && belongs(it, place) }
    val rows = if (place == COMPLETED || place == TODAY || place == SCHEDULED) seen else families(seen.sortedBy { it.id })

    fun add(parent: Long = 0) {
        val reminder =
            Reminder(
                System.currentTimeMillis(),
                if (place > 0) place else agenda.lists.first().id,
                "",
                due = if (place == TODAY || place == SCHEDULED) dayStart() else 0,
                flagged = place == FLAGGED,
                tags = listOfNotNull(agenda.tagAt(place)),
                parent = parent,
            )
        agenda.put(reminder)
        asks = reminder.id
    }

    Column(Modifier.fillMaxSize().background(if (AngelTheme.colors.isDark) Color.Black else Color.White).statusBarsPadding().imePadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 7.dp),
            Arrangement.SpaceBetween,
        ) {
            PageRound(PageSign.BACK, stringResource(R.string.notes_back), size = 42, onClick = onBack)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box {
                    Row(Modifier.pageGlass(42).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Tool(PageSign.SHARE, R.string.reminders_share) {
                            val text = rows.filter { it.text.isNotBlank() }.joinToString("\n") { "- " + it.text }
                            context.startActivity(
                                Intent.createChooser(
                                    Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text),
                                    null,
                                )
                            )
                        }
                        Tool(PageSign.MORE, R.string.reminders_more) { menu = !menu }
                    }
                    if (menu) {
                        val picks = mutableListOf<Pick>()
                        if (place != COMPLETED) {
                            picks +=
                                Pick(
                                    stringResource(if (past) R.string.reminders_hide_done else R.string.reminders_show_done),
                                    PageSign.TICK,
                                ) { past = !past }
                        }
                        if (place > 0 && agenda.lists.size > 1) {
                            picks += Pick(stringResource(R.string.reminders_delete_list), PageSign.BIN, apart = true) {
                                onBack()
                                agenda.removeList(place)
                            }
                        }
                        if (picks.isEmpty()) menu = false else Menu(picks, true) { menu = false }
                    }
                }
                if (writing != null) {
                    PageRound(PageSign.TICK, stringResource(R.string.notes_done), color, Color.White, 42) { focus.clearFocus() }
                }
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
                        Swipe(
                            { agenda.remove(reminder.id) },
                            onIndent = {
                                // It becomes a part of the one above it, or stops being one.
                                val above = rows.takeWhile { it.id != reminder.id }.lastOrNull { it.parent == 0L }
                                if (reminder.parent != 0L) agenda.put(reminder.copy(parent = 0))
                                else if (above != null && agenda.parts(reminder.id).isEmpty()) {
                                    agenda.put(reminder.copy(parent = above.id, list = above.list))
                                }
                            }.takeIf { place > 0 },
                        ) {
                            Line(
                                agenda,
                                reminder,
                                reminder.parent != 0L && rows.any { it.id == reminder.parent },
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
                                    if (done) leaving = leaving + agenda.parts(reminder.id).filter { it.done == 0L }.map { it.id }
                                    agenda.tick(reminder)
                                    // It is done for now, and the next one waits its turn.
                                    if (done) reminder.again()?.let(agenda::put)
                                },
                                onLeave = { leaving = leaving - reminder.id },
                                isLeaving = reminder.id in leaving,
                                onNext = { if (place != COMPLETED) add(reminder.parent) },
                                onDetails = {
                                    focus.clearFocus()
                                    details = reminder.id
                                },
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
                    PageRound(PageSign.PLUS, stringResource(R.string.reminders_new), color, Color.White, 44, onNew)
                }
            }
        }
    }
    details?.let { id ->
        agenda[id]?.let { ReminderSheet(agenda, it.list, "", it) { details = null } }
    }
}

/** Each one with its parts under it. */
private fun families(all: List<Reminder>): List<Reminder> {
    val here = all.map { it.id }.toSet()
    val parts = all.filter { it.parent in here }.groupBy { it.parent }
    return all.filter { it.parent !in here }.flatMap { listOf(it) + parts[it.id].orEmpty() }
}

private fun belongs(reminder: Reminder, place: Long) =
    when (place) {
        TODAY -> reminder.due != 0L && reminder.due < dayStart(1)
        SCHEDULED -> reminder.due != 0L
        ALL -> true
        FLAGGED -> reminder.flagged
        else -> if (place <= TAGS) reminder.tags.any { placeOf(it) == place } else reminder.list == place
    }

/** One of them: its circle, its words and when it is. */
@Composable
private fun Line(
    agenda: Agenda,
    reminder: Reminder,
    part: Boolean,
    asks: Boolean,
    onAsked: () -> Unit,
    onWriting: (Boolean) -> Unit,
    onTick: () -> Unit,
    onLeave: () -> Unit,
    isLeaving: Boolean,
    onNext: () -> Unit,
    onDetails: () -> Unit,
) {
    val context = LocalContext.current
    val color = colorOf(agenda, reminder.list)
    val asked = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    var noted by remember { mutableStateOf(false) }
    /** It stays open while going from its words to its note. */
    var within by remember { mutableStateOf(false) }
    LaunchedEffect(focused, noted) {
        val now = focused || noted
        if (now == within) return@LaunchedEffect
        if (!now) delay(80)
        within = now
        onWriting(now)
    }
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
            // The one that is being written is lifted from the page.
            .padding(start = if (part) 44.dp else 8.dp, end = 8.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(
                androidx.compose.animation.animateColorAsState(
                        if (!within) Color.Transparent else if (AngelTheme.colors.isDark) Color(0xFF1C1C1E) else Color(0xFFF4F4F7)
                    )
                    .value
            )
            .padding(start = 12.dp),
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
                        focused = it.isFocused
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
                    maxLines = 6,
                )
                if (reminder.flagged && !within) PageMark(PageSign.FLAG, Orange, Modifier.size(17.dp))
                if (within) {
                    val name = stringResource(R.string.reminders_details)
                    PageMark(
                        PageSign.INFO,
                        AngelTheme.colors.textPrimary,
                        Modifier.size(20.dp)
                            .semantics { contentDescription = name }
                            .clickable(null, null, role = Role.Button, onClick = onDetails),
                    )
                }
            }
            if (within) {
                Box(Modifier.padding(top = 1.dp, end = 16.dp)) {
                    if (reminder.notes.isEmpty()) {
                        AngelText(stringResource(R.string.reminders_add_note), color = faint.copy(alpha = 0.6f), size = 15.sp)
                    }
                    BasicTextField(
                        reminder.notes,
                        { agenda.put(reminder.copy(notes = it)) },
                        Modifier.fillMaxWidth().onFocusChanged { noted = it.isFocused },
                        textStyle = TextStyle(faint, 15.sp, fontFamily = AngelTheme.type.text),
                        cursorBrush = SolidColor(color),
                        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
                    )
                }
            } else if (reminder.notes.isNotBlank()) {
                AngelText(reminder.notes, Modifier.padding(top = 1.dp, end = 16.dp), color = faint, size = 15.sp, maxLines = 2)
            }
            if (reminder.url.isNotBlank()) {
                AngelText(reminder.url, Modifier.padding(top = 1.dp, end = 16.dp), color = Blue, size = 15.sp, maxLines = 1)
            }
            if (reminder.tags.isNotEmpty() && !within) {
                AngelText(reminder.tags.joinToString(" ") { "#$it" }, Modifier.padding(top = 1.dp, end = 16.dp), color = Blue, size = 15.sp, maxLines = 1)
            }
            if (within) {
                Shelf(context, reminder, agenda.tags) { agenda.put(it) }
            } else if (reminder.due != 0L) {
                val late = !done && if (reminder.timed) reminder.due < System.currentTimeMillis() else reminder.due < dayStart()
                AngelText(
                    whenOf(context, reminder) +
                        if (reminder.repeats > 0) ", " + stringResource(REPEATS[reminder.repeats]).lowercase() else "",
                    Modifier.padding(top = 1.dp),
                    color = if (late) Red else faint,
                    size = 15.sp,
                )
            }
            Box(Modifier.padding(top = 11.dp).fillMaxWidth().height(0.5.dp).background(if (within) Color.Transparent else pageLine))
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

/** One of the choices of a [Menu]. */
internal class Pick(
    val name: String,
    val sign: PageSign? = null,
    val chosen: Boolean = false,
    val apart: Boolean = false,
    /** In small letters under its name. */
    val under: String? = null,
    val on: () -> Unit,
)

/** A menu that grows from where it was asked for, without taking the keyboard away. */
@Composable
internal fun Menu(picks: List<Pick>, atEnd: Boolean = false, onEnd: () -> Unit) {
    val density = LocalDensity.current
    val open = remember { Animatable(0f) }
    LaunchedEffect(Unit) { open.animateTo(1f, spring(0.78f, 420f)) }
    val dark = AngelTheme.colors.isDark
    androidx.compose.ui.window.Popup(
        if (atEnd) Alignment.TopEnd else Alignment.TopStart,
        with(density) { IntOffset(0, 4.dp.roundToPx()) },
        onDismissRequest = onEnd,
        properties = androidx.compose.ui.window.PopupProperties(focusable = false, dismissOnClickOutside = true),
    ) {
        Column(
            Modifier.graphicsLayer {
                    val now = open.value
                    alpha = (now * 1.5f).coerceIn(0f, 1f)
                    scaleX = 0.4f + 0.6f * now
                    scaleY = 0.3f + 0.7f * now
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(if (atEnd) 0.95f else 0.05f, 0f)
                }
                .width(androidx.compose.foundation.layout.IntrinsicSize.Max)
                .widthIn(212.dp, 300.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(if (dark) Color(0xFA252528) else Color(0xFAFAFAFC))
                .border(0.7.dp, if (dark) Color(0x30FFFFFF) else Color(0x14000000), RoundedCornerShape(28.dp))
                .padding(vertical = 10.dp)
        ) {
            for (pick in picks) {
                if (pick.apart) {
                    Box(Modifier.padding(horizontal = 20.dp, vertical = 8.dp).fillMaxWidth().height(0.6.dp).background(pageLine))
                }
                Row(
                    Modifier.fillMaxWidth()
                        .clickable(role = Role.Button) {
                            onEnd()
                            pick.on()
                        }
                        .height(if (pick.under != null) 50.dp else 42.dp)
                        .padding(start = 14.dp, end = 18.dp),
                    Arrangement.spacedBy(9.dp),
                    Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(17.dp)) {
                        if (pick.chosen) PageMark(PageSign.TICK, AngelTheme.colors.textPrimary, Modifier.size(17.dp))
                    }
                    if (pick.sign != null) PageMark(pick.sign, AngelTheme.colors.textPrimary, Modifier.size(20.dp))
                    Column {
                        AngelText(pick.name, size = 17.sp, maxLines = 1)
                        if (pick.under != null) AngelText(pick.under, color = AngelTheme.colors.textSecondary, size = 13.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** Under the one that is being written: when it is, at what time, how it sounds and its flag. */
@Composable
private fun Shelf(context: Context, reminder: Reminder, tags: List<String>, onChange: (Reminder) -> Unit) {
    val ask =
        androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
        ) {}
    /** Which of the menus is open. */
    var menu by remember { mutableStateOf(0) }
    fun set(due: Long, timed: Boolean) {
        if (due != 0L && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED) {
            ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        onChange(
            reminder.copy(
                due = due,
                timed = timed,
                urgent = reminder.urgent && timed,
                repeats = if (due == 0L) 0 else reminder.repeats,
            )
        )
    }
    /** To another day, at the hour it had. */
    fun toDay(start: Long) {
        if (!reminder.timed) return set(start, false)
        val old = Calendar.getInstance().apply { timeInMillis = reminder.due }
        val at = Calendar.getInstance().apply { timeInMillis = start }
        at.set(Calendar.HOUR_OF_DAY, old.get(Calendar.HOUR_OF_DAY))
        at.set(Calendar.MINUTE, old.get(Calendar.MINUTE))
        set(at.timeInMillis, true)
    }
    fun atHour(hour: Int, minute: Int) {
        val at = Calendar.getInstance()
        if (reminder.due != 0L) at.timeInMillis = reminder.due
        at.set(Calendar.HOUR_OF_DAY, hour)
        at.set(Calendar.MINUTE, minute)
        at.set(Calendar.SECOND, 0)
        at.set(Calendar.MILLISECOND, 0)
        set(at.timeInMillis, true)
    }
    fun pickDay() {
        val at = Calendar.getInstance()
        if (reminder.due != 0L) at.timeInMillis = reminder.due
        DatePickerDialog(
                context,
                { _, year, month, day ->
                    val start = Calendar.getInstance()
                    start.set(year, month, day, 0, 0, 0)
                    start.set(Calendar.MILLISECOND, 0)
                    toDay(start.timeInMillis)
                },
                at.get(Calendar.YEAR),
                at.get(Calendar.MONTH),
                at.get(Calendar.DAY_OF_MONTH),
            )
            .show()
    }
    fun pickHour() {
        val at = Calendar.getInstance()
        val soon = (at.get(Calendar.HOUR_OF_DAY) + 1).coerceAtMost(23)
        if (reminder.timed) at.timeInMillis = reminder.due
        TimePickerDialog(
                context,
                { _, hour, minute -> atHour(hour, minute) },
                if (reminder.timed) at.get(Calendar.HOUR_OF_DAY) else soon,
                if (reminder.timed) at.get(Calendar.MINUTE) else 0,
                DateFormat.is24HourFormat(context),
            )
            .show()
    }
    val clock = DateFormat.getTimeFormat(context)
    val none = stringResource(R.string.reminders_no_one)
    val custom = stringResource(R.string.reminders_custom)
    val has = reminder.due != 0L
    Row(
        Modifier.padding(top = 9.dp).horizontalScroll(rememberScrollState()).padding(end = 16.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        Box {
            Quick(
                PageSign.CALENDAR,
                stringResource(R.string.reminders_date),
                if (has) whenOf(context, reminder.copy(timed = false)) else null,
            ) { menu = if (menu == 1) 0 else 1 }
            if (menu == 1) {
                val today = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
                val weekend = Math.floorMod(Calendar.SATURDAY - today, 7).let { if (it == 0) 7 else it }
                val week = Math.floorMod(Calendar.MONDAY - today, 7).let { if (it == 0) 7 else it }
                Menu(
                    listOf(Pick(none, chosen = !has) { set(0, false) }) +
                        listOf(
                                R.string.reminders_today to 0,
                                R.string.reminders_tomorrow to 1,
                                R.string.reminders_weekend to weekend,
                                R.string.reminders_week to week,
                            )
                            .mapIndexed { i, (name, days) ->
                                Pick(stringResource(name), PageSign.CALENDAR, apart = i == 0) { toDay(dayStart(days)) }
                            } +
                        Pick(custom, PageSign.MORE) { pickDay() }
                ) { menu = 0 }
            }
        }
        if (has) {
            Box {
                Quick(
                    PageSign.CLOCK,
                    stringResource(R.string.reminders_hour),
                    if (reminder.timed) clock.format(Date(reminder.due)) else null,
                ) { menu = if (menu == 2) 0 else 2 }
                if (menu == 2) {
                    Menu(
                        listOf(Pick(none, chosen = !reminder.timed) {
                            val at = Calendar.getInstance().apply { timeInMillis = reminder.due }
                            at.set(Calendar.HOUR_OF_DAY, 0)
                            at.set(Calendar.MINUTE, 0)
                            set(at.timeInMillis, false)
                        }) +
                            listOf(
                                    9 to R.string.reminders_morning,
                                    12 to R.string.reminders_noon,
                                    15 to R.string.reminders_afternoon,
                                    18 to R.string.reminders_evening,
                                    21 to R.string.reminders_night,
                                ).mapIndexed { i, (at, part) ->
                                val name = clock.format(Date(dayStart() + at * 3600_000L))
                                Pick(name, PageSign.CLOCK, apart = i == 0, under = stringResource(part)) { atHour(at, 0) }
                            } +
                            Pick(custom, PageSign.MORE) { pickHour() }
                    ) { menu = 0 }
                }
            }
            Quick(PageSign.ALARM, stringResource(R.string.reminders_urgent), on = reminder.urgent) {
                if (reminder.timed) onChange(reminder.copy(urgent = !reminder.urgent))
                else {
                    // It needs an hour to sound at: the next one.
                    val at = Calendar.getInstance().apply { timeInMillis = reminder.due }
                    at.set(Calendar.HOUR_OF_DAY, (Calendar.getInstance().get(Calendar.HOUR_OF_DAY) + 1).coerceAtMost(23))
                    onChange(reminder.copy(due = at.timeInMillis, timed = true, urgent = true))
                }
            }
            Box {
                Quick(
                    PageSign.REPEAT,
                    stringResource(R.string.reminders_repeat),
                    if (reminder.repeats > 0) stringResource(REPEATS[reminder.repeats]) else null,
                ) { menu = if (menu == 3) 0 else 3 }
                if (menu == 3) {
                    Menu(
                        REPEATS.mapIndexed { i, name ->
                            Pick(stringResource(name), chosen = i == reminder.repeats, apart = i == 1) {
                                onChange(reminder.copy(repeats = i))
                            }
                        }
                    ) { menu = 0 }
                }
            }
        }
        Box {
            Quick(PageSign.HASH, stringResource(R.string.reminders_tags), reminder.tags.joinToString(" ") { "#$it" }.ifEmpty { null }) {
                menu = if (menu == 4) 0 else 4
            }
            if (menu == 4) {
                Menu(
                    tags.map { tag ->
                        val on = tag in reminder.tags
                        Pick("#$tag", chosen = on) { onChange(reminder.copy(tags = if (on) reminder.tags - tag else reminder.tags + tag)) }
                    } + Pick(stringResource(R.string.reminders_new_tag), PageSign.PLUS, apart = tags.isNotEmpty()) { menu = 5 }
                ) { menu = 0 }
            }
        }
        if (menu == 5) {
            androidx.compose.ui.window.Dialog(
                { menu = 0 },
                androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
            ) {
                NameAlert("", R.string.reminders_new_tag, "", Blue, { menu = 0 }) {
                    menu = 0
                    tagOf(it)?.let { tag -> onChange(reminder.copy(tags = (reminder.tags + tag).distinct())) }
                }
            }
        }
        Quick(PageSign.FLAG, stringResource(R.string.reminders_flag), on = reminder.flagged, color = Orange) {
            onChange(reminder.copy(flagged = !reminder.flagged))
        }
    }
}

/** One of those buttons: only its sign, or with what was chosen in it. */
@Composable
private fun Quick(
    sign: PageSign,
    name: String,
    value: String? = null,
    on: Boolean = value != null,
    color: Color = Blue,
    onClick: () -> Unit,
) {
    val ink = if (on) color else AngelTheme.colors.textPrimary
    Row(
        Modifier.height(30.dp)
            .clip(CircleShape)
            .background(if (on) color.copy(alpha = 0.14f) else AngelTheme.colors.textPrimary.copy(alpha = 0.07f))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = name }
            .padding(horizontal = if (value != null) 11.dp else 8.dp),
        Arrangement.spacedBy(5.dp),
        Alignment.CenterVertically,
    ) {
        PageMark(sign, ink, Modifier.size(16.dp))
        if (value != null) AngelText(value, color = ink, size = 15.sp, maxLines = 1)
    }
}

/** A tag as it is kept: one word, without its sign. */
internal fun tagOf(words: String) = words.trim().trimStart('#').replace(Regex("\\s+"), "-").ifEmpty { null }

/** The tags in a row that breaks, those of [on] with their color. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun Tags(tags: List<String>, on: List<String>, modifier: Modifier, onTag: (String) -> Unit) {
    androidx.compose.foundation.layout.FlowRow(modifier, Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        for (tag in tags) {
            val chosen = tag in on
            Box(
                Modifier.height(34.dp)
                    .clip(CircleShape)
                    .background(if (chosen) Blue else AngelTheme.colors.textPrimary.copy(alpha = 0.09f))
                    .clickable(role = Role.Button) { onTag(tag) }
                    .padding(horizontal = 13.dp),
                Alignment.Center,
            ) {
                AngelText("#$tag", color = if (chosen) Color.White else AngelTheme.colors.textPrimary, size = 15.sp, maxLines = 1)
            }
        }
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
            Badge(PageSign.ROWS, color, 84)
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
