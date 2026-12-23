/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.app.WallpaperManager
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.IOException
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.theangelos.ui.components.AngelButton
import org.theangelos.ui.components.AngelChoice
import org.theangelos.ui.components.AngelText
import org.theangelos.ui.theme.AngelTheme

/** Paints a photo of the user in oil, in front of them. */
class EaselActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val photo =
            if (intent.action == Intent.ACTION_SEND) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                intent.data
            }
        // Nothing but what another app offers through a provider.
        if (photo?.scheme != ContentResolver.SCHEME_CONTENT) {
            finish()
            return
        }
        setContent { AngelTheme { Easel(photo, onFinished = ::finish) } }
    }
}

@Composable
private fun Easel(photo: Uri, onFinished: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var brush by rememberSaveable { mutableStateOf(Brush.ROUND) }
    var painting by remember { mutableStateOf<Bitmap?>(null) }
    var strokes by remember { mutableIntStateOf(0) }
    var dry by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val remark = remember(brush) { remarks.random() }

    LaunchedEffect(photo, brush) {
        dry = false
        val worked =
            withContext(Dispatchers.Default) {
                val source = open(context, photo) ?: return@withContext false
                val painter = PhotoPainter(source, brush)
                painting = painter.painting
                painter.paint {
                    ensureActive()
                    strokes++
                }
                true
            }
        if (worked) {
            dry = true
        } else {
            Toast.makeText(context, R.string.easel_unreadable, Toast.LENGTH_SHORT).show()
            onFinished()
        }
    }

    Box(Modifier.fillMaxSize().background(AngelTheme.colors.canvas)) {
        painting?.let { Picture(it) { strokes } }
        Column(
            Modifier.align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    AngelTheme.colors.canvas.copy(alpha = 0.92f),
                    RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                )
                .navigationBarsPadding()
                .padding(20.dp),
            Arrangement.spacedBy(12.dp),
        ) {
            AngelText(
                stringResource(if (dry) R.string.easel_dry else remark),
                color = AngelTheme.colors.textSecondary,
                size = 15.sp,
            )
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                for (entry in Brush.entries) {
                    AngelChoice(
                        stringResource(entry.title),
                        entry == brush,
                        { brush = entry },
                        Modifier.weight(1f),
                    )
                }
            }
            // There is nothing to hang until the paint is dry. The buttons wait in their place, so
            // that nothing moves under the finger.
            val finished = painting.takeIf { dry && !busy }
            fun use(message: Int, action: (Context, Bitmap) -> Boolean) {
                if (finished == null) return
                busy = true
                scope.launch {
                    val worked = withContext(Dispatchers.IO) { action(context, finished) }
                    val text = if (worked) message else R.string.painting_failed
                    Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
                    busy = false
                }
            }
            Column(
                Modifier.alpha(if (dry) 1f else 0.35f),
                Arrangement.spacedBy(12.dp),
            ) {
                AngelButton(
                    stringResource(R.string.easel_hang),
                    { use(R.string.painting_hung, ::hang) },
                    Modifier.fillMaxWidth(),
                )
                AngelChoice(
                    stringResource(R.string.easel_save),
                    false,
                    { use(R.string.easel_saved, ::save) },
                    Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** Reads [strokes] while drawing, so that each new one is seen without composing again. */
@Composable
private fun Picture(bitmap: Bitmap, strokes: () -> Int) {
    val image: ImageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    Canvas(Modifier.fillMaxSize()) {
        if (strokes() < 0) return@Canvas
        val scale = max(size.width / image.width, size.height / image.height)
        val shown =
            IntSize((image.width * scale).roundToInt(), (image.height * scale).roundToInt())
        drawImage(
            image,
            dstOffset =
                IntOffset(
                    ((size.width - shown.width) / 2).roundToInt(),
                    ((size.height - shown.height) / 2).roundToInt(),
                ),
            dstSize = shown,
            filterQuality = FilterQuality.Medium,
        )
    }
}

private val remarks =
    listOf(R.string.easel_1, R.string.easel_2, R.string.easel_3, R.string.easel_4)

/** The part of the picture that fills an upright screen, in the size of the screen. */
private fun open(context: Context, uri: Uri): Bitmap? =
    try {
        val metrics = context.resources.displayMetrics
        val width = minOf(metrics.widthPixels, metrics.heightPixels)
        val bounds = context.display.mode
        val height = max(bounds.physicalWidth, bounds.physicalHeight) * width /
            minOf(bounds.physicalWidth, bounds.physicalHeight)
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) {
            decoder,
            info,
            _ ->
            val scale =
                max(width / info.size.width.toFloat(), height / info.size.height.toFloat())
            val across = max(width, ceil(info.size.width * scale).toInt())
            val down = max(height, ceil(info.size.height * scale).toInt())
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetSize(across, down)
            val left = (across - width) / 2
            val top = (down - height) / 2
            decoder.crop = android.graphics.Rect(left, top, left + width, top + height)
        }
    } catch (e: IOException) {
        Log.w("AngelStudio", "Could not open the photo", e)
        null
    } catch (e: SecurityException) {
        Log.w("AngelStudio", "Not allowed to open the photo", e)
        null
    }

private fun hang(context: Context, painting: Bitmap): Boolean =
    try {
        val manager = context.getSystemService(WallpaperManager::class.java)
        manager != null && manager.setBitmap(painting, null, true) != 0
    } catch (e: IOException) {
        Log.e("AngelStudio", "Could not hang the painting", e)
        false
    }

private fun save(context: Context, painting: Bitmap): Boolean {
    val resolver = context.contentResolver
    val row =
        ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "oil_${System.currentTimeMillis()}.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Angel Studio")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
    val uri =
        resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, row) ?: return false
    return try {
        val written =
            resolver.openOutputStream(uri)?.use {
                painting.compress(Bitmap.CompressFormat.JPEG, 94, it)
            } ?: false
        if (!written) throw IOException("The picture could not be written")
        row.clear()
        row.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, row, null, null)
        true
    } catch (e: IOException) {
        Log.e("AngelStudio", "Could not save the painting", e)
        resolver.delete(uri, null, null)
        false
    }
}
