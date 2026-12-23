/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.android.internal.R as PlatformR
import org.theangelos.ui.components.AngelIcon
import org.theangelos.ui.components.AngelPillar
import org.theangelos.ui.components.AngelPlaque
import org.theangelos.ui.components.AngelTile
import org.theangelos.ui.components.AngelTileState
import org.theangelos.ui.material.angelPainted
import org.theangelos.ui.material.rememberAngelPaint
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.settings.ConnectionLayout
import org.theangelos.ui.settings.SliderLayout
import org.theangelos.ui.settings.SliderShape
import org.theangelos.ui.settings.TilePalette
import org.theangelos.ui.shape.toShape
import org.theangelos.ui.theme.AngelPigments
import org.theangelos.ui.theme.AngelTheme

/** A working control centre over a painting, with the blur and the veil the shade will have. */
@Composable
internal fun StudioPreview(modifier: Modifier = Modifier) {
    val style = AngelTheme.style
    val gap = Arrangement.spacedBy(style[AngelOptions.ControlGap].dp)
    val columns = style[AngelOptions.TileColumns]
    val mirrored = style[AngelOptions.ControlMirrored]
    val veil = AngelTheme.colors.canvas.copy(alpha = style[AngelOptions.Veil] / 100f)

    Box(modifier.clip(RoundedCornerShape(10.dp))) {
        Image(
            painterResource(org.theangelos.ui.R.drawable.angel_mascot),
            contentDescription = null,
            Modifier.fillMaxSize()
                .drawWithContent {
                    drawContent()
                    drawRect(veil)
                }
                // The shade blurs 34 dp of a whole screen; this is about a third of one.
                .blur((12 * style[AngelOptions.Blur] / 100f).dp),
            contentScale = ContentScale.Crop,
        )
        Column(Modifier.fillMaxSize().padding(14.dp), gap) {
            Row(Modifier.fillMaxWidth().height(132.dp), gap) {
                if (mirrored) Sliders(gap)
                if (style[AngelOptions.Connections] == ConnectionLayout.PLAQUES) {
                    Column(Modifier.weight(1.22f).fillMaxHeight(), gap) {
                        for (index in 0..1) {
                            val slot = Modifier.fillMaxWidth().weight(1f)
                            AngelPlaque(previewState(index), slot, previewIcon(index))
                        }
                    }
                } else {
                    Column(Modifier.weight(1.22f).fillMaxHeight(), Arrangement.SpaceEvenly) {
                        for (row in 0..1) {
                            Row(Modifier.fillMaxWidth()) {
                                for (column in 0..1) {
                                    val index = row * 2 + column
                                    AngelTile(
                                        previewState(index),
                                        Modifier.weight(1f).padding(horizontal = 6.dp),
                                        showLabel = false,
                                        icon = previewIcon(index),
                                    )
                                }
                            }
                        }
                    }
                }
                if (!mirrored) Sliders(gap)
            }
            Row(Modifier.fillMaxWidth(), gap) {
                for (index in 2 until columns + 2) {
                    AngelTile(previewState(index), Modifier.weight(1f), icon = previewIcon(index))
                }
            }
        }
    }
}

@Composable
private fun RowScope.Sliders(gap: Arrangement.HorizontalOrVertical) {
    var light by remember { mutableFloatStateOf(0.7f) }
    var sound by remember { mutableFloatStateOf(0.4f) }
    val style = AngelTheme.style
    val colorful = style[AngelOptions.TileColors] == TilePalette.COLORFUL
    val shape = sliderShape()
    Row(Modifier.weight(1f).fillMaxHeight(), gap) {
        val slot = Modifier.weight(1f).fillMaxHeight()
        AngelPillar(
            light,
            { light = it },
            {},
            {},
            stringResource(R.string.preview_light),
            shape,
            slot,
            if (colorful) AngelPigments.Naples else AngelTheme.colors.accent,
        ) {}
        if (style[AngelOptions.ControlVolume]) {
            AngelPillar(
                sound,
                { sound = it },
                {},
                {},
                stringResource(R.string.preview_sound),
                shape,
                slot,
                if (colorful) AngelPigments.Sanguine else AngelTheme.colors.accent,
            ) {}
        }
    }
}

@Composable
private fun sliderShape(): Shape {
    val block = AngelTheme.shapes.smallRadius
    return when (AngelTheme.style[AngelOptions.SliderForm]) {
        SliderShape.ARCH -> RoundedCornerShape(200.dp, 200.dp, block, block)
        SliderShape.CAPSULE -> RoundedCornerShape(50)
        SliderShape.BLOCK -> RoundedCornerShape(block)
    }
}

private val names =
    listOf(
        R.string.preview_wifi,
        R.string.preview_bluetooth,
        R.string.preview_data,
        R.string.preview_torch,
        R.string.preview_quiet,
        R.string.preview_rotation,
        R.string.preview_night,
        R.string.preview_plane,
    )

@Composable
private fun previewState(index: Int): AngelTileState {
    var on by remember { mutableStateOf(index % 3 != 2) }
    val label = stringResource(names[index % names.size])
    val state = stringResource(if (on) R.string.state_on else R.string.state_off)
    return AngelTileState(
        label = label,
        detail = if (index == 0 && on) stringResource(R.string.preview_network) else "",
        description = label,
        stateDescription = state,
        active = on,
        enabled = true,
        toggle = true,
        pigment = AngelPigments.pick(index),
        onClick = { on = !on },
        onLongClick = null,
    )
}

private val icons =
    listOf(
        PlatformR.drawable.ic_wifi_signal_4,
        PlatformR.drawable.ic_qs_bluetooth,
        R.drawable.ic_preview_data,
        PlatformR.drawable.ic_qs_flashlight,
        PlatformR.drawable.ic_qs_dnd,
        PlatformR.drawable.ic_qs_auto_rotate,
        PlatformR.drawable.ic_qs_night_display_on,
        PlatformR.drawable.ic_qs_airplane,
    )

private fun previewIcon(index: Int): AngelIcon = { tint, modifier ->
    Image(
        painterResource(icons[index % icons.size]),
        contentDescription = null,
        modifier,
        colorFilter = ColorFilter.tint(tint),
    )
}

/** The proportions of a look, without anything to read or touch. For the gallery. */
@Composable
internal fun Miniature(modifier: Modifier = Modifier) {
    val style = AngelTheme.style
    val colorful = style[AngelOptions.TileColors] == TilePalette.COLORFUL
    val gap = Arrangement.spacedBy(5.dp)
    val accent = AngelTheme.colors.accent
    fun color(index: Int): Color = if (colorful) AngelPigments.pick(index) else accent
    val tile = style[AngelOptions.TileForm].toShape(style[AngelOptions.Corners])

    Column(modifier, gap) {
        if (style[AngelOptions.ControlSliders] == SliderLayout.PILLARS) {
            Row(Modifier.fillMaxWidth().weight(1f), gap) {
                Column(Modifier.weight(1.3f).fillMaxHeight(), gap) {
                    Dab(color(0), RoundedCornerShape(7.dp), Modifier.fillMaxWidth().weight(1f))
                    Dab(color(3), RoundedCornerShape(7.dp), Modifier.fillMaxWidth().weight(1f))
                }
                Dab(color(4), sliderShape(), Modifier.weight(0.6f).fillMaxHeight())
                Dab(color(2), sliderShape(), Modifier.weight(0.6f).fillMaxHeight())
            }
        } else {
            Dab(color(0), RoundedCornerShape(7.dp), Modifier.fillMaxWidth().weight(1f))
            Dab(color(4), sliderShape(), Modifier.fillMaxWidth().weight(0.7f))
            Dab(color(2), sliderShape(), Modifier.fillMaxWidth().weight(0.7f))
        }
        for (row in 0..1) {
            Row(Modifier.fillMaxWidth().weight(0.55f), gap) {
                for (column in 0..2) {
                    val index = row * 3 + column
                    Dab(
                        color(index + 1),
                        tile,
                        Modifier.weight(1f).fillMaxHeight(),
                        on = index % 4 != 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun Dab(color: Color, shape: Shape, modifier: Modifier, on: Boolean = true) {
    Box(modifier.angelPainted(shape, rememberAngelPaint(color)) { if (on) 1f else 0f })
}
