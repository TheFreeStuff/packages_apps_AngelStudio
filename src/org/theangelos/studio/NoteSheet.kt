/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.content.Intent
import android.graphics.Typeface
import android.text.format.DateUtils
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import org.theangelos.ui.components.AngelText
import org.theangelos.ui.theme.AngelTheme

private val Honey = Color(Ink.HONEY)

/** One of the notes, to write in it. A new one goes to [folder]. */
@Composable
internal fun NoteSheet(book: Notebook, id: Long, folder: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val dark = AngelTheme.colors.isDark
    val ink = AngelTheme.colors.textPrimary
    val faint = AngelTheme.colors.textSecondary
    val start = remember(id) { book[id] }
    /** Grows each time that the paper has something new to say. */
    var look by remember(id) { mutableIntStateOf(0) }
    val paper =
        remember(id, dark) {
            NotePaper(context, ink.toArgb(), faint.toArgb()).apply {
                val now = book[id]
                load(now?.text.orEmpty(), now?.marks.orEmpty())
                setSelection(text.length)
                onLook = { look++ }
            }
        }
    var styles by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf(false) }
    /** Once it is deleted, it is not kept again on leaving. */
    var dropped by remember { mutableStateOf(false) }
    fun keep() {
        if (!dropped) book.put(id, paper.text.toString(), folder, paper.marks())
    }

    LaunchedEffect(look) {
        delay(400)
        keep()
    }
    DisposableEffect(paper) { onDispose { keep() } }
    LaunchedEffect(id) {
        if (start == null) {
            delay(250)
            paper.write()
        }
    }
    // Read here, so that the page is drawn again with each of its changes.
    val writing = look >= 0 && paper.isFocused
    val chosen = look >= 0 && paper.selectionStart != paper.selectionEnd
    val blank = look >= 0 && paper.text.isBlank()

    Column(Modifier.fillMaxSize().background(if (dark) Color.Black else Color.White).statusBarsPadding().imePadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 7.dp),
            Arrangement.spacedBy(10.dp),
            Alignment.CenterVertically,
        ) {
            PageRound(PageSign.BACK, stringResource(R.string.notes_back), onClick = onBack)
            Spacer(Modifier.weight(1f))
            if (!blank || paper.canUndo) {
                Box {
                    Row(Modifier.pageGlass().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (paper.canUndo) Sign(PageSign.UNDO, stringResource(R.string.notes_undo)) { paper.undo() }
                        if (!blank) {
                            Sign(PageSign.SHARE, stringResource(R.string.notes_share)) {
                                context.startActivity(
                                    Intent.createChooser(
                                        Intent(Intent.ACTION_SEND)
                                            .setType("text/plain")
                                            .putExtra(Intent.EXTRA_TEXT, paper.text.toString()),
                                        null,
                                    )
                                )
                            }
                            Sign(PageSign.MORE, stringResource(R.string.notes_more)) {
                                keep()
                                menu = true
                            }
                        }
                    }
                    if (menu) {
                        val pinned = book[id]?.pinned == true
                        Menu(
                            listOf(
                                Pick(stringResource(if (pinned) R.string.notes_unpin_note else R.string.notes_pin_note), PageSign.PIN) {
                                    book.pin(id)
                                },
                                Pick(stringResource(R.string.notes_move), PageSign.FOLDER) { moving = true },
                                Pick(stringResource(R.string.notes_delete), PageSign.BIN, apart = true) {
                                    dropped = true
                                    paper.leave()
                                    book.remove(id)
                                    onBack()
                                },
                            ),
                            atEnd = true,
                        ) { menu = false }
                    }
                    if (moving) {
                        val here = book[id]?.folder.orEmpty()
                        val first = stringResource(R.string.notes)
                        Menu(
                            (listOf("") + book.folders).map { name ->
                                Pick(name.ifEmpty { first }, PageSign.FOLDER, chosen = name == here) { book.move(id, name) }
                            },
                            atEnd = true,
                        ) { moving = false }
                    }
                }
            }
            if (writing) {
                PageRound(PageSign.TICK, stringResource(R.string.notes_done), Honey, Color.Black) {
                    styles = false
                    paper.leave()
                }
            }
        }
        AndroidView(
            {
                ScrollView(it).apply {
                    isFillViewport = true
                    isVerticalScrollBarEnabled = false
                    val date = TextView(it)
                    date.text =
                        DateUtils.formatDateTime(
                            it,
                            start?.time ?: id,
                            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_SHOW_TIME,
                        )
                    date.gravity = Gravity.CENTER
                    date.textSize = 13f
                    date.typeface = Typeface.create("angel-inter", Typeface.NORMAL)
                    date.setTextColor(faint.toArgb())
                    val gap = (8 * resources.displayMetrics.density).toInt()
                    date.setPadding(0, gap, 0, gap)
                    val column = LinearLayout(it)
                    column.orientation = LinearLayout.VERTICAL
                    // The paper does not take the keyboard until it is touched.
                    column.isFocusableInTouchMode = true
                    column.addView(date, LinearLayout.LayoutParams(MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                    (paper.parent as? android.view.ViewGroup)?.removeView(paper)
                    column.addView(paper, LinearLayout.LayoutParams(MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    addView(column, MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                }
            },
            Modifier.weight(1f).fillMaxWidth(),
        )
        when {
            styles && writing ->
                Styles(paper, look) {
                    styles = false
                    paper.write()
                }
            writing && chosen ->
                Row(
                    Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp).fillMaxWidth().pageGlass(46).padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Letters(paper, look)
                }
            writing ->
                Row(Modifier.padding(start = 16.dp, bottom = 10.dp).pageGlass(46).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    val format = stringResource(R.string.notes_format)
                    Box(
                        Modifier.width(52.dp).fillMaxHeight().semantics { contentDescription = format }.clickable(role = Role.Button) {
                            paper.rest()
                            styles = true
                        },
                        Alignment.Center,
                    ) {
                        AngelText("Aa", size = 20.sp, weight = FontWeight.Medium)
                    }
                    Sign(PageSign.LIST, stringResource(R.string.notes_list)) { paper.list(TASK) }
                }
            else ->
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
                    Arrangement.SpaceBetween,
                ) {
                    PageRound(PageSign.LIST, stringResource(R.string.notes_list)) {
                        paper.list(TASK)
                        paper.write()
                    }
                    PageRound(PageSign.WRITE, stringResource(R.string.notes_edit)) { paper.write() }
                }
        }
    }
}

@Composable
private fun Sign(sign: PageSign, name: String, onClick: () -> Unit) {
    Box(
        Modifier.width(46.dp).fillMaxHeight().semantics { contentDescription = name }.clickable(role = Role.Button, onClick = onClick),
        Alignment.Center,
    ) {
        PageMark(sign, AngelTheme.colors.textPrimary)
    }
}

/** Bold, italic, underlined, struck and the marker, that share the room there is. */
@Composable
private fun RowScope.Letters(paper: NotePaper, look: Int) {
    for ((kind, letter, name) in
        listOf(
            Triple('b', "B", R.string.notes_bold),
            Triple('i', "I", R.string.notes_italic),
            Triple('u', "U", R.string.notes_under),
            Triple('s', "S", R.string.notes_struck),
        )) {
        val on = look >= 0 && paper.has(kind)
        val says = stringResource(name)
        Box(
            Modifier.weight(1f).fillMaxHeight().semantics { contentDescription = says }.clickable(role = Role.Button) { paper.turn(kind) },
            Alignment.Center,
        ) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(if (on) Honey else Color.Transparent), Alignment.Center) {
                BasicText(
                    letter,
                    style =
                        TextStyle(
                            color = if (on) Color.Black else AngelTheme.colors.textPrimary,
                            fontSize = 20.sp,
                            fontWeight = if (kind == 'b') FontWeight.Bold else FontWeight.Medium,
                            fontStyle = if (kind == 'i') FontStyle.Italic else FontStyle.Normal,
                            fontFamily = AngelTheme.type.text,
                            textDecoration =
                                when (kind) {
                                    'u' -> TextDecoration.Underline
                                    's' -> TextDecoration.LineThrough
                                    else -> null
                                },
                        ),
                )
            }
        }
    }
    val marker = if (look >= 0) paper.marker() else null
    var colors by remember { mutableStateOf(false) }
    val says = stringResource(R.string.notes_marker)
    Box(
        Modifier.weight(1f).fillMaxHeight().semantics { contentDescription = says }.clickable(role = Role.Button) { colors = !colors },
        Alignment.Center,
    ) {
        val color = Color(Ink.colorOf(marker ?: '1'))
        Box(
            Modifier.size(26.dp).clip(RoundedCornerShape(7.dp)).background(color.copy(alpha = if (marker != null) 0.45f else 0.22f)),
            Alignment.Center,
        ) {
            AngelText("A", color = color, size = 17.sp, weight = FontWeight.Bold)
        }
    }
    if (colors) {
        for (kind in Ink.MARKERS) {
            Box(
                Modifier.weight(0.8f).fillMaxHeight().clickable(role = Role.Button) {
                    paper.turn(kind)
                    colors = false
                },
                Alignment.Center,
            ) {
                Box(
                    Modifier.size(24.dp)
                        .clip(CircleShape)
                        .background(Color(Ink.colorOf(kind)))
                        .then(if (kind == marker) Modifier.border(2.5.dp, AngelTheme.colors.textPrimary, CircleShape) else Modifier)
                )
            }
        }
    }
}

/** The styles of the lines, in the place of the keyboard. */
@Composable
private fun Styles(paper: NotePaper, look: Int, onEnd: () -> Unit) {
    val dark = AngelTheme.colors.isDark
    val cell = if (dark) Color(0xFF3A3A3D) else Color(0xFFE9E9EE)
    val now = if (look >= 0) paper.style() else Ink.BODY
    val list = if (look >= 0) paper.list() else null
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp))
            .background(if (dark) Color(0xFF1F1F22) else Color(0xFFF7F7FA))
            .navigationBarsPadding()
            .padding(bottom = 18.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 14.dp, top = 14.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            AngelText(stringResource(R.string.notes_format), Modifier.weight(1f), size = 20.sp, weight = FontWeight.Bold)
            PageRound(PageSign.CROSS, stringResource(R.string.notes_done), size = 40, onClick = onEnd)
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp),
            Arrangement.spacedBy(4.dp),
            Alignment.CenterVertically,
        ) {
            for ((kind, name) in
                listOf(
                    Ink.TITLE to R.string.notes_title,
                    Ink.HEADING to R.string.notes_heading,
                    Ink.SUBHEADING to R.string.notes_subheading,
                    Ink.BODY to R.string.notes_body,
                    Ink.MONO to R.string.notes_mono,
                )) {
                val on = kind == now
                Box(
                    Modifier.height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (on) Honey else Color.Transparent)
                        .clickable(role = Role.Button) { paper.style(kind) }
                        .padding(horizontal = 12.dp),
                    Alignment.Center,
                ) {
                    AngelText(
                        stringResource(name),
                        color = if (on) Color.Black else AngelTheme.colors.textPrimary,
                        size =
                            when (kind) {
                                Ink.TITLE -> 26.sp
                                Ink.HEADING -> 21.sp
                                Ink.MONO -> 15.sp
                                else -> 17.sp
                            },
                        weight =
                            when (kind) {
                                Ink.TITLE, Ink.HEADING -> FontWeight.Bold
                                Ink.SUBHEADING -> FontWeight.SemiBold
                                else -> FontWeight.Normal
                            },
                        maxLines = 1,
                        font = if (kind == Ink.MONO) FontFamily.Monospace else AngelTheme.type.text,
                    )
                }
            }
        }
        Row(
            Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp).fillMaxWidth().height(48.dp).clip(RoundedCornerShape(14.dp)).background(cell),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Letters(paper, look)
        }
        Row(
            Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp).fillMaxWidth().height(48.dp),
            Arrangement.spacedBy(2.dp),
        ) {
            for ((kind, name) in listOf(DOT to R.string.notes_dots, DASH to R.string.notes_dashes, "1. " to R.string.notes_numbers)) {
                val on = list == kind
                val says = stringResource(name)
                Box(
                    Modifier.weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (on) Honey else cell)
                        .semantics { contentDescription = says }
                        .clickable(role = Role.Button) { paper.list(kind) },
                    Alignment.Center,
                ) {
                    val color = if (on) Color.Black else AngelTheme.colors.textPrimary
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (row in 1..3) {
                            Row(Modifier.height(7.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                                Box(Modifier.width(7.dp), Alignment.Center) {
                                    when (kind) {
                                        DOT -> Box(Modifier.size(3.5.dp).clip(CircleShape).background(color))
                                        DASH -> Box(Modifier.width(6.dp).height(1.7.dp).background(color))
                                        else -> BasicText("$row", style = TextStyle(color, 7.5.sp, FontWeight.Bold, fontFamily = AngelTheme.type.text, lineHeight = 7.5.sp))
                                    }
                                }
                                Box(Modifier.width(15.dp).height(1.8.dp).clip(CircleShape).background(color))
                            }
                        }
                    }
                }
            }
        }
    }
}
