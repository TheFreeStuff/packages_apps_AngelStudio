/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.theangelos.ui.components.AngelBarSlider
import org.theangelos.ui.components.AngelChoice
import org.theangelos.ui.components.AngelSwitch
import org.theangelos.ui.components.AngelText
import org.theangelos.ui.material.angelPainted
import org.theangelos.ui.material.rememberAngelPaint
import org.theangelos.ui.settings.AngelOption
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.settings.AngelStyle
import org.theangelos.ui.settings.AngelTypeface
import org.theangelos.ui.settings.Ground
import org.theangelos.ui.settings.Pigment
import org.theangelos.ui.settings.TilePalette
import org.theangelos.ui.theme.AngelPigments
import org.theangelos.ui.theme.AngelTheme
import org.theangelos.ui.theme.accentColor
import org.theangelos.ui.theme.fontFamily

/** Values that belong to the other UltraTheme. */
private val IosOnly = setOf<Enum<*>>(Ground.CRYSTAL, TilePalette.SIGNAL)

/** The options of one room under a preview that stays in place to show the effect of each. */
@Composable
internal fun RoomScreen(room: Room, model: StudioModel, onBack: () -> Unit) {
    val style = AngelTheme.style
    Column(
        Modifier.fillMaxSize()
            .background(AngelTheme.colors.canvas)
            .statusBarsPadding()
            .padding(horizontal = 20.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 14.dp),
            Arrangement.spacedBy(10.dp),
            Alignment.CenterVertically,
        ) {
            Title(stringResource(room.title), Modifier.weight(1f))
            AngelChoice(
                stringResource(R.string.room_shuffle),
                false,
                { model.replace(UltraTheme.LISA.shuffle(style, room.options)) },
            )
            AngelChoice(stringResource(R.string.room_back), false, onBack)
        }
        if (room.preview) StudioPreview(Modifier.fillMaxWidth().height(300.dp))
        Column(
            Modifier.weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = 18.dp, bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(26.dp),
        ) {
            for (option in room.options) {
                // Mixing a color only makes sense once the palette is set to do so.
                val mixing = option == AngelOptions.Hue || option == AngelOptions.Saturation
                if (mixing && style[AngelOptions.Accent] != Pigment.CUSTOM) continue
                OptionEditor(option, style, model::save)
            }
            if (room.options.any { style.isSet(it) }) {
                AngelChoice(
                    stringResource(R.string.room_reset),
                    false,
                    { model.replace(room.options.fold(style) { look, it -> look.reset(it) }) },
                    Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
internal fun OptionEditor(option: AngelOption<*>, style: AngelStyle, save: (AngelStyle) -> Unit) {
    val title = stringResource(titleOf(option))
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        when (option) {
            is AngelOption.Toggle ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OptionTitle(title, Modifier.weight(1f))
                    AngelSwitch(style[option], { save(style.with(option, it)) }, title)
                }
            is AngelOption.Range -> RangeEditor(title, option, style, save)
            is AngelOption.Choice<*> ->
                when (option) {
                    AngelOptions.Accent -> PigmentEditor(title, style, save)
                    AngelOptions.InkBrightness ->
                        InkEditor(title, AngelOptions.InkBrightness, AngelPigments.Naples, style, save)
                    AngelOptions.InkVolume ->
                        InkEditor(title, AngelOptions.InkVolume, AngelPigments.Sanguine, style, save)
                    else -> ChoiceEditor(title, option, style, save)
                }
            is AngelOption.Book -> TileTouchEditor(title, style, save)
            is AngelOption.Order<*> -> OrderEditor(title, option, style, save)
        }
        noteOf(option)?.let {
            AngelText(stringResource(it), color = AngelTheme.colors.textSecondary, size = 14.sp)
        }
    }
}

@Composable
internal fun OptionTitle(text: String, modifier: Modifier = Modifier) {
    AngelText(text, modifier, size = 17.sp, weight = FontWeight.Medium)
}

@Composable
private fun RangeEditor(
    title: String,
    option: AngelOption.Range,
    style: AngelStyle,
    save: (AngelStyle) -> Unit,
) {
    val stored = style[option]
    // Follow the finger locally and store once, instead of writing settings on every frame.
    var value by remember(stored) { mutableIntStateOf(stored) }
    val first = option.range.first
    val span = option.range.last - first
    Row(verticalAlignment = Alignment.CenterVertically) {
        OptionTitle(title, Modifier.weight(1f))
        AngelText(
            "$value",
            size = 22.sp,
            weight = FontWeight.Bold,
            font = AngelTheme.type.display,
        )
    }
    AngelBarSlider(
        value = (value - first) / span.toFloat(),
        onValueChange = { value = option.snap(first + Math.round(it * span)) },
        description = title,
        onValueChangeFinished = { save(style.with(option, value)) },
    )
}

/** Dabs of the actual paint, instead of names to imagine. */
@Composable
private fun PigmentEditor(title: String, style: AngelStyle, save: (AngelStyle) -> Unit) {
    val context = LocalContext.current
    val dark = AngelTheme.colors.isDark
    val selected = style[AngelOptions.Accent]
    Row(verticalAlignment = Alignment.CenterVertically) {
        OptionTitle(title, Modifier.weight(1f))
        AngelText(
            stringResource(labelOf(selected)),
            size = 19.sp,
            weight = FontWeight.Bold,
            font = AngelTheme.type.display,
        )
    }
    for (row in Pigment.entries.chunked(6)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            for (pigment in row) {
                val color = style.with(AngelOptions.Accent, pigment).accentColor(context, dark)
                val name = stringResource(labelOf(pigment))
                Box(
                    Modifier.weight(1f)
                        .height(48.dp)
                        .selectable(pigment == selected, null, null, role = Role.RadioButton) {
                            save(style.with(AngelOptions.Accent, pigment))
                        }
                        .semantics { contentDescription = name },
                    contentAlignment = Alignment.Center,
                ) {
                    val paint = rememberAngelPaint(color)
                    Box(
                        Modifier.size(if (pigment == selected) 48.dp else 38.dp)
                            .angelPainted(CircleShape, paint) { 1f }
                    )
                }
            }
            repeat(6 - row.size) { Box(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun <E : Enum<E>> ChoiceEditor(
    title: String,
    option: AngelOption.Choice<E>,
    style: AngelStyle,
    save: (AngelStyle) -> Unit,
) {
    OptionTitle(title)
    val offered = option.entries.filter { it !in IosOnly }
    val perRow = if (offered.size == 2 || offered.size == 4) 2 else 3
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in offered.chunked(perRow)) {
            // As tall as the longest name, which may need two lines.
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), Arrangement.spacedBy(8.dp)) {
                for (entry in row) {
                    AngelChoice(
                        stringResource(labelOf(entry)),
                        entry == style[option],
                        { save(style.with(option, entry)) },
                        Modifier.weight(1f).fillMaxHeight(),
                        // Fonts introduce themselves.
                        font = (entry as? AngelTypeface)?.let(::fontFamily) ?: AngelTheme.type.text,
                    )
                }
                repeat(perRow - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun <E : Enum<E>> OrderEditor(
    title: String,
    option: AngelOption.Order<E>,
    style: AngelStyle,
    save: (AngelStyle) -> Unit,
) {
    OptionTitle(title)
    val order = style[option]
    order.forEachIndexed { index, entry ->
        Row(
            Modifier.fillMaxWidth().height(48.dp),
            Arrangement.spacedBy(12.dp),
            Alignment.CenterVertically,
        ) {
            AngelText(
                "${index + 1}",
                size = 22.sp,
                weight = FontWeight.Bold,
                font = AngelTheme.type.display,
                color = AngelTheme.colors.textSecondary,
            )
            AngelText(stringResource(labelOf(entry)), Modifier.weight(1f), size = 16.sp)
            if (index > 0) {
                AngelChoice(
                    stringResource(R.string.move_up),
                    false,
                    {
                        val next = order.toMutableList()
                        next.add(index - 1, next.removeAt(index))
                        save(style.with(option, next))
                    },
                )
            }
        }
    }
}
