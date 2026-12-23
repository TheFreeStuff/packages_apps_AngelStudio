/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.theangelos.ui.components.AngelText
import org.theangelos.ui.components.AngelTile
import org.theangelos.ui.components.AngelTileState
import org.theangelos.ui.material.angelPainted
import org.theangelos.ui.material.rememberAngelPaint
import org.theangelos.ui.settings.AngelOption
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.settings.AngelStyle
import org.theangelos.ui.settings.PartInk
import org.theangelos.ui.settings.TileShape
import org.theangelos.ui.settings.touchOf
import org.theangelos.ui.settings.withTouch
import org.theangelos.ui.shape.toShape
import org.theangelos.ui.theme.AngelTheme
import org.theangelos.ui.theme.controlPigment
import org.theangelos.ui.theme.tilePigment

/** Paints the tiles of this phone one by one. Each shows its initial, as books used to. */
@Composable
internal fun TileTouchEditor(title: String, style: AngelStyle, save: (AngelStyle) -> Unit) {
    val context = LocalContext.current
    val tiles = remember(context) { hungTiles(context) }
    if (tiles.isEmpty()) return
    var chosen by rememberSaveable { mutableStateOf(tiles.first().spec) }
    val touch = style.touchOf(chosen)

    OptionTitle(title)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        for (tile in tiles) {
            val own = style.touchOf(tile.spec)
            AngelTile(
                AngelTileState(
                    label = tile.name,
                    detail = "",
                    description = tile.name,
                    stateDescription = "",
                    active = true,
                    enabled = true,
                    toggle = false,
                    pigment = tilePigment(tile.spec),
                    onClick = { chosen = tile.spec },
                    onLongClick = null,
                    ink = own.ink,
                    form = own.form,
                    seed = tile.spec.hashCode(),
                ),
                Modifier.width(84.dp)
                    .then(
                        if (tile.spec != chosen) Modifier
                        else Modifier.border(2.dp, AngelTheme.colors.accent, AngelTheme.shapes.small)
                    )
                    .padding(6.dp),
                showLabel = true,
            ) { ink, place ->
                Box(place, contentAlignment = Alignment.Center) {
                    AngelText(
                        tile.name.take(1).uppercase(),
                        // Bigger than the icon it stands for.
                        Modifier.wrapContentSize(unbounded = true),
                        color = ink,
                        size = 24.sp,
                        weight = FontWeight.Bold,
                        maxLines = 1,
                        font = AngelTheme.type.display,
                    )
                }
            }
        }
    }
    InkDabs(touch.ink, tilePigment(chosen)) {
        save(style.withTouch(chosen, touch.copy(ink = it)))
    }
    val corners = style[AngelOptions.Corners]
    val paint = controlPigment(tilePigment(chosen), touch.ink)
    Dabs(listOf<TileShape?>(null) + TileShape.entries, perRow = 5, touch.form, { form ->
        if (form == null) stringResource(R.string.touch_same) else stringResource(labelOf(form))
    }) { form, selected ->
        // The one that follows the others is drawn as they are, but unpainted.
        Dab(
            if (form == null) AngelTheme.colors.control else paint,
            (form ?: style[AngelOptions.TileForm]).toShape(corners),
            selected,
        ) {
            save(style.withTouch(chosen, touch.copy(form = form)))
        }
    }
}

@Composable
internal fun InkEditor(
    title: String,
    option: AngelOption<PartInk>,
    own: Color,
    style: AngelStyle,
    save: (AngelStyle) -> Unit,
) {
    val selected = style[option]
    Row(verticalAlignment = Alignment.CenterVertically) {
        OptionTitle(title, Modifier.weight(1f))
        AngelText(
            stringResource(labelOf(selected)),
            size = 19.sp,
            weight = FontWeight.Bold,
            font = AngelTheme.type.display,
        )
    }
    InkDabs(selected, own) { save(style.with(option, it)) }
}

@Composable
private fun InkDabs(selected: PartInk, own: Color, onPick: (PartInk) -> Unit) {
    Dabs(PartInk.entries, perRow = 6, selected, { stringResource(labelOf(it)) }) { ink, here ->
        Dab(controlPigment(own, ink), CircleShape, here) { onPick(ink) }
    }
}

/** Rows of things to pick one from, each [perRow] wide. */
@Composable
private fun <T> Dabs(
    entries: List<T>,
    perRow: Int,
    selected: T,
    name: @Composable (T) -> String,
    dab: @Composable (T, Boolean) -> Unit,
) {
    for (row in entries.chunked(perRow)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            for (entry in row) {
                val label = name(entry)
                Box(
                    Modifier.weight(1f).height(48.dp).semantics { contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) {
                    dab(entry, entry == selected)
                }
            }
            repeat(perRow - row.size) { Box(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun Dab(color: Color, shape: Shape, selected: Boolean, onClick: () -> Unit) {
    val paint = rememberAngelPaint(color)
    Box(
        Modifier.size(48.dp).selectable(selected, null, null, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(if (selected) 48.dp else 36.dp).angelPainted(shape, paint) { 1f })
    }
}

private class HungTile(val spec: String, val name: String)

/** The tiles of the panel, in its order, as long as they can be named. */
private fun hungTiles(context: Context): List<HungTile> =
    Settings.Secure.getString(context.contentResolver, "sysui_qs_tiles")
        .orEmpty()
        .split(',')
        .filter { it.isNotBlank() }
        .ifEmpty { listOf("wifi", "bt", "flashlight", "dnd") }
        .mapNotNull { spec -> tileName(context, spec)?.let { HungTile(spec, it) } }

private fun tileName(context: Context, spec: String): String? {
    if (spec.startsWith("custom(")) {
        val service =
            ComponentName.unflattenFromString(spec.removePrefix("custom(").removeSuffix(")"))
                ?: return null
        return try {
            val info = context.packageManager.getServiceInfo(service, 0)
            info.loadLabel(context.packageManager).toString()
        } catch (e: PackageManager.NameNotFoundException) {
            null
        }
    }
    val id = tileNames[spec] ?: return spec.replace('_', ' ').replaceFirstChar(Char::uppercase)
    return context.getString(id)
}

private val tileNames =
    mapOf(
        "wifi" to R.string.tile_wifi,
        "internet" to R.string.tile_internet,
        "bt" to R.string.tile_bt,
        "cell" to R.string.tile_cell,
        "airplane" to R.string.tile_airplane,
        "hotspot" to R.string.tile_hotspot,
        "flashlight" to R.string.tile_flashlight,
        "dnd" to R.string.tile_dnd,
        "battery" to R.string.tile_battery,
        "location" to R.string.tile_location,
        "night" to R.string.tile_night,
        "dark" to R.string.tile_dark,
        "screenrecord" to R.string.tile_screenrecord,
        "rotation" to R.string.tile_rotation,
        "cast" to R.string.tile_cast,
        "alarm" to R.string.tile_alarm,
        "wallet" to R.string.tile_wallet,
        "controls" to R.string.tile_controls,
        "mictoggle" to R.string.tile_mictoggle,
        "cameratoggle" to R.string.tile_cameratoggle,
        "nfc" to R.string.tile_nfc,
        "vpn" to R.string.tile_vpn,
        "sync" to R.string.tile_sync,
        "caffeine" to R.string.tile_caffeine,
        "aod" to R.string.tile_aod,
        "heads_up" to R.string.tile_heads_up,
        "qr_code_scanner" to R.string.tile_qr_code_scanner,
    )
