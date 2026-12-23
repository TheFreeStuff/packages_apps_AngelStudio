/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import org.theangelos.ui.theme.AngelTheme

class StudioActivity : ComponentActivity() {
    /** The room asked for by the entry of Settings the user came from. */
    private var requested by mutableStateOf<Room?>(null)

    private val model by lazy { StudioModel(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) requested = roomOf(intent)
        setContent {
            AngelTheme {
                var room by rememberSaveable { mutableStateOf<Room?>(null) }
                requested?.let {
                    room = it
                    requested = null
                }
                BackHandler(room != null) { room = null }
                val motion = AngelTheme.motion
                AnimatedContent(
                    room,
                    transitionSpec = {
                        val side = if (targetState == null) -1 else 1
                        (slideInHorizontally(motion.settle()) { side * it / 6 } + fadeIn())
                            .togetherWith(
                                slideOutHorizontally(motion.settle()) { -side * it / 6 } + fadeOut()
                            )
                    },
                    label = "room",
                ) { current ->
                    if (current == null) {
                        Lobby(model, onEnter = { room = it })
                    } else {
                        RoomScreen(current, model, onBack = { room = null })
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        model.refresh()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        requested = roomOf(intent)
    }

    private fun roomOf(intent: Intent?): Room? =
        when (intent?.component?.shortClassName) {
            ".PanelRoom" -> Room.PANEL
            ".ColorRoom" -> Room.COLOR
            ".NoticesRoom",
            ".VolumeRoom" -> Room.NOTICES
            ".LockRoom" -> Room.LOCK
            ".BarsRoom" -> Room.BARS
            else -> null
        }
}
