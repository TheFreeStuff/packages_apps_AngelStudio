/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.content.Intent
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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.waitForUpOrCancellation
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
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

private const val NOWHERE = 0L
private val Yellow = Color(0xFFFFCC00)

/** The notes of the phone, for the iOS UltraTheme. */
class NotesActivity : ComponentActivity() {
    private val book by lazy { Notebook(this) }
    private var open by mutableStateOf(NOWHERE)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) receive(intent)
        else open = savedInstanceState.getLong(OPEN, NOWHERE)
        setContent {
            AngelTheme {
                BackHandler(open != NOWHERE) { open = NOWHERE }
                AnimatedContent(
                    open,
                    Modifier.background(pageGround),
                    transitionSpec = {
                        val enters = targetState != NOWHERE
                        val move = spring<IntOffset>(1f, 380f)
                        slideInHorizontally(move) { if (enters) it else -it / 3 }
                            .togetherWith(
                                slideOutHorizontally(move) { if (enters) -it / 3 else it }
                            )
                            .apply { targetContentZIndex = if (enters) 1f else 0f }
                    },
                    label = "note",
                ) { id ->
                    if (id == NOWHERE) {
                        Shelf(book, { open = it }, { open = System.currentTimeMillis() })
                    } else {
                        Sheet(book, id) { open = NOWHERE }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receive(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong(OPEN, open)
    }

    /** A text shared from another app becomes a note. */
    private fun receive(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString() ?: return
        val id = System.currentTimeMillis()
        book.put(id, text)
        open = id
    }

    private companion object {
        const val OPEN = "open"
    }
}

/** All of them, by how long ago they were changed. */
@Composable
private fun Shelf(book: Notebook, onOpen: (Long) -> Unit, onNew: () -> Unit) {
    var words by rememberSaveable { mutableStateOf("") }
    val found = book.notes.filter { words.isBlank() || it.text.contains(words.trim(), true) }
    val groups = groups(found)
    val focus = LocalFocusManager.current
    Box(Modifier.fillMaxSize().background(pageGround)) {
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 34.dp, bottom = 130.dp),
        ) {
            item(key = "title") {
                Column(Modifier.padding(start = 4.dp)) {
                    AngelText(stringResource(R.string.notes), size = 34.sp, weight = FontWeight.Bold)
                    AngelText(
                        if (book.notes.isEmpty()) stringResource(R.string.notes_none)
                        else pluralStringResource(R.plurals.notes_count, book.notes.size, book.notes.size),
                        color = AngelTheme.colors.textSecondary,
                        size = 15.sp,
                    )
                }
            }
            for ((name, notes) in groups) {
                item(key = name) {
                    AngelText(
                        name,
                        Modifier.padding(start = 4.dp, top = 24.dp, bottom = 9.dp),
                        size = 20.sp,
                        weight = FontWeight.Bold,
                    )
                }
                itemsIndexed(notes, key = { _, note -> note.id }) { index, note ->
                    NoteRow(
                        note,
                        first = index == 0,
                        last = index == notes.lastIndex,
                        onOpen = { onOpen(note.id) },
                        onPin = { book.pin(note.id) },
                        onDelete = { book.remove(note.id) },
                        Modifier.animateItem(),
                    )
                }
            }
        }
        Row(
            Modifier.align(Alignment.BottomCenter)
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
            Arrangement.spacedBy(10.dp),
            Alignment.CenterVertically,
        ) {
            Row(
                Modifier.weight(1f).pageGlass().padding(horizontal = 14.dp),
                Arrangement.spacedBy(9.dp),
                Alignment.CenterVertically,
            ) {
                PageMark(PageSign.SEARCH, AngelTheme.colors.textPrimary)
                Box(Modifier.weight(1f)) {
                    if (words.isEmpty()) {
                        AngelText(
                            stringResource(R.string.notes_search),
                            color = AngelTheme.colors.textSecondary,
                            size = 17.sp,
                        )
                    }
                    BasicTextField(
                        words,
                        { words = it },
                        Modifier.fillMaxWidth(),
                        textStyle = TextStyle(AngelTheme.colors.textPrimary, 17.sp, fontFamily = AngelTheme.type.text),
                        cursorBrush = SolidColor(Yellow),
                        singleLine = true,
                    )
                }
                if (words.isNotEmpty()) {
                    PageMark(
                        PageSign.CROSS,
                        AngelTheme.colors.textSecondary,
                        Modifier.clickable {
                            words = ""
                            focus.clearFocus()
                        },
                    )
                }
            }
            PageRound(PageSign.WRITE, stringResource(R.string.notes_new), onClick = onNew)
        }
    }
}

@Composable
private fun groups(notes: List<Note>): List<Pair<String, List<Note>>> {
    val pinned = stringResource(R.string.notes_pinned)
    val today = stringResource(R.string.notes_today)
    val yesterday = stringResource(R.string.notes_yesterday)
    val week = stringResource(R.string.notes_week)
    val month = stringResource(R.string.notes_month)
    val midnight =
        Calendar.getInstance().run {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            timeInMillis
        }
    return notes
        .sortedBy { !it.pinned }
        .groupBy {
            val days = (midnight - it.time) / DateUtils.DAY_IN_MILLIS.toFloat()
            when {
                it.pinned -> pinned
                days <= 0 -> today
                days <= 1 -> yesterday
                days <= 7 -> week
                days <= 30 -> month
                else ->
                    DateFormat.format(DateFormat.getBestDateTimePattern(java.util.Locale.getDefault(), "yMMMM"), it.time)
                        .toString()
                        .replaceFirstChar { letter -> letter.uppercase() }
            }
        }
        .toList()
}

/** One of the list. It slides to the left to delete it and to the right to pin it. */
@Composable
private fun NoteRow(
    note: Note,
    first: Boolean,
    last: Boolean,
    onOpen: () -> Unit,
    onPin: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val room = with(LocalDensity.current) { 84.dp.toPx() }
    val aside = remember { Animatable(0f) }
    val shape =
        RoundedCornerShape(
            if (first) 26.dp else 0.dp,
            if (first) 26.dp else 0.dp,
            if (last) 26.dp else 0.dp,
            if (last) 26.dp else 0.dp,
        )
    Box(modifier.fillMaxWidth().clip(shape).background(pagePaper)) {
        val pin = stringResource(if (note.pinned) R.string.notes_unpin else R.string.notes_pin)
        val delete = stringResource(R.string.notes_delete)
        fun rest(to: Float) = scope.launch { aside.animateTo(to, spring(0.9f, 420f)) }
        // Only what the row uncovers can be seen and pressed.
        if (aside.value != 0f) {
            Row(Modifier.matchParentSize(), Arrangement.SpaceBetween) {
                Under(PageSign.PIN, pin, Color(0xFFFF9500), with(LocalDensity.current) { aside.value.coerceAtLeast(0f).toDp() }) {
                    rest(0f)
                    onPin()
                }
                Under(PageSign.BIN, delete, Color(0xFFFF3B30), with(LocalDensity.current) { (-aside.value).coerceAtLeast(0f).toDp() }) {
                    onDelete()
                }
            }
        }
        Column(
            Modifier.offset { IntOffset(aside.value.roundToInt(), 0) }
                .fillMaxWidth()
                .background(pagePaper)
                .draggable(
                    rememberDraggableState { scope.launch { aside.snapTo(aside.value + it) } },
                    Orientation.Horizontal,
                    onDragStopped = { speed ->
                        val far = size(context)
                        when {
                            aside.value < -far * 0.55f -> onDelete()
                            aside.value > far * 0.55f -> {
                                rest(0f)
                                onPin()
                            }
                            aside.value < -room / 2 || speed < -900 -> rest(-room)
                            aside.value > room / 2 || speed > 900 -> rest(room)
                            else -> rest(0f)
                        }
                    },
                )
                .clickable(role = Role.Button) { if (aside.value == 0f) onOpen() else rest(0f) }
                .padding(start = 18.dp, end = 16.dp)
        ) {
            if (!first) Box(Modifier.fillMaxWidth().height(0.5.dp).background(pageLine))
            AngelText(
                note.title.ifEmpty { stringResource(R.string.notes_new) },
                Modifier.padding(top = 11.dp),
                size = 17.sp,
                weight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Row(Modifier.padding(top = 2.dp, bottom = 12.dp), Arrangement.spacedBy(8.dp)) {
                AngelText(short(context, note.time), size = 15.sp, maxLines = 1)
                AngelText(
                    note.rest.ifEmpty { stringResource(R.string.notes_no_more) },
                    Modifier.weight(1f),
                    color = AngelTheme.colors.textSecondary,
                    size = 15.sp,
                    maxLines = 1,
                )
            }
        }
    }
}

private fun size(context: android.content.Context) = context.resources.displayMetrics.widthPixels

@Composable
private fun Under(sign: PageSign, name: String, color: Color, width: Dp, onClick: () -> Unit) {
    Box(
        Modifier.width(width)
            .fillMaxHeight()
            .background(color)
            .semantics { contentDescription = name }
            .clickable(role = Role.Button, onClick = onClick),
        Alignment.Center,
    ) {
        if (width > 40.dp) PageMark(sign, Color.White)
    }
}

/** The hour if it is of today, the day of the week if it is recent, or the date. */
private fun short(context: android.content.Context, time: Long): String {
    val locale = java.util.Locale.getDefault()
    return when {
        DateUtils.isToday(time) -> DateFormat.getTimeFormat(context).format(Date(time))
        System.currentTimeMillis() - time < 6 * DateUtils.DAY_IN_MILLIS ->
            DateFormat.format("EEEE", time).toString().replaceFirstChar { it.uppercase(locale) }
        else -> DateFormat.getDateFormat(context).format(Date(time))
    }
}

/** One of them, to write in it. */
@Composable
private fun Sheet(book: Notebook, id: Long, onBack: () -> Unit) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val start = remember(id) { book[id] }
    var value by remember(id) { mutableStateOf(TextFieldValue(start?.text.orEmpty(), TextRange(start?.text.orEmpty().length))) }
    val past = remember(id) { mutableStateListOf<TextFieldValue>() }
    var writing by remember { mutableStateOf(false) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val asked = remember { FocusRequester() }
    val latest by rememberUpdatedState(value)

    LaunchedEffect(value.text) {
        delay(400)
        book.put(id, value.text)
    }
    DisposableEffect(id) { onDispose { book.put(id, latest.text) } }
    LaunchedEffect(id) {
        if (start == null) {
            delay(250)
            asked.requestFocus()
        }
    }

    fun change(next: TextFieldValue) {
        if (next.text != value.text) {
            past += value
            if (past.size > 60) past.removeAt(0)
        }
        value = continueList(value, next)
    }

    val ink = AngelTheme.colors.textPrimary
    val faint = AngelTheme.colors.textSecondary
    val page = if (AngelTheme.colors.isDark) Color.Black else Color.White
    Column(Modifier.fillMaxSize().background(page).statusBarsPadding().imePadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 7.dp),
            Arrangement.spacedBy(10.dp),
            Alignment.CenterVertically,
        ) {
            PageRound(PageSign.BACK, stringResource(R.string.notes_back), onClick = onBack)
            Spacer(Modifier.weight(1f))
            if (writing && past.isNotEmpty()) {
                PageRound(PageSign.UNDO, stringResource(R.string.notes_undo)) { value = past.removeAt(past.lastIndex) }
            }
            if (value.text.isNotBlank()) {
                val share = stringResource(R.string.notes_share)
                PageRound(PageSign.SHARE, share) {
                    context.startActivity(
                        Intent.createChooser(
                            Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, value.text),
                            null,
                        )
                    )
                }
            }
            if (writing) {
                PageRound(PageSign.TICK, stringResource(R.string.notes_done), Yellow, Color.Black) { focus.clearFocus() }
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            AngelText(
                DateUtils.formatDateTime(
                    context,
                    start?.time ?: id,
                    DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_SHOW_TIME,
                ),
                Modifier.align(Alignment.CenterHorizontally).padding(vertical = 8.dp),
                color = faint,
                size = 13.sp,
            )
            BasicTextField(
                value,
                ::change,
                Modifier.fillMaxWidth()
                    .focusRequester(asked)
                    .onFocusChanged { writing = it.isFocused }
                    .pointerInput(id) {
                        // The circle of a task is ticked without starting to write.
                        awaitEachGesture {
                            val down = awaitFirstDown(false, PointerEventPass.Initial)
                            val at = taskAt(layout, latest.text, down.position - Offset(20.dp.toPx(), 0f)) ?: return@awaitEachGesture
                            down.consume()
                            if (waitForUpOrCancellation(PointerEventPass.Initial) == null) return@awaitEachGesture
                            val done = latest.text.startsWith(TASK_DONE, at)
                            change(
                                latest.copy(
                                    text = latest.text.replaceRange(at, at + 2, if (done) TASK else TASK_DONE)
                                )
                            )
                        }
                    }
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                textStyle = TextStyle(ink, 17.sp, fontFamily = AngelTheme.type.text),
                cursorBrush = SolidColor(Yellow),
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
                visualTransformation = remember(faint) { Dress(faint) },
                onTextLayout = { layout = it },
            )
            Spacer(
                Modifier.fillMaxWidth().height(300.dp).clickable(null, null) {
                    value = value.copy(selection = TextRange(value.text.length))
                    asked.requestFocus()
                }
            )
        }
        Row(
            Modifier.fillMaxWidth()
                .then(if (writing) Modifier.padding(bottom = 10.dp) else Modifier.navigationBarsPadding().padding(bottom = 12.dp))
                .padding(horizontal = 24.dp),
            Arrangement.SpaceBetween,
        ) {
            PageRound(PageSign.LIST, stringResource(R.string.notes_list)) {
                change(toggleTask(value))
                asked.requestFocus()
            }
            if (!writing) {
                PageRound(PageSign.WRITE, stringResource(R.string.notes_done)) { asked.requestFocus() }
            }
        }
    }
}

/** Where the task begins whose circle is at [place], if there is one. */
private fun taskAt(layout: TextLayoutResult?, text: String, place: Offset): Int? {
    if (layout == null || text.isEmpty() || place.y > layout.size.height || place.x > 26 * layout.layoutInput.density.density) {
        return null
    }
    val start = layout.getLineStart(layout.getLineForVerticalPosition(place.y))
    if (start > text.length) return null
    return start.takeIf { text.startsWith(TASK, it) || text.startsWith(TASK_DONE, it) }
}

private fun lineStart(text: String, at: Int) =
    if (at == 0) 0 else text.lastIndexOf('\n', at - 1) + 1

/** The line of the cursor becomes a task, or stops being one. */
private fun toggleTask(value: TextFieldValue): TextFieldValue {
    val at = lineStart(value.text, value.selection.min)
    val was = value.text.startsWith(TASK, at) || value.text.startsWith(TASK_DONE, at)
    val text = value.text.replaceRange(at, if (was) at + 2 else at, if (was) "" else TASK)
    val move = if (was) -2 else 2
    return TextFieldValue(text, TextRange((value.selection.max + move).coerceIn(at, text.length)))
}

/** After a task comes another one, and an empty one ends the list. */
private fun continueList(old: TextFieldValue, new: TextFieldValue): TextFieldValue {
    val at = new.selection.min
    if (new.text.length != old.text.length + 1 || at == 0 || new.text[at - 1] != '\n') return new
    val before = lineStart(new.text, at - 1)
    val line = new.text.substring(before, at - 1)
    if (!line.startsWith(TASK) && !line.startsWith(TASK_DONE)) return new
    if (line.length == 2) {
        return TextFieldValue(new.text.removeRange(before, at), TextRange(before))
    }
    return TextFieldValue(new.text.replaceRange(at, at, TASK), TextRange(at + 2))
}

/** The title is large and what is done fades. Nothing changes its place. */
private class Dress(private val faint: Color) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val dressed = AnnotatedString.Builder(text)
        var at = 0
        text.text.split('\n').forEachIndexed { index, line ->
            val end = at + line.length
            val done = line.startsWith(TASK_DONE)
            val task = done || line.startsWith(TASK)
            if (index == 0 && !task) {
                dressed.addStyle(SpanStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold), at, end)
            }
            if (task) {
                dressed.addStyle(SpanStyle(if (done) Yellow else faint, 22.sp), at, at + 1)
                if (done) dressed.addStyle(SpanStyle(faint), at + 2, end)
            }
            at = end + 1
        }
        return TransformedText(dressed.toAnnotatedString(), OffsetMapping.Identity)
    }
}
