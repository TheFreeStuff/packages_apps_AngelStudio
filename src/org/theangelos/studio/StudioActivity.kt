/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.theangelos.ui.components.AngelBarSlider
import org.theangelos.ui.components.AngelCard
import org.theangelos.ui.components.AngelChoice
import org.theangelos.ui.components.AngelGlassSurface
import org.theangelos.ui.components.AngelToggleTile
import org.theangelos.ui.glass.angelBackdropSource
import org.theangelos.ui.glass.rememberAngelBackdrop
import org.theangelos.ui.settings.AngelAccent
import org.theangelos.ui.settings.AngelSettings
import org.theangelos.ui.settings.AngelStyle
import org.theangelos.ui.settings.GlassTier
import org.theangelos.ui.theme.AngelTheme

class StudioActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { AngelTheme { StudioScreen() } }
    }
}

@Composable
private fun StudioScreen() {
    val resolver = LocalContext.current.contentResolver
    val style = AngelTheme.style
    val save = { next: AngelStyle -> AngelSettings.write(resolver, next) }

    Column(
        Modifier.fillMaxSize()
            .background(AngelTheme.colors.canvas)
            .verticalScroll(rememberScrollState())
            .safeDrawingPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            stringResource(R.string.app_name),
            Modifier.padding(horizontal = 6.dp, vertical = 12.dp),
            color = AngelTheme.colors.textPrimary,
            fontSize = 34.sp,
            fontWeight = FontWeight.Bold,
        )
        Preview()
        AngelCard {
            SectionTitle(stringResource(R.string.glass_title))
            ChoiceRow(GlassTier.entries, style.tier, { glassLabel(it) }) {
                save(style.copy(tier = it))
            }
            Text(
                stringResource(R.string.glass_note),
                color = AngelTheme.colors.textSecondary,
                fontSize = 13.sp,
            )
        }
        AngelCard {
            SectionTitle(stringResource(R.string.accent_title))
            for (row in AngelAccent.entries.chunked(3)) {
                ChoiceRow(row, style.accent, { accentLabel(it) }) { save(style.copy(accent = it)) }
            }
        }
        AngelCard {
            SectionTitle(stringResource(R.string.corners_title))
            Corners(style, save)
        }
    }
}

@Composable
private fun Corners(style: AngelStyle, save: (AngelStyle) -> Unit) {
    val max = AngelSettings.CORNER_RANGE.last.toFloat()
    // Follow the finger locally and store once, instead of writing settings on every frame.
    var value by
        remember(style.cornerPercent) { mutableFloatStateOf(style.cornerPercent / max) }
    AngelBarSlider(
        value = value,
        onValueChange = { value = it },
        description = stringResource(R.string.corners_title),
        onValueChangeFinished = { save(style.copy(cornerPercent = (value * max).toInt())) },
    )
}

@Composable
private fun Preview() {
    val backdrop = rememberAngelBackdrop()
    var wifi by remember { mutableStateOf(true) }
    var level by remember { mutableFloatStateOf(0.6f) }

    Box(
        Modifier.fillMaxWidth().height(260.dp).clip(AngelTheme.shapes.large),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize().angelBackdropSource(backdrop)) {
            drawRect(Brush.linearGradient(listOf(Color(0xFF0B3C5D), Color(0xFF328CC1))))
            drawCircle(Color(0xFFFFC145), size.height * 0.34f, Offset(size.width * 0.2f, 0f))
            drawCircle(Color(0xFFFF5E5B), size.height * 0.4f, Offset(size.width * 0.9f, size.height))
            // Fine lines make refraction visible.
            for (i in 1..8) {
                val x = size.width * i / 9f
                drawLine(Color(0x66FFFFFF), Offset(x, 0f), Offset(x, size.height), 3f)
            }
        }
        AngelGlassSurface(backdrop, Modifier.fillMaxWidth().padding(22.dp)) {
            Column(
                Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AngelToggleTile(
                    stringResource(R.string.preview_wifi),
                    stringResource(if (wifi) R.string.state_on else R.string.state_off),
                    wifi,
                    { wifi = it },
                    Modifier.fillMaxWidth(),
                )
                AngelBarSlider(level, { level = it }, stringResource(R.string.preview_level))
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        color = AngelTheme.colors.textPrimary,
        fontSize = 17.sp,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun <T> ChoiceRow(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (option in options) {
            AngelChoice(
                label(option),
                option == selected,
                { onSelect(option) },
                Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun glassLabel(tier: GlassTier) =
    stringResource(
        when (tier) {
            GlassTier.LITE -> R.string.glass_lite
            GlassTier.FROSTED -> R.string.glass_frosted
            GlassTier.LIQUID -> R.string.glass_liquid
        }
    )

@Composable
private fun accentLabel(accent: AngelAccent) =
    stringResource(
        when (accent) {
            AngelAccent.WALLPAPER -> R.string.accent_wallpaper
            AngelAccent.AZURE -> R.string.accent_azure
            AngelAccent.MINT -> R.string.accent_mint
            AngelAccent.CORAL -> R.string.accent_coral
            AngelAccent.VIOLET -> R.string.accent_violet
            AngelAccent.AMBER -> R.string.accent_amber
        }
    )
