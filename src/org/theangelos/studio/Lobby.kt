/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.NumberFormat
import org.theangelos.ui.components.AngelButton
import org.theangelos.ui.components.AngelChoice
import org.theangelos.ui.components.AngelText
import org.theangelos.ui.mascot.AngelMascot
import org.theangelos.ui.material.angelPainted
import org.theangelos.ui.material.rememberAngelPaint
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.settings.AngelStyle
import org.theangelos.ui.theme.AngelPigments
import org.theangelos.ui.theme.AngelTheme

/** The Lisa UltraTheme: the critic, ready-made looks and the door to each room. */
@Composable
internal fun Lobby(model: StudioModel, onBack: () -> Unit, onEnter: (Room) -> Unit) {
    val style = AngelTheme.style
    // He follows the finger with his eyes, wherever it is on the page.
    var gaze by remember { mutableStateOf(Offset.Zero) }
    var query by rememberSaveable { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize()
            .background(AngelTheme.colors.canvas)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val portrait = Offset(size.width * 0.2f, 120.dp.toPx())
                    fun look(at: Offset) {
                        val toward = at - portrait
                        gaze =
                            Offset(
                                (toward.x / (size.width * 0.4f)).coerceIn(-1f, 1f),
                                (toward.y / (size.height * 0.4f)).coerceIn(-1f, 1f),
                            )
                    }
                    look(awaitFirstDown(false, PointerEventPass.Initial).position)
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.firstOrNull()?.let { look(it.position) }
                    } while (event.changes.any { it.pressed })
                    gaze = Offset.Zero
                }
            }
            .statusBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(bottom = 24.dp)
    ) {
        AngelChoice(
            "‹ " + stringResource(R.string.ultrathemes),
            false,
            onBack,
            Modifier.padding(start = 20.dp, top = 14.dp),
        )
        Critic(style, gaze)
        FinderField(
            query,
            { query = it },
            Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp),
        )
        if (query.isNotBlank()) {
            Findings(query, style, model::save)
            return@Column
        }
        Title(stringResource(R.string.gallery), Modifier.padding(start = 20.dp, top = 26.dp))
        GalleryRow(model, style)
        Title(stringResource(R.string.paintings), Modifier.padding(start = 20.dp, top = 26.dp))
        PaintingRow(UltraTheme.LISA)
        Title(stringResource(R.string.rooms), Modifier.padding(start = 20.dp, top = 26.dp))
        for (room in Room.entries) RoomRow(room, style, onEnter)
        Title(stringResource(R.string.exhibition), Modifier.padding(start = 20.dp, top = 26.dp))
        ExhibitionPicker()
        Title(stringResource(R.string.workbench), Modifier.padding(start = 20.dp, top = 26.dp))
        Workbench(model, style)
    }
}

@Composable
private fun Critic(style: AngelStyle, gaze: Offset) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 20.dp),
        Arrangement.spacedBy(18.dp),
        Alignment.CenterVertically,
    ) {
        // A gilded frame, painted like everything else.
        val gold = rememberAngelPaint(AngelPigments.Ochre)
        val niche = RoundedCornerShape(50, 50, 8, 8)
        Box(
            Modifier.width(128.dp).height(152.dp).angelPainted(niche, gold) { 1f }.padding(6.dp),
            contentAlignment = Alignment.Center,
        ) {
            AngelMascot(
                Modifier.fillMaxSize()
                    .clip(RoundedCornerShape(50, 50, 4, 4)),
                gaze,
            )
        }
        Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
            AngelText(
                stringResource(R.string.theme_lisa),
                size = 32.sp,
                weight = FontWeight.Bold,
                font = AngelTheme.type.display,
            )
            AngelText(
                "«" + stringResource(critique(style)) + "»",
                color = AngelTheme.colors.textSecondary,
                size = 16.sp,
            )
            AngelText(
                stringResource(R.string.mascot_name),
                color = AngelTheme.colors.textSecondary,
                size = 12.sp,
            )
        }
    }
}

@Composable
internal fun Title(text: String, modifier: Modifier = Modifier) {
    AngelText(
        text,
        modifier,
        size = 24.sp,
        weight = FontWeight.Bold,
        font = AngelTheme.type.display,
    )
}

@Composable
private fun GalleryRow(model: StudioModel, style: AngelStyle) {
    LazyRow(
        Modifier.padding(top = 12.dp),
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(model.kept.filter { UltraTheme.of(it) == UltraTheme.LISA }) { kept ->
            Canvas(
                kept,
                stringResource(R.string.work_yours),
                kept == style,
                onClick = { model.replace(kept) },
                onLongClick = { model.discard(kept) },
            )
        }
        items(UltraTheme.LISA.works) { work ->
            Canvas(
                work.style,
                stringResource(work.title),
                work.style == style,
                onClick = { model.replace(work.style) },
                onLongClick = null,
            )
        }
    }
}

/** A look, shown as a small painting made with its own colors and shapes. */
@Composable
internal fun Canvas(
    look: AngelStyle,
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    corner: Dp = 6.dp,
) {
    val discard = stringResource(R.string.gallery_discard)
    Column(
        Modifier.width(112.dp)
            .combinedClickable(
                null,
                null,
                role = Role.Button,
                onLongClickLabel = discard.takeIf { onLongClick != null },
                onLongClick = onLongClick,
                onClick = onClick,
            ),
        Arrangement.spacedBy(6.dp),
    ) {
        AngelTheme(look) {
            Miniature(
                Modifier.fillMaxWidth()
                    .height(148.dp)
                    .clip(RoundedCornerShape(corner))
                    .themeGround()
                    .padding(10.dp)
            )
        }
        AngelText(
            title,
            color =
                if (selected) AngelTheme.colors.textPrimary else AngelTheme.colors.textSecondary,
            size = 14.sp,
            weight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 2,
        )
    }
}

@Composable
private fun RoomRow(room: Room, style: AngelStyle, onEnter: (Room) -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clickable(null, null, role = Role.Button) { onEnter(room) }
            .padding(horizontal = 20.dp, vertical = 10.dp),
        Arrangement.spacedBy(16.dp),
        Alignment.CenterVertically,
    ) {
        // A dab of paint for each room; they are told apart by color before being read.
        val paint = rememberAngelPaint(room.pigment)
        Box(
            Modifier.size(46.dp)
                .angelPainted(RoundedCornerShape(50, 50, 18, 18), paint) { 1f },
            Alignment.Center,
        ) {
            RoomSign(room, Modifier.size(24.dp))
        }
        Column(Modifier.weight(1f)) {
            AngelText(
                stringResource(room.title),
                size = 19.sp,
                weight = FontWeight.Medium,
                font = AngelTheme.type.display,
            )
            val changed = room.options.count { style.isSet(it) && style[it] != it.default }
            AngelText(
                if (changed == 0) stringResource(room.summary)
                else stringResource(R.string.room_changed, changed),
                color = AngelTheme.colors.textSecondary,
                size = 14.sp,
            )
        }
    }
}

@Composable
private fun ExhibitionPicker() {
    val context = LocalContext.current
    var current by remember { mutableStateOf(Exhibition.current(context)) }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        Arrangement.spacedBy(10.dp),
    ) {
        AngelText(
            stringResource(R.string.exhibition_summary),
            color = AngelTheme.colors.textSecondary,
            size = 14.sp,
        )
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            for (exhibition in Exhibition.entries) {
                AngelChoice(
                    stringResource(exhibition.title),
                    exhibition == current,
                    {
                        Exhibition.choose(context, exhibition)
                        current = exhibition
                    },
                    Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun Workbench(model: StudioModel, style: AngelStyle) {
    val context = LocalContext.current
    val clipboard = remember(context) { context.getSystemService(ClipboardManager::class.java)!! }
    val locale = LocalConfiguration.current.locales[0]
    val count =
        remember(locale) {
            // The exact figure does not fit on any screen.
            val digits = AngelOptions.combinations.toString()
            val lead = NumberFormat.getInstance(locale).format(digits.take(2).toInt() / 10.0)
            lead to digits.length - 1
        }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        Arrangement.spacedBy(10.dp),
    ) {
        AngelButton(
            stringResource(R.string.bench_shuffle),
            { model.replace(UltraTheme.LISA.shuffle(style)) },
            Modifier.fillMaxWidth(),
        )
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            val previous = model.previous
            Tool(R.string.bench_keep, Modifier.weight(1f)) { model.keep(style) }
            if (previous != null && previous != style) {
                Tool(R.string.bench_undo, Modifier.weight(1f)) { model.replace(previous) }
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            Tool(R.string.bench_copy, Modifier.weight(1f)) {
                clipboard.setPrimaryClip(ClipData.newPlainText("The Angel OS", style.toJson()))
            }
            Tool(R.string.bench_paste, Modifier.weight(1f)) {
                val text = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)
                val look = text?.let { AngelStyle.fromJson(it.toString()) }
                if (look != null) {
                    model.replace(look)
                } else {
                    Toast.makeText(context, R.string.bench_invalid, Toast.LENGTH_SHORT).show()
                }
            }
        }
        val picker =
            rememberLauncherForActivityResult(PickVisualMedia()) { picture ->
                if (picture != null) {
                    context.startActivity(Intent(context, PlateActivity::class.java).setData(picture))
                }
            }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            Tool(R.string.bench_plate, Modifier.weight(1f)) {
                context.startActivity(Intent(context, PlateActivity::class.java))
            }
            Tool(R.string.bench_read, Modifier.weight(1f)) {
                picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
            }
        }
        AngelText(
            stringResource(R.string.bench_count, count.first, superscript(count.second)),
            Modifier.padding(top = 6.dp),
            color = AngelTheme.colors.textSecondary,
            size = 14.sp,
        )
    }
}

@Composable
private fun Tool(label: Int, modifier: Modifier, onClick: () -> Unit) {
    AngelChoice(stringResource(label), false, onClick, modifier)
}

private fun superscript(number: Int) =
    number.toString().map { "⁰¹²³⁴⁵⁶⁷⁸⁹"[it - '0'] }.joinToString("")
