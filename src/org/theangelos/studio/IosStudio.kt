/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.theangelos.ui.components.AngelSwitch
import org.theangelos.ui.components.AngelText
import org.theangelos.ui.glass.AngelBackdrop
import org.theangelos.ui.glass.angelBackdropSource
import org.theangelos.ui.glass.angelGlass
import org.theangelos.ui.glass.rememberAngelBackdrop
import org.theangelos.ui.settings.AngelOption
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.settings.AngelStyle
import org.theangelos.ui.settings.AngelTypeface
import org.theangelos.ui.settings.IconMask
import org.theangelos.ui.settings.LockInk
import org.theangelos.ui.theme.AngelTheme
import org.theangelos.ui.theme.fontFamily

/** The colors of a grouped list, which are not those of the glass. */
private val page: Color
    @Composable get() = if (AngelTheme.colors.isDark) Color.Black else Color(0xFFF2F2F7)

private val card: Color
    @Composable get() = if (AngelTheme.colors.isDark) Color(0xFF1C1C1E) else Color.White

private val line: Color
    @Composable get() = AngelTheme.colors.textPrimary.copy(alpha = 0.14f)

private val fill: Color
    @Composable get() = Color(0xFF787880).copy(alpha = if (AngelTheme.colors.isDark) 0.36f else 0.2f)

/** The iOS UltraTheme: its styles, its wallpapers and the list of its settings. */
@Composable
internal fun IosHome(model: StudioModel, onBack: () -> Unit, onEnter: (IosRoom) -> Unit) {
    val style = AngelTheme.style
    IosPage(stringResource(R.string.theme_ios), stringResource(R.string.app_name), onBack) {
        StudioPreview(Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(320.dp))
        Heading(R.string.ios_styles)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(UltraTheme.IOS.works) { work ->
                Canvas(
                    work.style,
                    stringResource(work.title),
                    work.style == style,
                    { model.replace(work.style) },
                    null,
                    22.dp,
                )
            }
            items(model.kept.filter { UltraTheme.of(it) == UltraTheme.IOS }) { kept ->
                Canvas(
                    kept,
                    stringResource(R.string.ios_yours),
                    kept == style,
                    { model.replace(kept) },
                    { model.discard(kept) },
                    22.dp,
                )
            }
        }
        Heading(R.string.ios_wallpapers)
        PaintingRow(UltraTheme.IOS)
        Spacer(Modifier.height(26.dp))
        Group {
            IosRoom.entries.forEachIndexed { index, room ->
                if (index > 0) Divider(62)
                RoomLine(room) { onEnter(room) }
            }
        }
        Spacer(Modifier.height(26.dp))
        Group {
            Action(R.string.ios_shuffle) { model.replace(UltraTheme.IOS.shuffle(style)) }
            Divider(16)
            Action(R.string.ios_keep) { model.keep(style) }
            val previous = model.previous?.takeIf { UltraTheme.of(it) == UltraTheme.IOS }
            if (previous != null && previous != style) {
                Divider(16)
                Action(R.string.ios_undo) { model.replace(previous) }
            }
        }
    }
}

/** One page of settings. */
@Composable
internal fun IosRoomScreen(room: IosRoom, model: StudioModel, onBack: () -> Unit) {
    val style = AngelTheme.style
    val base = UltraTheme.IOS.base
    if (room == IosRoom.GLASS) {
        GlassPage(model, onBack)
        return
    }
    IosPage(stringResource(room.title), stringResource(R.string.theme_ios), onBack) {
        if (room.preview) {
            StudioPreview(Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(300.dp))
            Spacer(Modifier.height(22.dp))
        }
        for (option in room.options) {
            Setting(option, style, model::save)
            Spacer(Modifier.height(22.dp))
        }
        if (room == IosRoom.STANDBY) StandBySetting()
        if (room.options.any { style[it] != base[it] }) {
            Group {
                Action(R.string.ios_reset) {
                    model.replace(room.options.fold(style) { look, it -> look.reset(it, base) })
                }
            }
        }
    }
}

/** Whether the phone shows a clock while it charges on its side. */
@Composable
private fun StandBySetting() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var on by remember { mutableStateOf(StandBy.isOn(context)) }
    val ask =
        androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
        ) {}
    val memory = remember { context.getSharedPreferences(StandBy.MEMORY, android.content.Context.MODE_PRIVATE) }
    Group {
        SwitchLine(stringResource(R.string.ios_standby), on) {
            StandBy.turn(context, it)
            on = it
            // One of its pages goes through the photos.
            if (it) ask.launch(android.Manifest.permission.READ_MEDIA_IMAGES)
        }
    }
    Note(R.string.ios_note_standby)
    if (!on) return
    Label(R.string.ios_standby_off)
    var off by
        remember { mutableStateOf(memory.getInt(StandBy.OFF, StandBy.AUTOMATIC)) }
    val answers =
        listOf(R.string.ios_standby_automatic, R.string.ios_standby_soon, R.string.ios_standby_never)
    Group {
        answers.forEachIndexed { n, answer ->
            if (n > 0) Divider(16)
            Row(
                Modifier.fillMaxWidth()
                    .clickable {
                        off = n
                        memory.edit().putInt(StandBy.OFF, n).apply()
                    }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AngelText(stringResource(answer), Modifier.weight(1f), size = 17.sp)
                if (off == n) {
                    AngelText("✓", color = Color(0xFF0A84FF), size = 18.sp, weight = FontWeight.Bold)
                }
            }
        }
    }
    Note(R.string.ios_note_standby_off)
    for ((key, name, note) in
        listOf(
            Triple(StandBy.NIGHT, R.string.ios_standby_night, R.string.ios_note_standby_night),
            Triple(StandBy.MOTION, R.string.ios_standby_motion, R.string.ios_note_standby_motion),
        )) {
        var value by remember { mutableStateOf(memory.getBoolean(key, true)) }
        Group {
            SwitchLine(stringResource(name), value) {
                value = it
                memory.edit().putBoolean(key, it).apply()
            }
        }
        Note(note)
    }
}

@Composable
private fun SwitchLine(title: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AngelText(title, Modifier.weight(1f), size = 17.sp)
        AngelSwitch(on, onChange, title)
    }
}

/** What goes over a group, and under it. */
@Composable
private fun Label(text: Int) =
    AngelText(
        stringResource(text),
        Modifier.padding(start = 32.dp, end = 32.dp, bottom = 7.dp),
        color = AngelTheme.colors.textSecondary,
        size = 15.sp,
        weight = FontWeight.SemiBold,
    )

@Composable
private fun Note(text: Int) =
    AngelText(
        stringResource(text),
        Modifier.padding(start = 32.dp, end = 32.dp, top = 8.dp, bottom = 22.dp),
        color = AngelTheme.colors.textSecondary,
        size = 13.sp,
    )

@Composable
private fun IosPage(
    title: String,
    back: String,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().background(page).statusBarsPadding()) {
        Box(Modifier.fillMaxWidth().height(57.dp).padding(horizontal = 16.dp)) {
            AngelText(
                title,
                Modifier.align(Alignment.Center).padding(horizontal = 56.dp),
                size = 17.sp,
                weight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Box(
                Modifier.align(Alignment.CenterStart)
                    .size(42.dp)
                    .shadow(if (AngelTheme.colors.isDark) 0.dp else 5.dp, CircleShape)
                    .background(card, CircleShape)
                    .semantics { contentDescription = back }
                    .clickable(role = Role.Button, onClick = onBack),
                Alignment.Center,
            ) {
                Glyph(R.drawable.ios_back, AngelTheme.colors.textPrimary, Modifier.size(22.dp))
            }
        }
        Column(
            Modifier.weight(1f)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(top = 10.dp, bottom = 30.dp)
        ) {
            content()
        }
    }
}

/** How clear the glass of the system is, over something that moves behind it. */
@Composable
private fun GlassPage(model: StudioModel, onBack: () -> Unit) {
    val style = AngelTheme.style
    val stored = style[AngelOptions.GlassTint]
    var value by remember(stored) { mutableIntStateOf(stored) }
    var touched by remember { mutableStateOf(false) }
    val title = stringResource(R.string.ios_glass)
    IosPage(title, stringResource(R.string.theme_ios), onBack) {
        GlassSample(style.with(AngelOptions.GlassTint, value), touched)
        Spacer(Modifier.height(24.dp))
        Row(
            Modifier.padding(horizontal = 16.dp)
                .fillMaxWidth()
                .height(56.dp)
                .background(card, CircleShape)
                .padding(horizontal = 18.dp),
            Arrangement.spacedBy(12.dp),
            Alignment.CenterVertically,
        ) {
            Sheets(filled = false)
            Box(Modifier.weight(1f)) {
                Slide(value / 100f, title, {
                    touched = true
                    val next = Math.round(it * 100)
                    value = listOf(0, 50, 100).firstOrNull { stop -> kotlin.math.abs(stop - next) < 4 } ?: next
                }) {
                    model.save(style.with(AngelOptions.GlassTint, value))
                }
            }
            Sheets(filled = true)
        }
        AngelText(
            stringResource(R.string.ios_note_glass_tint),
            Modifier.padding(start = 32.dp, end = 32.dp, top = 10.dp),
            color = AngelTheme.colors.textSecondary,
            size = 13.sp,
        )
    }
}

/** Two sheets one over the other, that let see through or not. */
@Composable
private fun Sheets(filled: Boolean) {
    val ink = AngelTheme.colors.textPrimary
    val ground = card
    androidx.compose.foundation.Canvas(Modifier.size(24.dp, 18.dp)) {
        val sheet = androidx.compose.ui.geometry.Size(size.width * 0.72f, size.height * 0.66f)
        val round = androidx.compose.ui.geometry.CornerRadius(3.5.dp.toPx())
        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx())
        val second = androidx.compose.ui.geometry.Offset(size.width - sheet.width, size.height - sheet.height)
        drawRoundRect(ink, size = sheet, cornerRadius = round, style = stroke)
        if (filled) {
            drawRoundRect(ground, second - androidx.compose.ui.geometry.Offset(3f, 3f), sheet, round)
            drawRoundRect(ink, second, sheet, round)
        } else {
            drawRoundRect(ink, second, sheet, round, style = stroke)
        }
    }
}

/** A page under a bar of glass. As soon as the glass is changed it goes up, for words to be under it. */
@Composable
private fun GlassSample(style: AngelStyle, touched: Boolean) {
    val at by animateFloatAsState(if (touched) 1f else 0f, spring(1f, 21f, 0.0005f), label = "page")
    val backdrop = rememberAngelBackdrop()
    val dark = AngelTheme.colors.isDark
    val paper = if (dark) Color(0xFF1C1C1E) else Color(0xFFDFDDD8)
    Box(
        Modifier.padding(horizontal = 16.dp)
            .fillMaxWidth()
            .height(359.dp)
            .clip(RoundedCornerShape(26.dp))
    ) {
        Column(
            Modifier.fillMaxSize()
                .angelBackdropSource(backdrop)
                .background(paper)
                .wrapContentHeight(Alignment.Top, unbounded = true)
                .graphicsLayer { translationY = -at * 105.dp.toPx() }
        ) {
            Landscape(0xFF7FB6E8, 0xFFCFE4F5, 0xFF3E6B4A, 320)
            AngelText(
                stringResource(R.string.ios_sample_title),
                Modifier.padding(start = 14.dp, end = 14.dp, top = 22.dp, bottom = 3.dp),
                size = 24.sp,
                weight = FontWeight.Bold,
                maxLines = 1,
            )
            AngelText(
                stringResource(R.string.ios_sample_place),
                Modifier.padding(start = 14.dp, end = 14.dp, bottom = 9.dp),
                color = AngelTheme.colors.textSecondary,
                size = 22.sp,
                maxLines = 1,
            )
            AngelText(
                stringResource(R.string.ios_sample_text),
                Modifier.padding(start = 14.dp, end = 14.dp, bottom = 60.dp),
                size = 15.5.sp,
                weight = FontWeight.Medium,
            )
        }
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(18.dp),
            Arrangement.spacedBy(9.dp),
        ) {
            Box(Modifier.size(43.dp).sampleGlass(backdrop, style), Alignment.Center) {
                val ink = AngelTheme.colors.textPrimary
                androidx.compose.foundation.Canvas(Modifier.size(20.dp, 14.dp)) {
                    for (n in 0..2) {
                        val inset = n * 3.2.dp.toPx()
                        val y = size.height * n / 2
                        drawLine(
                            ink,
                            androidx.compose.ui.geometry.Offset(inset, y),
                            androidx.compose.ui.geometry.Offset(size.width - inset, y),
                            2.dp.toPx(),
                            androidx.compose.ui.graphics.StrokeCap.Round,
                        )
                    }
                }
            }
            Row(
                Modifier.weight(1f).height(43.dp).sampleGlass(backdrop, style).padding(horizontal = 16.dp),
                Arrangement.spacedBy(8.dp),
                Alignment.CenterVertically,
            ) {
                val ink = AngelTheme.colors.textPrimary
                androidx.compose.foundation.Canvas(Modifier.size(17.dp)) {
                    val pen = 2.dp.toPx()
                    val r = size.width * 0.36f
                    drawCircle(ink, r, androidx.compose.ui.geometry.Offset(r + pen / 2, r + pen / 2), style = androidx.compose.ui.graphics.drawscope.Stroke(pen))
                    val from = r * 1.75f + pen / 2
                    drawLine(ink, androidx.compose.ui.geometry.Offset(from, from), androidx.compose.ui.geometry.Offset(size.width - pen / 2, size.height - pen / 2), pen, androidx.compose.ui.graphics.StrokeCap.Round)
                }
                AngelText(stringResource(R.string.ios_sample_search), size = 17.sp)
            }
        }
    }
}

@Composable
private fun Modifier.sampleGlass(backdrop: AngelBackdrop, style: AngelStyle): Modifier {
    val clear = if (AngelTheme.colors.isDark) Color(0x24FFFFFF) else Color(0x2EFFFFFF)
    val tinted = if (AngelTheme.colors.isDark) Color(0xD9303238) else Color(0xE0F6F7FA)
    return angelGlass(backdrop, 23.dp, blurRadius = 16.dp, tint = lerp(clear, tinted, style[AngelOptions.GlassTint] / 100f))
}

/** Hills under the sky, as nobody else's photograph can come with the system. */
@Composable
private fun Landscape(high: Long, low: Long, ground: Long, tall: Int) {
    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(tall.dp)) {
        drawRect(Brush.verticalGradient(listOf(Color(high), Color(low))))
        drawCircle(Color.White.copy(alpha = 0.85f), 24.dp.toPx(), androidx.compose.ui.geometry.Offset(size.width * 0.74f, size.height * 0.26f))
        for (n in 0..2) {
            val top = size.height * (0.52f + n * 0.15f)
            val hill =
                androidx.compose.ui.graphics.Path().apply {
                    moveTo(0f, top + size.height * (0.10f - n * 0.05f))
                    cubicTo(
                        size.width * 0.3f, top - size.height * (0.16f - n * 0.08f),
                        size.width * 0.62f, top + size.height * 0.16f,
                        size.width, top - size.height * 0.05f * n,
                    )
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
            drawPath(hill, lerp(Color(low), Color(ground), 0.45f + n * 0.27f))
        }
    }
}

@Composable
private fun Heading(@StringRes text: Int) {
    AngelText(
        stringResource(text),
        Modifier.padding(start = 20.dp, top = 26.dp, bottom = 10.dp),
        size = 22.sp,
        weight = FontWeight.Bold,
    )
}

@Composable
private fun Group(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(card),
        content = content,
    )
}

@Composable
private fun Divider(inset: Int) {
    Box(Modifier.fillMaxWidth().padding(start = inset.dp).height(0.6.dp).background(line))
}

@Composable
private fun Glyph(@DrawableRes glyph: Int, tint: Color, modifier: Modifier) {
    Image(painterResource(glyph), null, modifier, colorFilter = ColorFilter.tint(tint))
}

@Composable
private fun RoomLine(room: IosRoom, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        Arrangement.spacedBy(14.dp),
        Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(32.dp).background(room.color, RoundedCornerShape(9.dp)),
            Alignment.Center,
        ) {
            Glyph(room.glyph, Color.White, Modifier.size(21.dp))
        }
        Column(Modifier.weight(1f)) {
            AngelText(stringResource(room.title), size = 17.sp)
            AngelText(
                stringResource(room.summary),
                color = AngelTheme.colors.textSecondary,
                size = 13.sp,
            )
        }
        Glyph(R.drawable.ios_chevron, AngelTheme.colors.textSecondary, Modifier.size(20.dp))
    }
}

@Composable
private fun Action(@StringRes label: Int, onClick: () -> Unit) {
    AngelText(
        stringResource(label),
        Modifier.fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        color = AngelTheme.colors.accent,
        size = 17.sp,
    )
}

/** An option in a card, with what there is to know about it underneath. */
@Composable
private fun Setting(option: AngelOption<*>, style: AngelStyle, save: (AngelStyle) -> Unit) {
    val title = stringResource(iosTitleOf(option))
    Group {
        when (option) {
            is AngelOption.Toggle ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AngelText(title, Modifier.weight(1f), size = 17.sp)
                    AngelSwitch(style[option], { save(style.with(option, it)) }, title)
                }
            is AngelOption.Range -> {
                if (option == AngelOptions.Hue) Swatches(style, save)
                RangeLine(title, option, style, save)
            }
            is AngelOption.Choice<*> -> ChoiceLines(title, option, style, save)
            // Not offered by any page of this theme.
            is AngelOption.Book,
            is AngelOption.Order<*> -> {}
        }
    }
    iosNoteOf(option)?.let {
        AngelText(
            stringResource(it),
            Modifier.padding(start = 32.dp, end = 32.dp, top = 8.dp),
            color = AngelTheme.colors.textSecondary,
            size = 13.sp,
        )
    }
}

@Composable
private fun RangeLine(
    title: String,
    option: AngelOption.Range,
    style: AngelStyle,
    save: (AngelStyle) -> Unit,
) {
    val stored = style[option]
    var value by remember(stored) { mutableIntStateOf(stored) }
    val first = option.range.first
    val span = (option.range.last - first).toFloat()
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row {
            AngelText(title, Modifier.weight(1f), size = 17.sp)
            AngelText("$value", color = AngelTheme.colors.textSecondary, size = 17.sp)
        }
        Slide(
            (value - first) / span,
            title,
            { value = option.snap(first + Math.round(it * span)) },
        ) {
            save(style.with(option, value))
        }
    }
}

/** A thin line with a wide thumb of glass, which grows while it is held. */
@Composable
private fun Slide(
    value: Float,
    description: String,
    onChange: (Float) -> Unit,
    onDone: () -> Unit,
) {
    val change by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    BoxWithConstraints(
        Modifier.fillMaxWidth()
            .height(44.dp)
            .semantics {
                contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f)
                setProgress {
                    change(it.coerceIn(0f, 1f))
                    done()
                    true
                }
            }
            .pointerInput(Unit) {
                val half = 19.dp.toPx()
                fun at(x: Float) = ((x - half) / (size.width - 2 * half)).coerceIn(0f, 1f)
                detectTapGestures {
                    change(at(it.x))
                    done()
                }
            }
            .pointerInput(Unit) {
                val half = 19.dp.toPx()
                fun at(x: Float) = ((x - half) / (size.width - 2 * half)).coerceIn(0f, 1f)
                detectHorizontalDragGestures(onDragEnd = { done() }, onDragCancel = { done() }) {
                    pointer,
                    _ ->
                    pointer.consume()
                    change(at(pointer.position.x))
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val place = (maxWidth - 38.dp) * value.coerceIn(0f, 1f)
        Box(Modifier.fillMaxWidth().height(6.dp).background(fill, CircleShape))
        Box(Modifier.width(place + 19.dp).height(6.dp).background(AngelTheme.colors.accent, CircleShape))
        Box(
            Modifier.offset(x = place)
                .size(38.dp, 24.dp)
                .shadow(3.dp, CircleShape)
                .background(Color.White, CircleShape)
        )
    }
}

private class Swatch(@StringRes val name: Int, val hue: Int)

private val swatches =
    listOf(
        Swatch(R.string.ios_color_blue, 211),
        Swatch(R.string.ios_color_purple, 280),
        Swatch(R.string.ios_color_pink, 338),
        Swatch(R.string.ios_color_red, 3),
        Swatch(R.string.ios_color_orange, 32),
        Swatch(R.string.ios_color_yellow, 48),
        Swatch(R.string.ios_color_green, 135),
        Swatch(R.string.ios_color_teal, 188),
    )

@Composable
private fun Swatches(style: AngelStyle, save: (AngelStyle) -> Unit) {
    val hue = style[AngelOptions.Hue]
    Row(
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 14.dp),
        Arrangement.SpaceBetween,
    ) {
        for (swatch in swatches) {
            val name = stringResource(swatch.name)
            val chosen = swatch.hue == hue
            val ring = if (chosen) AngelTheme.colors.textPrimary else Color.Transparent
            Box(
                Modifier.size(38.dp)
                    .border(2.dp, ring, CircleShape)
                    .selectable(chosen, null, null, role = Role.RadioButton) {
                        save(style.with(AngelOptions.Hue, swatch.hue))
                    }
                    .semantics { contentDescription = name }
                    .padding(5.dp)
                    .background(
                        Color.hsl(
                            swatch.hue.toFloat(),
                            style[AngelOptions.Saturation] / 100f,
                            0.5f,
                        ),
                        CircleShape,
                    )
            )
        }
    }
}

/** Of all the fonts, inks and shapes there are, the ones that belong here. */
private val offered: Map<AngelOption<*>, Set<Enum<*>>> = run {
    val fonts = setOf<Enum<*>>(AngelTypeface.INTER, AngelTypeface.OUTFIT, AngelTypeface.SYSTEM)
    mapOf(
        AngelOptions.SystemFont to fonts,
        AngelOptions.DisplayFont to fonts,
        AngelOptions.TextFont to fonts,
        AngelOptions.LockFont to fonts,
        AngelOptions.LockColor to setOf(LockInk.WHITE, LockInk.ACCENT, LockInk.WALLPAPER),
        AngelOptions.Icons to setOf(IconMask.SQUIRCLE, IconMask.CIRCLE, IconMask.SYSTEM),
    )
}

@Composable
private fun <E : Enum<E>> ChoiceLines(
    title: String,
    option: AngelOption.Choice<E>,
    style: AngelStyle,
    save: (AngelStyle) -> Unit,
) {
    val entries = option.entries.filter { offered[option]?.contains(it) ?: true }
    AngelText(
        title,
        Modifier.padding(start = 16.dp, end = 16.dp, top = 13.dp, bottom = 10.dp),
        size = 17.sp,
    )
    val current = style[option]
    if (entries.size <= 3) {
        Segments(entries, current, { labelFont(it) }) { save(style.with(option, it)) }
        return
    }
    for (entry in entries) {
        Divider(16)
        Row(
            Modifier.fillMaxWidth()
                .selectable(entry == current, role = Role.RadioButton) {
                    save(style.with(option, entry))
                }
                .heightIn(min = 48.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AngelText(stringResource(labelOf(entry)), Modifier.weight(1f), size = 17.sp)
            if (entry == current) {
                Glyph(R.drawable.ios_check, AngelTheme.colors.accent, Modifier.size(22.dp))
            }
        }
    }
}

@Composable
private fun labelFont(entry: Enum<*>) =
    (entry as? AngelTypeface)?.let(::fontFamily) ?: AngelTheme.type.text

/** The thumb slides from one name to the other. */
@Composable
private fun <E : Enum<E>> Segments(
    entries: List<E>,
    current: E,
    font: @Composable (E) -> androidx.compose.ui.text.font.FontFamily,
    onPick: (E) -> Unit,
) {
    val index = entries.indexOf(current)
    val place by animateFloatAsState(index.toFloat(), spring(0.8f, 500f), label = "segment")
    BoxWithConstraints(
        Modifier.fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
            .height(38.dp)
            .background(fill, CircleShape)
            .padding(3.dp)
    ) {
        val width = maxWidth / entries.size
        if (index >= 0) {
            Box(
                Modifier.offset(x = width * place)
                    .width(width)
                    .fillMaxHeight()
                    .background(
                        if (AngelTheme.colors.isDark) Color(0xFF636366) else Color.White,
                        CircleShape,
                    )
            )
        }
        Row(Modifier.fillMaxSize()) {
            for (entry in entries) {
                Box(
                    Modifier.weight(1f)
                        .fillMaxHeight()
                        .selectable(entry == current, null, null, role = Role.RadioButton) {
                            onPick(entry)
                        },
                    Alignment.Center,
                ) {
                    AngelText(
                        stringResource(labelOf(entry)),
                        size = 14.sp,
                        weight = if (entry == current) FontWeight.SemiBold else FontWeight.Normal,
                        align = TextAlign.Center,
                        maxLines = 1,
                        font = font(entry),
                    )
                }
            }
        }
    }
}
