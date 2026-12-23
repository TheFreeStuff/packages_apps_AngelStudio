/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.internal.R as PlatformR
import org.theangelos.ui.R as AngelR
import org.theangelos.ui.components.AngelGlyph
import org.theangelos.ui.components.AngelGlyphs
import org.theangelos.ui.components.AngelIcon
import org.theangelos.ui.components.AngelPillar
import org.theangelos.ui.components.AngelPlaque
import org.theangelos.ui.components.AngelTile
import org.theangelos.ui.components.AngelTileState
import org.theangelos.ui.components.angelCrystal
import org.theangelos.ui.material.angelPainted
import org.theangelos.ui.material.rememberAngelPaint
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.settings.ConnectionLayout
import org.theangelos.ui.settings.ControlLayout
import org.theangelos.ui.settings.SliderLayout
import org.theangelos.ui.settings.SliderShape
import org.theangelos.ui.settings.touchOf
import org.theangelos.ui.shape.toShape
import org.theangelos.ui.theme.AngelPigments
import org.theangelos.ui.theme.AngelTheme
import org.theangelos.ui.theme.controlPigment
import org.theangelos.ui.theme.tilePigment

/** A working control centre over a painting, with the blur and the veil the shade will have. */
@Composable
internal fun StudioPreview(modifier: Modifier = Modifier) {
    val style = AngelTheme.style
    val gap = Arrangement.spacedBy(style[AngelOptions.ControlGap].dp)
    val columns = style[AngelOptions.TileColumns]
    val mirrored = style[AngelOptions.ControlMirrored]
    val veil = AngelTheme.colors.canvas.copy(alpha = style[AngelOptions.Veil] / 100f)

    if (style[AngelOptions.Layout] == ControlLayout.GRID) {
        Box(modifier.clip(RoundedCornerShape(26.dp)).themeGround().background(veil.copy(veil.alpha / 2))) {
            GridPreview(Modifier.align(Alignment.Center).padding(14.dp).fillMaxHeight(), 7.dp)
        }
        return
    }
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
            // Three quarters of the real one.
            Row(Modifier.fillMaxWidth().height((style[AngelOptions.ControlHeight] * 0.75f).dp), gap) {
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
            controlPigment(AngelPigments.Naples, style[AngelOptions.InkBrightness]),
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
                controlPigment(AngelPigments.Sanguine, style[AngelOptions.InkVolume]),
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
    val spec = specs[index % specs.size]
    val touch = AngelTheme.style.touchOf(spec)
    return AngelTileState(
        label = label,
        detail = if (index == 0 && on) stringResource(R.string.preview_network) else "",
        description = label,
        stateDescription = state,
        active = on,
        enabled = true,
        toggle = true,
        pigment = tilePigment(spec),
        onClick = { on = !on },
        onLongClick = null,
        ink = touch.ink,
        form = touch.form,
        seed = spec.hashCode(),
    )
}

/** Which tile of the panel each sample stands for, so that it wears the same paint. */
private val specs = listOf("wifi", "bt", "cell", "flashlight", "dnd", "rotation", "night", "airplane")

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

/** What a look is shown on: its own canvas, or light for the glass to have something to bend. */
@Composable
internal fun Modifier.themeGround(): Modifier =
    if (AngelTheme.style[AngelOptions.Layout] == ControlLayout.GRID) {
        background(GlassGround)
    } else {
        background(AngelTheme.colors.canvas)
    }

private val GlassGround =
    Brush.linearGradient(
        0f to Color(0xFF0B1B4D),
        0.35f to Color(0xFF1F5FD6),
        0.6f to Color(0xFF7A5CE0),
        0.8f to Color(0xFFE27A8C),
        1f to Color(0xFF1A1236),
    )

/** The glass grid at the size of a stamp: two rows of big modules and one of small ones. */
@Composable
private fun GridPreview(modifier: Modifier, space: Dp) {
    val gap = Arrangement.spacedBy(space)
    val card = RoundedCornerShape(22)
    val white = AngelTheme.colors.textPrimary
    @Composable
    fun disc(spec: String, on: Boolean, place: Modifier, inside: Boolean) {
        val signal = tilePigment(spec)
        val glass =
            if (inside) Modifier.background(if (on) signal else white.copy(0.16f), CircleShape)
            else Modifier.angelCrystal(CircleShape) { if (on) 1f else 0f }
        Box(place.aspectRatio(1f).then(glass), contentAlignment = Alignment.Center) {
            AngelGlyphs.ofTile(spec)?.let {
                AngelGlyph(it, if (on && !inside) signal else white, Modifier.fillMaxSize(0.5f))
            }
        }
    }
    // Three rows of cells as wide as four.
    Column(modifier.aspectRatio(0.8f), gap) {
        Row(Modifier.fillMaxWidth(), gap) {
            Column(
                Modifier.weight(1f).aspectRatio(1f).angelCrystal(card).padding(space * 1.2f),
                gap,
            ) {
                for ((left, right) in listOf("airplane" to "wifi", "cell" to "bt")) {
                    Row(Modifier.fillMaxWidth().weight(1f), gap) {
                        disc(left, left != "airplane", Modifier.weight(1f), inside = true)
                        disc(right, true, Modifier.weight(1f), inside = true)
                    }
                }
            }
            Row(
                Modifier.weight(1f).aspectRatio(1f).angelCrystal(card).padding(space),
                Arrangement.SpaceEvenly,
                Alignment.Bottom,
            ) {
                for (glyph in
                    listOf(
                        AngelR.drawable.angel_glyph_previous,
                        AngelR.drawable.angel_glyph_play,
                        AngelR.drawable.angel_glyph_next,
                    )) {
                    AngelGlyph(glyph, white, Modifier.weight(1f).aspectRatio(1f))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), gap) {
            Column(Modifier.weight(1f).aspectRatio(1f), gap) {
                Row(Modifier.fillMaxWidth().weight(1f), gap) {
                    disc("rotation", true, Modifier.weight(1f), inside = false)
                    disc("cast", false, Modifier.weight(1f), inside = false)
                }
                Row(
                    Modifier.fillMaxWidth()
                        .weight(1f)
                        .angelCrystal(RoundedCornerShape(50))
                        .padding(space * 0.9f)
                ) {
                    disc("dnd", true, Modifier.fillMaxHeight(), inside = true)
                }
            }
            Row(Modifier.weight(1f).aspectRatio(1f), gap) {
                for (amount in listOf(0.7f, 0.4f)) {
                    Box(
                        Modifier.weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(50))
                            .angelCrystal(RoundedCornerShape(50)),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Box(Modifier.fillMaxWidth().fillMaxHeight(amount).background(Color.White))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), gap) {
            for (spec in listOf("flashlight", "alarm", "battery", "qr_code_scanner")) {
                disc(spec, spec == "flashlight", Modifier.weight(1f), inside = false)
            }
        }
    }
}

/** The proportions of a look, without anything to read or touch. For the gallery. */
@Composable
internal fun Miniature(modifier: Modifier = Modifier) {
    val style = AngelTheme.style
    if (style[AngelOptions.Layout] == ControlLayout.GRID) {
        // On something to see through, since glass alone would be a gray stain.
        Box(modifier, contentAlignment = Alignment.Center) {
            GridPreview(Modifier.fillMaxWidth(), 5.dp)
        }
        return
    }
    val gap = Arrangement.spacedBy(5.dp)
    @Composable fun color(index: Int): Color = controlPigment(AngelPigments.pick(index))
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
