/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import androidx.annotation.StringRes
import org.theangelos.ui.settings.AngelOption
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.settings.AngelOptions as O
import org.theangelos.ui.settings.AngelStyle
import org.theangelos.ui.settings.AngelTypeface
import org.theangelos.ui.settings.BatteryPercent
import org.theangelos.ui.settings.BatteryStyle
import org.theangelos.ui.settings.ConnectionLayout
import org.theangelos.ui.settings.ControlLayout
import org.theangelos.ui.settings.GlassTier
import org.theangelos.ui.settings.Ground
import org.theangelos.ui.settings.IconMask
import org.theangelos.ui.settings.LabelWeight
import org.theangelos.ui.settings.LockInk
import org.theangelos.ui.settings.PaletteStyle
import org.theangelos.ui.settings.Pigment
import org.theangelos.ui.settings.QuickPulldown
import org.theangelos.ui.settings.SliderLayout
import org.theangelos.ui.settings.SliderShape
import org.theangelos.ui.settings.SwitchForm
import org.theangelos.ui.settings.TileFill
import org.theangelos.ui.settings.TileIdle
import org.theangelos.ui.settings.TilePalette
import org.theangelos.ui.settings.TileShape

/** What makes iOS be iOS. Everything its settings offer starts from here. */
private val IosBase =
    AngelStyle()
        .with(O.Accent, Pigment.CUSTOM)
        .with(O.Hue, 211)
        .with(O.Saturation, 100)
        .with(O.GroundTone, Ground.CRYSTAL)
        .with(O.Layout, ControlLayout.GRID)
        .with(O.TileColors, TilePalette.SIGNAL)
        .with(O.TileStyle, TileFill.SOLID)
        .with(O.TileForm, TileShape.CIRCLE)
        .with(O.SliderForm, SliderShape.CAPSULE)
        .with(O.Tier, GlassTier.LIQUID)
        // The middle of the glass slider: tinted enough to read on, clear enough to be glass.
        .with(O.Opacity, 42)
        .with(O.Veil, 62)
        .with(O.Blur, 55)
        .with(O.Rim, 100)
        .with(O.Grain, 0)
        .with(O.IconOil, 0)
        .with(O.ControlGap, 15)
        .with(O.ControlMargin, 16)
        .with(O.ControlMascot, false)
        .with(O.ControlRemarks, false)
        .with(O.BarPulldown, QuickPulldown.RIGHT)
        .with(O.DisplayFont, AngelTypeface.INTER)
        .with(O.TextFont, AngelTypeface.INTER)
        .with(O.SystemFont, AngelTypeface.INTER)
        .with(O.LockFont, AngelTypeface.INTER)
        .with(O.LockColor, LockInk.WHITE)
        .with(O.ChargeScene, false)
        .with(O.Corners, 130)
        .with(O.DialogCorners, 36)
        .with(O.MenuCorners, 26)
        .with(O.SwitchStyle, SwitchForm.PILL)
        .with(O.Icons, IconMask.SQUIRCLE)
        .with(O.MotionBounce, 45)
        .with(O.MotionPress, 10)
        .with(O.NotificationCorners, 26)
        .with(O.NotificationGap, 8)
        .with(O.NotificationOpacity, 45)
        .with(O.MediaCorners, 30)
        .with(O.VolumeCorners, 30)
        .with(O.VolumeWidth, 60)
        .with(O.HomeMenuCorners, 32)
        .with(O.HomeMenuBlur, 150)
        .with(O.BarBattery, BatteryStyle.ICON)
        .with(O.BarPercent, BatteryPercent.INSIDE)
        .with(O.BarClockSize, 16)
        .with(O.BarInset, 14)
        .with(O.HandleWidth, 140)
        .with(O.HandleThickness, 4)

/** A whole system, with its own pages in the Studio. What the user changes in one stays in it. */
internal enum class UltraTheme(@StringRes val title: Int, @StringRes val summary: Int) {
    LISA(R.string.theme_lisa, R.string.theme_lisa_summary),
    IOS(R.string.theme_ios, R.string.theme_ios_summary);

    /** The look it comes with. */
    val base: AngelStyle
        get() = if (this == IOS) IosBase else AngelStyle()

    val works: List<Work>
        get() = Work.entries.filter { it.theme == this }

    /** Rolls the dice without leaving the theme. */
    fun shuffle(style: AngelStyle, options: List<AngelOption<*>> = AngelOptions.all): AngelStyle {
        if (this == IOS) return style.shuffled(iosPlay.filter { it in options })
        val next = style.shuffled(options)
        // These belong to the other one.
        val ground = if (next[O.GroundTone] == Ground.CRYSTAL) Ground.OLIVE else next[O.GroundTone]
        val tiles =
            if (next[O.TileColors] == TilePalette.SIGNAL) TilePalette.HARMONY else next[O.TileColors]
        return next
            .with(O.GroundTone, ground)
            .with(O.TileColors, tiles)
            .with(O.SwitchStyle, SwitchForm.FRAME)
    }

    companion object {
        private val iosPlay =
            listOf(O.Hue, O.Opacity, O.Blur, O.Veil, O.Rim, O.MotionBounce, O.ControlGap)

        fun of(style: AngelStyle) = if (style[O.Layout] == ControlLayout.GRID) IOS else LISA
    }
}

/** Looks that ship with the system, each arguing for something different. */
internal enum class Work(
    @StringRes val title: Int,
    val style: AngelStyle,
    val theme: UltraTheme = UltraTheme.LISA,
) {
    LISA(R.string.work_lisa, AngelStyle()),
    CRYSTAL(R.string.work_crystal, IosBase, UltraTheme.IOS),
    CLEAR(
        R.string.work_clear,
        IosBase.with(O.Opacity, 16).with(O.Veil, 38).with(O.Blur, 35).with(O.Rim, 140),
        UltraTheme.IOS,
    ),
    TINTED(
        R.string.work_tinted,
        IosBase.with(O.Opacity, 95).with(O.Veil, 74).with(O.Blur, 90).with(O.Rim, 60),
        UltraTheme.IOS,
    ),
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
