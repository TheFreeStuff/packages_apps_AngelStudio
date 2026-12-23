/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.theangelos.ui.components.AngelText
import org.theangelos.ui.mascot.AngelMascot
import org.theangelos.ui.material.angelPainted
import org.theangelos.ui.material.rememberAngelPaint
import org.theangelos.ui.theme.AngelPigments
import org.theangelos.ui.theme.AngelTheme

/** Behind the version number in Settings: the portrait, up close and in a mood. */
class PortraitActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { AngelTheme { Portrait() } }
    }
}

private val remarks =
    listOf(
        R.string.portrait_0,
        R.string.portrait_1,
        R.string.portrait_2,
        R.string.portrait_3,
        R.string.portrait_4,
        R.string.portrait_5,
        R.string.portrait_6,
        R.string.portrait_7,
        R.string.portrait_8,
        R.string.portrait_9,
    )

@Composable
private fun Portrait() {
    var gaze by remember { mutableStateOf(Offset.Zero) }
    var touches by remember { mutableIntStateOf(0) }
    Column(
        Modifier.fillMaxSize()
            .background(AngelTheme.colors.canvas)
            .pointerInput(Unit) {
                awaitEachGesture {
                    fun look(at: Offset) {
                        gaze =
                            Offset(
                                (at.x / size.width * 2 - 1).coerceIn(-1f, 1f),
                                (at.y / size.height * 2.4f - 1).coerceIn(-1f, 1f),
                            )
                    }
                    look(awaitFirstDown().position)
                    touches++
                    do {
                        val event = awaitPointerEvent()
                        event.changes.firstOrNull()?.let { look(it.position) }
                    } while (event.changes.any { it.pressed })
                    gaze = Offset.Zero
                }
            }
            .systemBarsPadding()
            .padding(28.dp),
        Arrangement.Center,
        Alignment.CenterHorizontally,
    ) {
        val gold = rememberAngelPaint(AngelPigments.Ochre)
        Box(
            Modifier.fillMaxWidth()
                .height(400.dp)
                .angelPainted(RoundedCornerShape(200.dp, 200.dp, 10.dp, 10.dp), gold) { 1f }
                .padding(12.dp),
            contentAlignment = Alignment.Center,
        ) {
            // Taller than wide, so the square portrait is cropped at the sides.
            AngelMascot(
                Modifier.fillMaxSize().clip(RoundedCornerShape(200.dp, 200.dp, 4.dp, 4.dp)),
                gaze,
            )
        }
        AngelText(
            stringResource(R.string.portrait_title),
            Modifier.padding(top = 26.dp),
            size = 30.sp,
            weight = FontWeight.Bold,
            font = AngelTheme.type.display,
        )
        AngelText(
            stringResource(R.string.portrait_caption),
            color = AngelTheme.colors.textSecondary,
            size = 14.sp,
        )
        Crossfade(
            remarks[touches % remarks.size],
            Modifier.padding(top = 22.dp).height(96.dp),
            label = "remark",
        ) {
            AngelText("«" + stringResource(it) + "»", size = 19.sp, maxLines = 4)
        }
    }
}
