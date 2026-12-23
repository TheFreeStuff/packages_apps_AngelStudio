/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import androidx.annotation.StringRes
import org.theangelos.ui.settings.AngelOptions as O
import org.theangelos.ui.settings.AngelStyle
import org.theangelos.ui.settings.AngelTypeface
import org.theangelos.ui.settings.ConnectionLayout
import org.theangelos.ui.settings.GlassTier
import org.theangelos.ui.settings.Ground
import org.theangelos.ui.settings.LabelWeight
import org.theangelos.ui.settings.PaletteStyle
import org.theangelos.ui.settings.Pigment
import org.theangelos.ui.settings.SliderLayout
import org.theangelos.ui.settings.SliderShape
import org.theangelos.ui.settings.TileFill
import org.theangelos.ui.settings.TileIdle
import org.theangelos.ui.settings.TilePalette
import org.theangelos.ui.settings.TileShape

/** Looks that ship with the system, each arguing for something different. */
internal enum class Work(@StringRes val title: Int, val style: AngelStyle) {
    LISA(R.string.work_lisa, AngelStyle()),
    HARBOUR(
        R.string.work_harbour,
        AngelStyle()
            .with(O.Accent, Pigment.LAPIS)
            .with(O.GroundTone, Ground.SLATE)
            .with(O.TileForm, TileShape.SQUIRCLE)
            .with(O.SliderForm, SliderShape.CAPSULE)
            .with(O.Blur, 140)
            .with(O.Veil, 50),
    ),
    CARMINE(
        R.string.work_carmine,
        AngelStyle()
            .with(O.Accent, Pigment.MADDER)
            .with(O.GroundTone, Ground.WINE)
            .with(O.TileColors, TilePalette.ACCENT)
            .with(O.TileForm, TileShape.ARCH)
            .with(O.TileSize, 86)
            .with(O.ControlMirrored, true),
    ),
    GLASSHOUSE(
        R.string.work_glasshouse,
        AngelStyle()
            .with(O.Accent, Pigment.VERDIGRIS)
            .with(O.GroundTone, Ground.SLATE)
            .with(O.TileStyle, TileFill.GLASS)
            .with(O.Tier, GlassTier.LIQUID)
            .with(O.SliderForm, SliderShape.CAPSULE)
            .with(O.Rim, 130)
            .with(O.Opacity, 28)
            .with(O.Veil, 25)
            .with(O.Blur, 160)
            .with(O.DisplayFont, AngelTypeface.OUTFIT)
            .with(O.TextFont, AngelTypeface.OUTFIT)
            .with(O.LockFont, AngelTypeface.OUTFIT)
            .with(O.Corners, 140),
    ),
    CHARCOAL(
        R.string.work_charcoal,
        AngelStyle()
            .with(O.Accent, Pigment.BONE)
            .with(O.GroundTone, Ground.INK)
            .with(O.TileColors, TilePalette.ACCENT)
            .with(O.TileStyle, TileFill.OUTLINE)
            .with(O.TileOff, TileIdle.BARE)
            .with(O.DisplayFont, AngelTypeface.FELL)
            .with(O.LockFont, AngelTypeface.FELL)
            .with(O.Palette, PaletteStyle.MONOCHROMATIC),
    ),
    CODEX(
        R.string.work_codex,
        AngelStyle()
            .with(O.Accent, Pigment.NAPLES)
            .with(O.GroundTone, Ground.UMBER)
            .with(O.TileForm, TileShape.SHIELD)
            .with(O.DisplayFont, AngelTypeface.FRAKTUR)
            .with(O.LockFont, AngelTypeface.FRAKTUR)
            .with(O.Grain, 100)
            .with(O.Corners, 40),
    ),
    ARCADE(
        R.string.work_arcade,
        AngelStyle()
            .with(O.Accent, Pigment.MALACHITE)
            .with(O.GroundTone, Ground.INK)
            .with(O.TileStyle, TileFill.SOLID)
            .with(O.TileForm, TileShape.ROUNDED)
            .with(O.SliderForm, SliderShape.BLOCK)
            .with(O.ControlSliders, SliderLayout.BARS)
            .with(O.Corners, 0)
            .with(O.NotificationCorners, 0)
            .with(O.VolumeCorners, 0)
            .with(O.DisplayFont, AngelTypeface.PIXEL)
            .with(O.TextFont, AngelTypeface.PIXEL)
            .with(O.LockFont, AngelTypeface.PIXEL)
            .with(O.SliderPercent, true)
            .with(O.MotionBounce, 0),
    ),
    POSTER(
        R.string.work_poster,
        AngelStyle()
            .with(O.Accent, Pigment.SANGUINE)
            .with(O.GroundTone, Ground.UMBER)
            .with(O.TileStyle, TileFill.SOLID)
            .with(O.TileForm, TileShape.ROUNDED)
            .with(O.TileColumns, 3)
            .with(O.TileSize, 94)
            .with(O.DisplayFont, AngelTypeface.POSTER)
            .with(O.TextFont, AngelTypeface.POSTER)
            .with(O.LockFont, AngelTypeface.POSTER)
            .with(O.Capitals, true)
            .with(O.TileLabelSize, 15)
            .with(O.Weight, LabelWeight.BOLD),
    ),
    NOTEBOOK(
        R.string.work_notebook,
        AngelStyle()
            .with(O.Accent, Pigment.LISA)
            .with(O.TileForm, TileShape.LEAF)
            .with(O.TileOff, TileIdle.RING)
            .with(O.Connections, ConnectionLayout.MEDALLIONS)
            .with(O.DisplayFont, AngelTypeface.CAVEAT)
            .with(O.TextFont, AngelTypeface.CAVEAT)
            .with(O.LockFont, AngelTypeface.CAVEAT)
            .with(O.TileLabelSize, 16)
            .with(O.MotionBounce, 65),
    ),
    GARDEN(
        R.string.work_garden,
        AngelStyle()
            .with(O.Accent, Pigment.MALACHITE)
            .with(O.TileForm, TileShape.FLOWER)
            .with(O.TileSize, 92)
            .with(O.TileColumns, 5)
            .with(O.TileLabelSize, 11)
            .with(O.ControlSliders, SliderLayout.BARS)
            .with(O.Palette, PaletteStyle.FRUIT_SALAD),
    ),
}
