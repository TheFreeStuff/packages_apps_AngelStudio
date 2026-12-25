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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar
import java.util.Date
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import org.theangelos.ui.components.AngelText
import org.theangelos.ui.theme.AngelTheme

private const val NOWHERE = 0L
private val Yellow = Color(0xFFFFCC00)

/** That of the folders. */
private val Gold = Color(0xFFEAAE1C)

/** The notes of the phone, for the iOS UltraTheme. */
class NotesActivity : ComponentActivity() {
    private val book by lazy { Notebook(this) }
    private var open by mutableStateOf(NOWHERE)

    /** The folder that is open, or null in the page with all of them. */
    private var folder by mutableStateOf<String?>(null)

    private fun go(to: String?) {
        folder = to
        book.place = to
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        folder = book.place?.takeIf { it.isEmpty() || it == BIN || it in book.folders }
        if (savedInstanceState == null) receive(intent)
        else open = savedInstanceState.getLong(OPEN, NOWHERE)
        setContent {
            AngelTheme {
                val folder = folder
                Stack(
                    Place(folder, open),
                    parent = {
                        when {
                            it.note != NOWHERE -> Place(it.folder, NOWHERE)
                            it.folder != null -> Place(null, NOWHERE)
                            else -> null
                        }
                    },
                    depth = { it.depth },
                    go = {
                        open = it.note
                        if (it.folder != this.folder) go(it.folder)
                    },
                    Modifier.background(pageGround),
                ) { here ->
                    val write = { open = System.currentTimeMillis() }
                    when {
                        here.note != NOWHERE ->
                            NoteSheet(book, here.note, here.folder.takeIf { it != BIN }.orEmpty()) { open = NOWHERE }
                        here.folder == null -> Folders(book, ::go, { open = it }, write)
                        else -> Shelf(book, here.folder, { go(null) }, { open = it }, write)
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

/** The name of the folder with what is deleted, that nobody can write. */
private const val BIN = "\n"

private data class Place(val folder: String?, val note: Long) {
    val depth
        get() = if (note != NOWHERE) 2 else if (folder != null) 1 else 0
}

/** The first page: the folders, and in what is searched the notes of all of them. */
@Composable
private fun Folders(book: Notebook, onFolder: (String) -> Unit, onOpen: (Long) -> Unit, onNew: () -> Unit) {
    var words by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf(false) }
    var closed by rememberSaveable { mutableStateOf(false) }
    /** The folder whose name is asked, or nothing for a new one. */
    var asking by remember { mutableStateOf<String?>(null) }
    val notes = book.notes
    val found = if (words.isBlank()) emptyList() else notes.filter { it.text.contains(words.trim(), true) }
    BackHandler(editing) { editing = false }
    Box(Modifier.fillMaxSize().background(pageGround)) {
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(start = 17.dp, end = 17.dp, top = 70.dp, bottom = 130.dp),
        ) {
            item(key = "title") {
                AngelText(
                    stringResource(R.string.notes_folders),
                    Modifier.padding(bottom = 21.dp),
                    size = 34.sp,
                    weight = FontWeight.Bold,
                )
            }
            if (words.isNotBlank()) {
                itemsIndexed(found, key = { _, note -> note.id }) { index, note ->
                    NoteRow(
                        note, index == 0, index == found.lastIndex, { onOpen(note.id) }, { book.pin(note.id) },
                        { book.remove(note.id) }, Modifier.animateItem(),
                    )
                }
                return@LazyColumn
            }
            item(key = "phone") {
                val turn by animateFloatAsState(if (closed) -90f else 0f, spring(0.9f, 420f), label = "turn")
                Row(
                    Modifier.fillMaxWidth()
                        .clickable(null, null) { closed = !closed }
                        .padding(top = 6.dp, bottom = 12.dp, end = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AngelText(
                        stringResource(R.string.notes_here), Modifier.weight(1f), size = 20.sp, weight = FontWeight.Bold,
                    )
                    PageMark(
                        PageSign.DOWN, AngelTheme.colors.textSecondary,
                        Modifier.size(17.dp).graphicsLayer { rotationZ = turn },
                    )
                }
            }
            if (closed) return@LazyColumn
            val rows = listOf("") + book.folders + (if (book.deleted.isEmpty()) emptyList() else listOf(BIN))
            itemsIndexed(rows, key = { _, name -> "f$name" }) { index, name ->
                val own = name.isNotEmpty() && name != BIN
                FolderRow(
                    name = folderName(name),
                    count = if (name == BIN) book.deleted.size else notes.count { it.folder == name },
                    sign = if (name == BIN) PageSign.BIN else PageSign.FOLDER,
                    first = index == 0,
                    last = index == rows.lastIndex,
                    faint = editing && !own,
                    onRemove = if (editing && own) ({ book.removeFolder(name) }) else null,
                    Modifier.animateItem(),
                ) {
                    if (!editing) onFolder(name) else if (own) asking = name
                }
            }
        }
        Row(
            Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 3.dp, end = 17.dp),
            Arrangement.spacedBy(11.dp),
        ) {
            if (!editing) {
                PageRound(PageSign.FOLDER_ADD, stringResource(R.string.notes_new_folder)) { asking = "" }
            }
            Box(
                Modifier.pageGlass()
                    .clickable(role = Role.Button) { editing = !editing }
                    .padding(horizontal = 18.dp),
                Alignment.Center,
            ) {
                AngelText(
                    stringResource(if (editing) R.string.notes_done else R.string.notes_edit),
                    size = 17.sp,
                    weight = FontWeight.Medium,
                )
            }
        }
        Finder(words, { words = it }, onNew, Modifier.align(Alignment.BottomCenter))
        asking?.let { old ->
            NameAlert(old, onCancel = { asking = null }) {
                if (old.isEmpty()) book.addFolder(it) else book.renameFolder(old, it)
                asking = null
            }
        }
    }
}

@Composable
private fun folderName(name: String) =
    when (name) {
        "" -> stringResource(R.string.notes)
        BIN -> stringResource(R.string.notes_deleted)
        else -> name
    }

@Composable
private fun FolderRow(
    name: String,
    count: Int,
    sign: PageSign,
    first: Boolean,
    last: Boolean,
    faint: Boolean,
    onRemove: (() -> Unit)?,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val up = if (first) 26.dp else 0.dp
    val down = if (last) 26.dp else 0.dp
    Box(
        modifier.fillMaxWidth()
            .clip(RoundedCornerShape(up, up, down, down))
            .background(pagePaper)
            .clickable(enabled = !faint, role = Role.Button, onClick = onClick)
    ) {
        Row(
            Modifier.fillMaxWidth()
                .height(55.5.dp)
                .graphicsLayer { alpha = if (faint) 0.4f else 1f }
                .padding(start = 15.dp, end = 17.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onRemove != null) {
                Box(
                    Modifier.padding(end = 12.dp)
                        .size(22.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(Color(0xFFFF3B30))
                        .clickable(role = Role.Button, onClick = onRemove),
                    Alignment.Center,
                ) {
                    Box(Modifier.size(11.dp, 2.dp).background(Color.White))
                }
            }
            PageMark(sign, Gold, Modifier.size(27.dp))
            Spacer(Modifier.width(16.dp))
            AngelText(name, Modifier.weight(1f), size = 17.sp, maxLines = 1)
            AngelText(count.toString(), color = AngelTheme.colors.textSecondary, size = 17.sp)
            Spacer(Modifier.width(11.dp))
            PageMark(PageSign.CHEVRON, AngelTheme.colors.textSecondary.copy(alpha = 0.45f), Modifier.size(15.dp))
        }
        if (!last) {
            Box(
                Modifier.align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(start = 58.dp, end = 17.dp)
                    .height(0.7.dp)
                    .background(pageLine)
            )
        }
    }
}

/** Asks for the name of a folder in the middle of the screen. */
@Composable
internal fun NameAlert(
    old: String,
    title: Int = if (old.isEmpty()) R.string.notes_new_folder else R.string.notes_rename,
    start: String = old.ifEmpty { stringResource(R.string.notes_new_folder) },
    cursor: Color = Yellow,
    onCancel: () -> Unit,
    onName: (String) -> Unit,
) {
    var name by remember { mutableStateOf(TextFieldValue(start, TextRange(0, start.length))) }
    val asked = remember { FocusRequester() }
    val rise = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        asked.requestFocus()
        rise.animateTo(1f, spring(1f, 420f))
    }
    BackHandler(onBack = onCancel)
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer { alpha = rise.value }
            .background(Color.Black.copy(alpha = 0.24f))
            .clickable(null, null, onClick = {})
            .imePadding(),
        Alignment.Center,
    ) {
        Column(
            Modifier.width(300.dp)
                .graphicsLayer {
                    scaleX = 1.14f - 0.14f * rise.value
                    scaleY = scaleX
                }
                .clip(RoundedCornerShape(34.dp))
                .background(if (AngelTheme.colors.isDark) Color(0xFF2A2A2D) else Color(0xFFF7F7F9))
                .padding(16.dp)
        ) {
            AngelText(
                stringResource(title),
                Modifier.padding(start = 8.dp, top = 6.dp, bottom = 14.dp),
                size = 17.sp,
                weight = FontWeight.SemiBold,
            )
            BasicTextField(
                name,
                { name = it },
                Modifier.fillMaxWidth()
                    .focusRequester(asked)
                    .clip(RoundedCornerShape(22.dp))
                    .background(AngelTheme.colors.textPrimary.copy(alpha = 0.08f))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                textStyle = TextStyle(AngelTheme.colors.textPrimary, 17.sp, fontFamily = AngelTheme.type.text),
                cursorBrush = SolidColor(cursor),
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
                singleLine = true,
            )
            Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(10.dp)) {
                Answer(stringResource(android.R.string.cancel), false, Modifier.weight(1f), onCancel)
                Answer(stringResource(R.string.notes_save), true, Modifier.weight(1f)) {
                    if (name.text.isNotBlank()) onName(name.text)
                }
            }
        }
    }
}

@Composable
private fun Answer(text: String, strong: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(if (strong) Yellow else AngelTheme.colors.textPrimary.copy(alpha = 0.1f))
            .clickable(role = Role.Button, onClick = onClick),
        Alignment.Center,
    ) {
        AngelText(
            text,
            color = if (strong) Color.Black else AngelTheme.colors.textPrimary,
            size = 17.sp,
            weight = FontWeight.Medium,
        )
    }
}

/** Those of a folder, by how long ago they were changed. */
@Composable
private fun Shelf(book: Notebook, folder: String, onBack: () -> Unit, onOpen: (Long) -> Unit, onNew: () -> Unit) {
    val bin = folder == BIN
    val inside = if (bin) book.deleted else book.notes.filter { it.folder == folder }
    var words by rememberSaveable { mutableStateOf("") }
    val found = inside.filter { words.isBlank() || it.text.contains(words.trim(), true) }
    val groups = if (bin) listOf(stringResource(R.string.notes_kept) to found) else groups(found)
    Box(Modifier.fillMaxSize().background(pageGround)) {
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(start = 17.dp, end = 17.dp, top = 70.dp, bottom = 130.dp),
        ) {
            item(key = "title") {
                Column(Modifier.padding(start = 4.dp)) {
                    AngelText(folderName(folder), size = 34.sp, weight = FontWeight.Bold)
                    AngelText(
                        if (inside.isEmpty()) stringResource(R.string.notes_none)
                        else pluralStringResource(R.plurals.notes_count, inside.size, inside.size),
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
                        color = if (bin) AngelTheme.colors.textSecondary else AngelTheme.colors.textPrimary,
                        size = if (bin) 13.sp else 20.sp,
                        weight = if (bin) FontWeight.Normal else FontWeight.Bold,
                    )
                }
                itemsIndexed(notes, key = { _, note -> note.id }) { index, note ->
                    NoteRow(
                        note,
                        first = index == 0,
                        last = index == notes.lastIndex,
                        // From there it is read by bringing it back.
                        onOpen = { if (bin) book.recover(note.id) else onOpen(note.id) },
                        onPin = { if (bin) book.recover(note.id) else book.pin(note.id) },
                        onDelete = { book.remove(note.id) },
                        Modifier.animateItem(),
                    )
                }
            }
        }
        Box(Modifier.statusBarsPadding().padding(start = 17.dp, top = 3.dp)) {
            PageRound(PageSign.BACK, stringResource(R.string.notes_back), onClick = onBack)
        }
        Finder(words, { words = it }, if (bin) null else onNew, Modifier.align(Alignment.BottomCenter))
    }
}

/** What floats at the bottom: the search, and a new one. */
@Composable
private fun Finder(words: String, onWords: (String) -> Unit, onNew: (() -> Unit)?, modifier: Modifier) {
    val focus = LocalFocusManager.current
    Row(
        modifier.fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
            .padding(start = 28.dp, end = 28.dp, bottom = 12.dp),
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
                    onWords,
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
                        onWords("")
                        focus.clearFocus()
                    },
                )
            }
        }
        if (onNew != null) {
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
