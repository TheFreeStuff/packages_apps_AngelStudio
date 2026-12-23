/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.theangelos.ui.components.AngelText
import org.theangelos.ui.theme.AngelTheme

/** The first page: which UltraTheme the system wears, and the way into its settings. */
@Composable
internal fun Hub(model: StudioModel, onOpen: (UltraTheme) -> Unit) {
    val current = UltraTheme.of(AngelTheme.style)
    Column(
        Modifier.fillMaxSize()
            .background(AngelTheme.colors.canvas)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 24.dp),
        Arrangement.spacedBy(18.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            AngelText(
                stringResource(R.string.app_name),
                size = 36.sp,
                weight = FontWeight.Bold,
                font = AngelTheme.type.display,
            )
            AngelText(
                stringResource(R.string.ultrathemes_summary),
                color = AngelTheme.colors.textSecondary,
                size = 15.sp,
            )
        }
        for (theme in UltraTheme.entries) {
            val worn = theme == current
            ThemeCard(theme, if (worn) AngelTheme.style else model.shelved(theme), worn) {
                if (worn) onOpen(theme) else model.wear(theme)
            }
        }
    }
}

/** Dressed in its own fonts, shapes and colors, whatever the rest of the page wears. */
@Composable
private fun ThemeCard(
    theme: UltraTheme,
    look: org.theangelos.ui.settings.AngelStyle,
    worn: Boolean,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val picture by
        produceState<ImageBitmap?>(null, theme) {
            value = withContext(Dispatchers.IO) { Painting.of(theme).thumbnail(context) }
        }
    AngelTheme(look) {
        val shape = RoundedCornerShape(if (theme == UltraTheme.IOS) 38.dp else 18.dp)
        Box(
            Modifier.fillMaxWidth()
                .clip(shape)
                .themeGround()
                .clickable(role = Role.Button, onClick = onClick)
        ) {
            picture?.let {
                Image(it, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            }
            Row(
                Modifier.fillMaxWidth()
                    .background(Brush.horizontalGradient(listOf(Shade, Color.Transparent)))
                    .heightIn(min = 250.dp)
                    .padding(20.dp),
                Arrangement.spacedBy(16.dp),
                Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
                    AngelText(
                        stringResource(theme.title),
                        color = Color.White,
                        size = 38.sp,
                        weight = FontWeight.Bold,
                        font = AngelTheme.type.display,
                    )
                    AngelText(
                        stringResource(theme.summary),
                        color = Color.White.copy(alpha = 0.85f),
                        size = 14.sp,
                    )
                    Row(
                        Modifier.padding(top = 8.dp),
                        Arrangement.spacedBy(10.dp),
                        Alignment.CenterVertically,
                    ) {
                        AngelText(
                            stringResource(if (worn) R.string.theme_open else R.string.theme_wear),
                            Modifier.background(Color.White, shape)
                                .padding(horizontal = 18.dp, vertical = 11.dp),
                            color = Color.Black,
                            size = 15.sp,
                            weight = FontWeight.Bold,
                        )
                        if (worn) {
                            AngelText(
                                stringResource(R.string.theme_in_use),
                                color = Color.White,
                                size = 13.sp,
                            )
                        }
                    }
                }
                Miniature(Modifier.width(128.dp).height(176.dp))
            }
        }
    }
}

private val Shade = Color(0xB3000000)
