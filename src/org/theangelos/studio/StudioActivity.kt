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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import java.io.Serializable
import org.theangelos.ui.settings.AngelStyles
import org.theangelos.ui.theme.AngelTheme

/** Where the user is: the themes, one of them, or one of its rooms. */
private data class Page(val theme: UltraTheme? = null, val room: Enum<*>? = null) : Serializable {
    val depth
        get() = if (theme == null) 0 else if (room == null) 1 else 2

    fun up() = if (room != null) Page(theme) else Page()
}

class StudioActivity : ComponentActivity() {
    /** The room asked for by the entry of Settings the user came from. */
    private var requested by mutableStateOf<Page?>(null)

    private val model by lazy { StudioModel(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) requested = pageOf(intent)
        setContent {
            AngelTheme {
                var page by rememberSaveable { mutableStateOf(Page()) }
                requested?.let {
                    page = it
                    requested = null
                }
                val worn = UltraTheme.of(AngelTheme.style)
                LaunchedEffect(worn) {
                    // A look pasted or received may be of the other theme.
                    if (page.theme != null && page.theme != worn) page = Page()
                }
                val room: @Composable (Page) -> Unit = { current ->
                    val back = { page = current.up() }
                    val enter = { room: Enum<*> -> page = Page(current.theme, room) }
                    when (val room = current.room) {
                        is Room -> RoomScreen(room, model, back)
                        is IosRoom -> IosRoomScreen(room, model, back)
                        else ->
                            when (current.theme) {
                                null -> Hub(model) { page = Page(it) }
                                UltraTheme.LISA -> Lobby(model, back, enter)
                                UltraTheme.IOS -> IosHome(model, back, enter)
                            }
                    }
                }
                if (worn == UltraTheme.IOS) {
                    Stack(
                        page,
                        parent = { if (it.depth > 0) it.up() else null },
                        depth = { it.depth },
                        go = { page = it },
                        content = room,
                    )
                    return@AngelTheme
                }
                BackHandler(page.depth > 0) { page = page.up() }
                val motion = AngelTheme.motion
                AnimatedContent(
                    page,
                    transitionSpec = {
                        val side = if (targetState.depth < initialState.depth) -1 else 1
                        (slideInHorizontally(motion.settle()) { side * it / 6 } + fadeIn())
                            .togetherWith(
                                slideOutHorizontally(motion.settle()) { -side * it / 6 } + fadeOut()
                            )
                    },
                    label = "page",
                ) { room(it) }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        model.refresh()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        requested = pageOf(intent)
    }

    private fun pageOf(intent: Intent?): Page? {
        val theme = UltraTheme.of(AngelStyles.current(this))
        val ios = theme == UltraTheme.IOS
        val room =
            when (intent?.component?.shortClassName) {
                ".PanelRoom" -> if (ios) IosRoom.CONTROL else Room.PANEL
                ".GlassRoom" -> if (ios) IosRoom.GLASS else Room.PANEL
                ".ColorRoom" -> if (ios) IosRoom.COLOR else Room.COLOR
                ".NoticesRoom",
                ".VolumeRoom" -> if (ios) IosRoom.NOTICES else Room.NOTICES
                ".LockRoom" -> if (ios) IosRoom.LOCK else Room.LOCK
                ".StandByRoom" -> if (ios) IosRoom.STANDBY else Room.LOCK
                ".HomeRoom" -> if (ios) IosRoom.HOME else Room.PANEL
                ".BarsRoom" -> if (ios) IosRoom.BARS else Room.BARS
                else -> return null
            }
        return Page(theme, room)
    }
}
