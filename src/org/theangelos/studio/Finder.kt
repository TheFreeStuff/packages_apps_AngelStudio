/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.content.res.Resources
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.Normalizer
import org.theangelos.ui.components.AngelText
import org.theangelos.ui.glass.angelSurface
import org.theangelos.ui.settings.AngelOption
import org.theangelos.ui.settings.AngelStyle
import org.theangelos.ui.shape.AngelCapsule
import org.theangelos.ui.theme.AngelTheme

/** Where the user writes what they want to change. */
@Composable
internal fun FinderField(query: String, onQueryChange: (String) -> Unit, modifier: Modifier) {
    val colors = AngelTheme.colors
    val hint = stringResource(R.string.finder_hint)
    val focus = LocalFocusManager.current
    BackHandler(query.isNotEmpty()) {
        onQueryChange("")
        focus.clearFocus()
    }
    BasicTextField(
        query,
        onQueryChange,
        modifier.fillMaxWidth().semantics { contentDescription = hint },
        textStyle =
            TextStyle(
                color = colors.textPrimary,
                fontSize = 16.sp,
                fontFamily = AngelTheme.type.text,
            ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        singleLine = true,
        cursorBrush = SolidColor(colors.accent),
        decorationBox = { field ->
            Row(
                Modifier.angelSurface(AngelCapsule, colors.glass)
                    .heightIn(min = 52.dp)
                    .padding(horizontal = 22.dp),
                Arrangement.spacedBy(12.dp),
                Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) AngelText(hint, color = colors.textSecondary, size = 16.sp)
                    field()
                }
                if (query.isNotEmpty()) {
                    AngelText(
                        stringResource(R.string.finder_clear),
                        Modifier.clickable(null, null, role = Role.Button) { onQueryChange("") }
                            .padding(vertical = 12.dp),
                        color = colors.textSecondary,
                    )
                }
            }
        },
    )
}

/** The options that have to do with [query], ready to be changed on the spot. */
@Composable
internal fun Findings(query: String, style: AngelStyle, save: (AngelStyle) -> Unit) {
    val resources = LocalContext.current.resources
    val locales = LocalConfiguration.current.locales
    val index = remember(locales) { Room.entries.flatMap { room -> entriesOf(room, resources) } }
    val found = remember(index, query) { index.search(query) }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp),
        Arrangement.spacedBy(26.dp),
    ) {
        if (found.isEmpty()) {
            AngelText(
                stringResource(R.string.finder_nothing),
                color = AngelTheme.colors.textSecondary,
                size = 16.sp,
            )
        }
        for (entry in found) {
            key(entry.option.key) {
                Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
                    AngelText(
                        stringResource(entry.room.title),
                        color = AngelTheme.colors.textSecondary,
                        size = 13.sp,
                    )
                    OptionEditor(entry.option, style, save)
                }
            }
        }
    }
}

private class Entry(
    val room: Room,
    val option: AngelOption<*>,
    val title: String,
    val everything: String,
)

private fun entriesOf(room: Room, resources: Resources): List<Entry> =
    room.options.map { option ->
        val title = resources.getString(titleOf(option)).plain()
        val names = mutableListOf(resources.getString(room.title))
        noteOf(option)?.let { names += resources.getString(it) }
        (option as? AngelOption.Choice<*>)?.entries?.forEach {
            names += resources.getString(labelOf(it))
        }
        Entry(room, option, title, title + ' ' + names.joinToString(" ").plain())
    }

/** Every word has to appear. Those named that way go first. */
private fun List<Entry>.search(query: String): List<Entry> {
    val words = query.plain().split(' ').filter { it.isNotEmpty() }
    if (words.isEmpty()) return emptyList()
    return filter { entry -> words.all { it in entry.everything } }
        .sortedByDescending { entry -> words.count { it in entry.title } }
        .take(12)
}

private val marks = Regex("\\p{M}+")

/** Without capitals or accents, which nobody writes in a search. */
private fun String.plain() =
    Normalizer.normalize(this, Normalizer.Form.NFD).replace(marks, "").lowercase()
