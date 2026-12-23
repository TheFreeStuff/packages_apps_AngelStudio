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
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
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
import org.theangelos.ui.material.angelPainted
import org.theangelos.ui.material.rememberAngelPaint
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
    var mixes by remember { mutableStateOf(emptyList<Mix>()) }
    val model = remember { StudioModel(context) }
    var strokes by remember { mutableIntStateOf(0) }
    var dry by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var tracing by remember { mutableStateOf(false) }
    var figure by remember { mutableStateOf<Bitmap?>(null) }
    var missed by remember { mutableStateOf(false) }
    val remark = remember(brush) { remarks.random() }

    var checked by remember { mutableStateOf(false) }
    LaunchedEffect(photo, brush) {
        dry = false
        if (!checked) {
            // It may be a look that someone sent, which is not to be painted over.
            if (withContext(Dispatchers.Default) { PlateCode.find(context, photo) } != null) {
                val plate = Intent(context, PlateActivity::class.java).setData(photo)
                context.startActivity(plate.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                onFinished()
                return@LaunchedEffect
            }
            checked = true
        }
        val worked =
            withContext(Dispatchers.Default) {
                val source = open(context, photo) ?: return@withContext false
                val painter = PhotoPainter(source, brush)
                mixes = painter.pigments()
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
        if (tracing) {
            Tracing(painting, figure, missed) { loop ->
                val canvas = painting ?: return@Tracing
                scope.launch {
                    missed = false
                    figure = withContext(Dispatchers.Default) { Figure.outline(canvas, loop) }
                    missed = figure == null
                }
            }
            TracingPanel(
                found = figure != null,
                missed,
                onClear = {
                    figure = null
                    tracing = false
                },
                onAccept = { tracing = false },
                Modifier.align(Alignment.BottomCenter),
            )
            BackHandler { tracing = false }
            return@Box
        }
        Panel(Modifier.align(Alignment.BottomCenter)) {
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
            if (mixes.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth(),
                    Arrangement.spacedBy(10.dp),
                    Alignment.CenterVertically,
                ) {
                    AngelText(
                        stringResource(R.string.easel_mix),
                        Modifier.weight(1f),
                        color = AngelTheme.colors.textPrimary,
                        size = 15.sp,
                        maxLines = 2,
                    )
                    mixes.forEachIndexed { index, mix -> Dab(mix, index + 1) { model.mix(mix) } }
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
                    { use(R.string.painting_hung) { at, work -> hang(at, work, figure) } },
                    Modifier.fillMaxWidth(),
                )
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                    AngelChoice(
                        stringResource(
                            if (figure == null) R.string.easel_depth else R.string.easel_depth_ready
                        ),
                        figure != null,
                        { if (finished != null) tracing = true },
                        Modifier.weight(1f),
                    )
                    AngelChoice(
                        stringResource(R.string.easel_save),
                        false,
                        { use(R.string.easel_saved) { at, work -> save(at, work, "oil") } },
                        Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun Panel(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .background(
                AngelTheme.colors.canvas.copy(alpha = 0.92f),
                RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            )
            .navigationBarsPadding()
            .padding(20.dp),
        Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
private fun TracingPanel(
    found: Boolean,
    missed: Boolean,
    onClear: () -> Unit,
    onAccept: () -> Unit,
    modifier: Modifier,
) {
    Panel(modifier) {
        AngelText(
            stringResource(
                when {
                    found -> R.string.easel_traced
                    missed -> R.string.easel_missed
                    else -> R.string.easel_trace
                }
            ),
            color = AngelTheme.colors.textPrimary,
            size = 16.sp,
        )
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            AngelChoice(stringResource(R.string.easel_again), false, onClear, Modifier.weight(1f))
            AngelChoice(
                stringResource(R.string.easel_accept),
                found,
                { if (found) onAccept() },
                Modifier.weight(1f).alpha(if (found) 1f else 0.35f),
            )
        }
    }
}

/** Follows the finger around something, and shows what was found inside. */
@Composable
private fun Tracing(
    painting: Bitmap?,
    figure: Bitmap?,
    missed: Boolean,
    onLoop: (android.graphics.Path) -> Unit,
) {
    if (painting == null) return
    var line by remember { mutableStateOf<List<Offset>>(emptyList()) }
    LaunchedEffect(figure, missed) { if (figure != null || missed) line = emptyList() }
    val accent = AngelTheme.colors.accent
    val found = remember(figure) { figure?.asImageBitmap() }
    Canvas(
        Modifier.fillMaxSize().pointerInput(painting) {
            detectDragGestures(
                onDragStart = { line = listOf(it) },
                onDragEnd = {
                    val place = placement(painting, size.toSize())
                    val loop = android.graphics.Path()
                    line.forEachIndexed { index, point ->
                        val x = (point.x - place.left) * painting.width / place.width
                        val y = (point.y - place.top) * painting.height / place.height
                        if (index == 0) loop.moveTo(x, y) else loop.lineTo(x, y)
                    }
                    loop.close()
                    onLoop(loop)
                },
                onDragCancel = { line = emptyList() },
            ) { change, _ ->
                line = line + change.position
            }
        }
    ) {
        if (found != null && line.isEmpty()) {
            val place = placement(painting, size)
            drawImage(
                found,
                dstOffset = IntOffset(place.left.roundToInt(), place.top.roundToInt()),
                dstSize = IntSize(place.width.roundToInt(), place.height.roundToInt()),
                alpha = 0.6f,
                colorFilter = ColorFilter.tint(accent),
            )
        }
        if (line.isNotEmpty()) {
            val path = Path()
            path.moveTo(line[0].x, line[0].y)
            for (point in line) path.lineTo(point.x, point.y)
            val stroke = { width: Float ->
                Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)
            }
            drawPath(path, Color.Black.copy(alpha = 0.45f), style = stroke(8.dp.toPx()))
            drawPath(path, accent, style = stroke(5.dp.toPx()))
        }
    }
}

/** Where a painting is on a screen it covers. */
private fun placement(painting: Bitmap, screen: Size): Rect {
    val scale = max(screen.width / painting.width, screen.height / painting.height)
    val size = Size(painting.width * scale, painting.height * scale)
    return Rect(
        Offset((screen.width - size.width) / 2, (screen.height - size.height) / 2),
        size,
    )
}

/** A touch of one of the colors of the painting. */
@Composable
private fun Dab(mix: Mix, number: Int, onClick: () -> Unit) {
    val paint = rememberAngelPaint(Color.hsl(mix.hue.toFloat(), mix.saturation / 100f, 0.5f))
    val label = stringResource(R.string.easel_dab, number)
    Box(
        Modifier.size(44.dp)
            .angelPainted(CircleShape, paint) { 1f }
            .clickable(null, null, onClickLabel = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
    )
}

/** Reads [strokes] while drawing, so that each new one is seen without composing again. */
@Composable
private fun Picture(bitmap: Bitmap, strokes: () -> Int) {
    val image: ImageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    Canvas(Modifier.fillMaxSize()) {
        if (strokes() < 0) return@Canvas
        val place = placement(bitmap, size)
        drawImage(
            image,
            dstOffset = IntOffset(place.left.roundToInt(), place.top.roundToInt()),
            dstSize = IntSize(place.width.roundToInt(), place.height.roundToInt()),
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

private fun hang(context: Context, painting: Bitmap, figure: Bitmap?): Boolean =
    try {
        val manager = context.getSystemService(WallpaperManager::class.java)
        val id = manager?.setBitmap(painting, null, true) ?: 0
        if (id != 0 && figure != null) Figure.keep(context, id, figure)
        id != 0
    } catch (e: IOException) {
        Log.e("AngelStudio", "Could not hang the painting", e)
        false
    }

internal fun save(context: Context, painting: Bitmap, name: String): Boolean {
    val resolver = context.contentResolver
    val row =
        ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "${name}_${System.currentTimeMillis()}.jpg")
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
