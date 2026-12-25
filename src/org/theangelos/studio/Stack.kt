/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.theangelos.studio

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlinx.coroutines.launch

/** How far the page behind goes, of its width, and how dark it is there. The same as in the system. */
private const val BEHIND = 0.3f
private const val DIM = 0.1f

/** 22.5 per second, without a bounce. */
private val PUSH = spring(1f, 506f, 0.0005f)

/**
 * Pages one over another: the next one comes in from the end over the one it was opened from, and
 * leaves with the finger. [parent] is where going back leads, if anywhere.
 */
@Composable
fun <T : Any> Stack(
    at: T,
    parent: (T) -> T?,
    depth: (T) -> Int,
    go: (T) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit,
) {
    val holder = rememberSaveableStateHolder()
    val scope = rememberCoroutineScope()
    val slide = remember { Animatable(0f) }
    var front by remember { mutableStateOf(at) }
    var behind by remember { mutableStateOf<T?>(null) }
    var leaving by remember { mutableStateOf(false) }
    var width by remember { mutableIntStateOf(1) }
    val open by rememberUpdatedState(go)

    LaunchedEffect(at) {
        if (leaving) {
            // It was on its way out, and the one behind is already the one that is used.
            behind?.let {
                holder.removeState(front.toString())
                front = it
            }
            leaving = false
            behind = null
            slide.snapTo(0f)
        }
        if (at == front) {
            if (slide.value != 0f) slide.animateTo(0f, PUSH)
            behind = null
        } else if (depth(at) > depth(front)) {
            behind = front
            front = at
            slide.snapTo(1f)
            slide.animateTo(0f, PUSH)
            behind = null
        } else {
            behind = at
            leaving = true
            slide.animateTo(1f, PUSH)
            holder.removeState(front.toString())
            front = at
            behind = null
            leaving = false
            slide.snapTo(0f)
        }
    }

    val up = parent(at)
    PredictiveBackHandler(up != null) { moves ->
        val target = up!!
        var from = Float.NaN
        try {
            moves.collect { move ->
                if (from.isNaN()) from = move.touchX
                if (front == at) {
                    behind = target
                    slide.snapTo((abs(move.touchX - from) / width).coerceIn(0f, 1f))
                }
            }
            open(target)
        } catch (stop: CancellationException) {
            scope.launch {
                slide.animateTo(0f, PUSH)
                if (!leaving) behind = null
            }
            throw stop
        }
    }

    Box(modifier.fillMaxSize().onSizeChanged { width = it.width.coerceAtLeast(1) }) {
        for (page in listOfNotNull(behind?.takeIf { it != front }, front)) {
            key(page) {
                val over = page == front
                Box(
                    Modifier.fillMaxSize()
                        .graphicsLayer {
                            translationX = size.width * if (over) slide.value else -BEHIND * (1 - slide.value)
                        }
                        .drawWithContent {
                            drawContent()
                            if (!over) drawRect(Color.Black, alpha = DIM * (1 - slide.value))
                        }
                ) {
                    holder.SaveableStateProvider(page.toString()) { content(page) }
                }
            }
        }
    }
}
