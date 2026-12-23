/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import androidx.annotation.StringRes
import kotlin.math.abs
import org.theangelos.ui.settings.AngelOptions as O
import org.theangelos.ui.settings.AngelStyle
import org.theangelos.ui.settings.AngelTypeface
import org.theangelos.ui.settings.Ground
import org.theangelos.ui.settings.Pigment
import org.theangelos.ui.settings.TileFill
import org.theangelos.ui.settings.TileIdle
import org.theangelos.ui.settings.TilePalette
import org.theangelos.ui.settings.TileShape

/** What Calamardo Lisa thinks of a look. The first remark that applies wins, worst sins first. */
@StringRes
internal fun critique(style: AngelStyle): Int {
    val remarks = buildList {
        if (!style[O.ControlEnabled]) add(R.string.critic_stock)
        if (!style[O.ControlMascot]) add(R.string.critic_no_mascot)
        if (style[O.DisplayFont] == AngelTypeface.PIXEL) add(R.string.critic_pixel)
        if (style[O.DisplayFont] == AngelTypeface.FRAKTUR) add(R.string.critic_fraktur)
        if (style[O.Capitals]) add(R.string.critic_capitals)
        if (style[O.MotionBounce] > 80) add(R.string.critic_bounce)
        if (style[O.Blur] == 0) add(R.string.critic_no_blur)
        if (style[O.Blur] > 170) add(R.string.critic_blur)
        if (style[O.TileColumns] == 6) add(R.string.critic_crowded)
        if (style[O.Corners] == 0) add(R.string.critic_sharp)
        if (style[O.TileForm] == TileShape.FLOWER) add(R.string.critic_flower)
        if (style[O.TileStyle] == TileFill.GLASS) add(R.string.critic_glass)
        if (style[O.TileStyle] == TileFill.GRADIENT) add(R.string.critic_gradient)
        if (style[O.TileOff] == TileIdle.BARE) add(R.string.critic_bare)
        if (style[O.IconOil] == 100) add(R.string.critic_icon_oil)
        if (style[O.Icons] != O.Icons.default) add(R.string.critic_icons)
        if (style[O.GroundTone] == Ground.INK) add(R.string.critic_ink)
        if (style[O.Accent] == Pigment.LISA) add(R.string.critic_lisa)
        if (style[O.Accent] == Pigment.LAPIS) add(R.string.critic_lapis)
        if (style[O.TileColors] == TilePalette.ACCENT) add(R.string.critic_monochrome)
        if (style[O.DisplayFont] == AngelTypeface.CAVEAT) add(R.string.critic_caveat)
        if (style[O.Grain] < 20 && style[O.TileStyle] == TileFill.OIL) add(R.string.critic_thin)
    }
    if (style == AngelStyle()) return R.string.critic_default
    if (remarks.isEmpty()) return R.string.critic_silence
    // Rotate among the three gravest, or he would repeat himself while other things change.
    return remarks[abs(style.hashCode() % minOf(3, remarks.size))]
}
