/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Bundle
import android.os.IBinder
import android.os.Parcel
import android.provider.DocumentsContract
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import java.io.File
import java.io.IOException
import java.io.OutputStream
import kotlin.math.abs
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.theangelos.ui.components.AngelText
import org.theangelos.ui.glass.angelBackdropSource
import org.theangelos.ui.glass.angelGlass
import org.theangelos.ui.glass.rememberAngelBackdrop
import org.theangelos.ui.theme.AngelTheme

/** Where a screenshot goes as soon as it is taken: to be cut, drawn over, sent, kept or not. */
class ShotActivity : ComponentActivity() {
    private var shot by mutableStateOf<Shot?>(null)
    private var place: Uri? = null
    private var source: IBinder? = null

    /** Whether it has just been taken, and is not from the picture in the corner. */
    private var fresh = false
    private var done = false
    private var away = false

    private val files =
        registerForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { to ->
            away = false
            val shot = shot
            if (to != null && shot != null) {
                lifecycleScope.launch {
                    if (write(to, shot.render())) end { drop() }
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        source = intent.extras?.getBinder(PICTURE)
        fresh = source != null
        place = intent.data
        lifecycleScope.launch {
            val picture = withContext(Dispatchers.IO) { read() }
            if (picture == null) finish() else shot = Shot(picture)
            // Who took it does not wait for long.
            withContext(Dispatchers.IO) { kept() }
        }
        setContent {
            AngelTheme(dark = true) {
                shot?.let { Table(it, fresh, ::pressed) }
            }
        }
    }

    private fun read(): Bitmap? {
        source?.let { from ->
            val data = Parcel.obtain()
            val reply = Parcel.obtain()
            try {
                if (from.transact(IBinder.FIRST_CALL_TRANSACTION, data, reply, 0)) {
                    return Bitmap.CREATOR.createFromParcel(reply)
                }
            } catch (e: Exception) {
                Log.w(TAG, "The picture did not come", e)
            } finally {
                data.recycle()
                reply.recycle()
            }
        }
        return try {
            place?.let {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, it)) { decoder, _, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            }
        } catch (e: IOException) {
            Log.w(TAG, "The picture can't be read", e)
            null
        }
    }

    /** Where it is in the gallery. When it has just been taken it is still being written. */
    @Synchronized
    private fun kept(): Uri? {
        place?.let { return it }
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            if (source?.transact(IBinder.FIRST_CALL_TRANSACTION + 1, data, reply, 0) == true) {
                place = reply.readString()?.let(Uri::parse)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Nobody says where it is", e)
        } finally {
            data.recycle()
            reply.recycle()
        }
        return place
    }

    private suspend fun write(to: Uri, picture: Bitmap): Boolean =
        withContext(Dispatchers.IO) {
            try {
                contentResolver.openOutputStream(to, "wt")?.use { save(picture, it) } != null
            } catch (e: Exception) {
                Log.e(TAG, "It can't be written", e)
                false
            }
        }

    private fun save(picture: Bitmap, to: OutputStream) =
        picture.compress(Bitmap.CompressFormat.PNG, 100, to)

    /** Leaves in the gallery what is seen. */
    private suspend fun keep() {
        val shot = shot ?: return
        if (!shot.changed) return
        val to = withContext(Dispatchers.IO) { kept() } ?: return
        write(to, shot.render())
    }

    private suspend fun drop() {
        withContext(Dispatchers.IO) {
            try {
                kept()?.let { contentResolver.delete(it, null, null) }
            } catch (e: Exception) {
                Log.e(TAG, "It can't be deleted", e)
            }
        }
    }

    /** A copy that other apps can read, also when that of the gallery is no longer there. */
    private suspend fun copy(): Uri? =
        withContext(Dispatchers.IO) {
            val shot = shot ?: return@withContext null
            val folder = File(cacheDir, "shots").apply { mkdirs() }
            folder.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > DAY }
                ?.forEach { it.delete() }
            val file = File(folder, "Screenshot_${System.currentTimeMillis()}.png")
            try {
                file.outputStream().use { save(shot.render(), it) }
                FileProvider.getUriForFile(this@ShotActivity, "$packageName.shots", file)
            } catch (e: IOException) {
                Log.e(TAG, "There is no copy", e)
                null
            }
        }

    private fun end(what: suspend () -> Unit) {
        if (done) return
        done = true
        lifecycleScope.launch {
            what()
            finishAndRemoveTask()
            @Suppress("DEPRECATION") overridePendingTransition(0, android.R.anim.fade_out)
        }
    }

    private fun pressed(what: Way) {
        when (what) {
            Way.CLOSE -> end { if (fresh) drop() }
            Way.PHOTOS -> end { keep() }
            Way.DELETE -> end { drop() }
            Way.COPY ->
                end {
                    copy()?.let {
                        getSystemService(ClipboardManager::class.java)
                            .setPrimaryClip(ClipData.newUri(contentResolver, "Screenshot", it))
                        drop()
                    }
                }
            Way.FILES -> {
                away = true
                files.launch("Screenshot_${System.currentTimeMillis()}.png")
            }
            Way.SHARE ->
                lifecycleScope.launch {
                    val uri = copy() ?: return@launch
                    away = true
                    val send =
                        Intent(Intent.ACTION_SEND)
                            .setType("image/png")
                            .putExtra(Intent.EXTRA_STREAM, uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    send.clipData = ClipData.newRawUri(null, uri)
                    startActivity(Intent.createChooser(send, null))
                }
        }
    }

    override fun onResume() {
        super.onResume()
        away = false
    }

    /** Going home keeps it. */
    override fun onStop() {
        super.onStop()
        if (!away && !isChangingConfigurations) end { keep() }
    }

    private companion object {
        const val TAG = "AngelShot"
        const val PICTURE = "angel_picture"
        const val DAY = 24 * 3600_000L
    }
}

private enum class Way { CLOSE, SHARE, PHOTOS, FILES, COPY, DELETE }

private val Red = Color(0xFFFF4245)
private val Inks =
    listOf(
        0xFF000000, 0xFFFFFFFF, 0xFFFF4245, 0xFFFF9230, 0xFFFFD600, 0xFF30D158, 0xFF0091FF, 0xFFDB34F2,
    ).map { Color(it) }

/** How far from its edge the frame is still held. */
private const val GRIP = 26

@Composable
private fun Table(shot: Shot, fresh: Boolean, onWay: (Way) -> Unit) {
    val density = LocalDensity.current.density
    val picture = remember(shot) { shot.picture.asImageBitmap() }
    val soft =
        remember(shot) {
            Bitmap.createScaledBitmap(shot.picture, 12, 24, true).asImageBitmap()
        }
    val come = remember { Animatable(if (fresh) 0f else 1f) }
    val flash = remember { Animatable(if (fresh) 1f else 0f) }
    var drawing by remember { mutableStateOf(false) }
    var tool by remember { mutableStateOf(Tool.PEN) }
    var ink by remember { mutableStateOf(Red) }
    var menu by remember { mutableStateOf(false) }
    var inks by remember { mutableStateOf(false) }
    var figures by remember { mutableStateOf(false) }
    var line by remember { mutableStateOf<Mark?>(null) }
    val scope = rememberCoroutineScope()
    val backdrop = rememberAngelBackdrop()
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    LaunchedEffect(Unit) {
        if (!fresh) return@LaunchedEffect
        launch { flash.animateTo(0f, tween(420)) }
        come.animateTo(1f, spring(0.86f, 190f))
    }
    BackHandler { if (menu || inks || figures) { menu = false; inks = false; figures = false } else onWay(Way.PHOTOS) }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val wide = constraints.maxWidth.toFloat()
        val tall = constraints.maxHeight.toFloat()
        // Where the whole picture is when nothing is cut from it.
        val room =
            Rect(24 * density, 145 * density, wide - 24 * density, tall - 137 * density)
        fun frame(cut: RectF): Rect {
            val scale = min(room.width / cut.width(), room.height / cut.height())
            val size = Size(cut.width() * scale, cut.height() * scale)
            return Rect(Offset(room.center.x - size.width / 2, room.center.y - size.height / 2), size)
        }
        /** What is cut as it was when it was last let go, which is what fills the table. */
        var set by remember(shot) { mutableStateOf(RectF(shot.cut)) }
        val settle = remember { Animatable(1f) }
        var from by remember { mutableStateOf(RectF(shot.cut)) }
        fun seen(): RectF {
            val t = settle.value
            fun mix(a: Float, b: Float) = a + (b - a) * t
            return RectF(
                mix(from.left, set.left), mix(from.top, set.top), mix(from.right, set.right), mix(from.bottom, set.bottom),
            )
        }
        fun rest() {
            from = seen()
            set = RectF(shot.cut)
            scope.launch {
                settle.snapTo(0f)
                settle.animateTo(1f, spring(1f, 260f))
            }
        }
        var cutting by remember { mutableStateOf(false) }
        LaunchedEffect(shot.cut, cutting) { if (!cutting && set != shot.cut) rest() }

        Canvas(
            Modifier.fillMaxSize()
                .angelBackdropSource(backdrop)
                .pointerInput(shot) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        if (menu || inks || figures) return@awaitEachGesture
                        val view = RectF(set)
                        val place = frame(view)
                        val scale = place.width / view.width()
                        fun at(p: Offset) =
                            Offset((p.x - place.left) / scale + view.left, (p.y - place.top) / scale + view.top)
                        val grip = GRIP * density
                        val p = down.position
                        if (!place.inflate(grip).contains(p)) return@awaitEachGesture
                        val left = abs(p.x - place.left) < grip
                        val right = !left && abs(p.x - place.right) < grip
                        val top = abs(p.y - place.top) < grip
                        val bottom = !top && abs(p.y - place.bottom) < grip
                        if (left || right || top || bottom) {
                            val old = RectF(shot.cut)
                            var moved = false
                            val least = 60 * density / scale
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull() ?: break
                                if (!change.pressed) break
                                val by = (change.position - p) / scale
                                if (!moved && by.getDistance() * scale > 4 * density) {
                                    moved = true
                                    cutting = true
                                    shot.remember()
                                }
                                if (moved) {
                                    val next = RectF(old)
                                    if (left) next.left = (old.left + by.x).coerceIn(0f, old.right - least)
                                    if (right) next.right = (old.right + by.x).coerceIn(old.left + least, shot.whole.right)
                                    if (top) next.top = (old.top + by.y).coerceIn(0f, old.bottom - least)
                                    if (bottom) next.bottom = (old.bottom + by.y).coerceIn(old.top + least, shot.whole.bottom)
                                    shot.cut = next
                                }
                                change.consume()
                            }
                            cutting = false
                            return@awaitEachGesture
                        }
                        if (!drawing) return@awaitEachGesture
                        val start = at(p)
                        val reach = 12 * density / scale
                        val held = shot.marks.lastOrNull { it.figure != Outline.NONE && it.touches(start, reach) }
                        shot.remember()
                        if (held != null && tool != Tool.ERASER) {
                            // The figures go where they are taken.
                            val others = shot.marks - held
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull() ?: break
                                if (!change.pressed) break
                                shot.marks = others + held.moved(at(change.position) - start)
                                change.consume()
                            }
                            return@awaitEachGesture
                        }
                        val points = mutableListOf(start)
                        if (tool == Tool.ERASER) shot.marks = shot.marks.filterNot { it.touches(start, reach) }
                        else line = Mark(tool, ink.toArgb(), points.toList())
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull() ?: break
                            if (!change.pressed) break
                            val now = at(change.position)
                            if (tool == Tool.ERASER) {
                                shot.marks = shot.marks.filterNot { it.touches(now, reach) }
                            } else {
                                change.historical.forEach { points += at(it.position) }
                                points += now
                                line = Mark(tool, ink.toArgb(), points.toList())
                            }
                            change.consume()
                        }
                        line?.let { shot.marks = shot.marks + it }
                        line = null
                    }
                }
        ) {
            val t = come.value
            // The table has what is in the picture, out of focus and almost in the dark.
            drawImage(
                soft,
                dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()),
                filterQuality = androidx.compose.ui.graphics.FilterQuality.High,
            )
            drawRect(Color(0xE60B0B12))
            val view = seen()
            val rest = frame(view)
            // It begins as large as the screen.
            val now =
                Rect(rest.left * t, rest.top * t, wide + (rest.right - wide) * t, tall + (rest.bottom - tall) * t)
            val scale = now.width / view.width()
            fun spot(x: Float, y: Float) = Offset(now.left + (x - view.left) * scale, now.top + (y - view.top) * scale)
            val cut = Rect(spot(shot.cut.left, shot.cut.top), spot(shot.cut.right, shot.cut.bottom))
            val corner = if (shot.cut == shot.whole) 21 * density * t.coerceIn(0f, 1f) else 0f
            val inside = Path().apply { addRoundRect(RoundRect(cut, CornerRadius(corner))) }
            fun content() {
                val origin = spot(0f, 0f)
                drawImage(
                    picture,
                    dstOffset = androidx.compose.ui.unit.IntOffset(origin.x.toInt(), origin.y.toInt()),
                    dstSize =
                        androidx.compose.ui.unit.IntSize(
                            (shot.whole.width() * scale + 0.5f).toInt(), (shot.whole.height() * scale + 0.5f).toInt(),
                        ),
                    filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium,
                )
                drawIntoCanvas {
                    val canvas = it.nativeCanvas
                    canvas.save()
                    canvas.translate(origin.x, origin.y)
                    canvas.scale(scale, scale)
                    shot.marks.forEach { mark -> shot.draw(canvas, mark, paint) }
                    line?.let { mark -> shot.draw(canvas, mark, paint) }
                    canvas.restore()
                }
            }
            if (shot.cut != view) {
                // What is being cut away is still seen, without light.
                content()
                drawRect(Color.Black.copy(alpha = 0.62f), now.topLeft, now.size)
            }
            clipPath(inside) { content() }
            handles(cut, corner, t)
            if (flash.value > 0f) drawRect(Color.White.copy(alpha = flash.value))
        }

        val here = come.value.coerceIn(0f, 1f)
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = ((here - 0.4f) / 0.6f).coerceIn(0f, 1f) }) {
            val top = 72.dp
            Row(Modifier.padding(start = 22.dp, top = top), Arrangement.spacedBy(12.dp)) {
                Disc(stringResource(R.string.shot_close), { onWay(Way.CLOSE) }) {
                    PageMark(PageSign.CROSS, Color.White, Modifier.size(24.dp))
                }
                AnimatedVisibility(
                    shot.canUndo || shot.canRedo,
                    enter = fadeIn() + scaleIn(initialScale = 0.7f),
                    exit = fadeOut() + scaleOut(targetScale = 0.7f),
                ) {
                    Pill {
                        Part(stringResource(R.string.shot_undo), shot.canUndo, shot::undo) {
                            PageMark(PageSign.UNDO, it)
                        }
                        Part(stringResource(R.string.shot_redo), shot.canRedo, shot::redo) {
                            PageMark(PageSign.UNDO, it, Modifier.graphicsLayer { scaleX = -1f })
                        }
                    }
                }
            }
            Row(Modifier.align(Alignment.TopEnd).padding(end = 22.dp, top = top), Arrangement.spacedBy(12.dp)) {
                Pill {
                    Part(stringResource(R.string.shot_draw), true, { drawing = !drawing }) { Nib(drawing) }
                    Part(stringResource(R.string.shot_share), true, { onWay(Way.SHARE) }) {
                        PageMark(PageSign.SHARE, it, Modifier.size(23.dp))
                    }
                }
                Box(
                    Modifier.size(44.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable(role = Role.Button) { menu = true },
                    Alignment.Center,
                ) {
                    PageMark(PageSign.TICK, Color.Black, Modifier.size(24.dp))
                }
            }
            AnimatedVisibility(
                drawing,
                Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically(spring(0.82f, 320f)) { it },
                exit = slideOutVertically(spring(1f, 420f)) { it },
            ) {
                Dock(wide / density, tool, ink) {
                    Tools(tool, ink, { tool = it }, { inks = true }, { figures = true })
                }
            }
            if (menu || inks || figures) {
                Box(
                    Modifier.fillMaxSize()
                        .clickable(null, null) { menu = false; inks = false; figures = false }
                )
            }
            Pop(menu, Modifier.align(Alignment.TopEnd).padding(end = 20.dp, top = top - 4.dp), TransformOrigin(0.92f, 0.06f)) {
                Column(
                    Modifier.width(256.dp)
                        .angelGlass(backdrop, 34.dp, tint = Color(0x8C2A2B36))
                        .padding(vertical = 12.dp)
                ) {
                    Line(R.string.shot_photos, ShotSign.PHOTOS) { menu = false; onWay(Way.PHOTOS) }
                    Line(R.string.shot_files, ShotSign.FILES) { menu = false; onWay(Way.FILES) }
                    Spacer(Modifier.height(22.dp))
                    Line(R.string.shot_copy, ShotSign.COPY, Red) { menu = false; onWay(Way.COPY) }
                    Line(R.string.shot_delete, ShotSign.BIN, Red) { menu = false; onWay(Way.DELETE) }
                }
            }
            Pop(
                inks,
                Modifier.align(Alignment.BottomEnd).padding(end = 38.dp, bottom = 122.dp),
                TransformOrigin(0.72f, 1f),
            ) {
                Column(
                    Modifier.angelGlass(backdrop, 30.dp, tint = Color(0x8C2A2B36)).padding(16.dp),
                    Arrangement.spacedBy(14.dp),
                ) {
                    for (row in Inks.chunked(4)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            for (one in row) {
                                Box(
                                    Modifier.size(38.dp)
                                        .border(2.5.dp, if (one == ink) Color.White else Color.Transparent, CircleShape)
                                        .padding(if (one == ink) 5.dp else 0.dp)
                                        .clip(CircleShape)
                                        .background(one)
                                        .border(0.7.dp, Color.White.copy(alpha = 0.3f), CircleShape)
                                        .clickable { ink = one; inks = false }
                                )
                            }
                        }
                    }
                }
            }
            Pop(
                figures,
                Modifier.align(Alignment.BottomEnd).padding(end = 38.dp, bottom = 122.dp),
                TransformOrigin(0.92f, 1f),
            ) {
                Row(
                    Modifier.angelGlass(backdrop, 30.dp, tint = Color(0x8C2A2B36)).padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    for (one in listOf(Outline.SQUARE, Outline.CIRCLE, Outline.ARROW)) {
                        Box(
                            Modifier.size(52.dp)
                                .clip(CircleShape)
                                .clickable {
                                    figures = false
                                    shot.remember()
                                    val middle = Offset(shot.cut.centerX(), shot.cut.centerY())
                                    val half = min(shot.cut.width(), shot.cut.height()) * 0.18f
                                    shot.marks =
                                        shot.marks +
                                            Mark(
                                                Tool.PEN, ink.toArgb(),
                                                listOf(middle + Offset(-half, half), middle + Offset(half, -half)), one,
                                            )
                                },
                            Alignment.Center,
                        ) {
                            Canvas(Modifier.size(24.dp)) { outline(one) }
                        }
                    }
                }
            }
        }
    }
}

/** The corners and the middles of the edges, from where it is cut. */
private fun DrawScope.handles(cut: Rect, corner: Float, alpha: Float) {
    val d = density
    val gap = 3 * d
    val out = cut.inflate(gap)
    val r = corner + gap
    val white = Color.White.copy(alpha = alpha.coerceIn(0f, 1f))
    val stroke = Stroke(2 * d, cap = StrokeCap.Round)
    val arm = 14 * d
    val turns = listOf(out.topLeft to 180f, out.topRight to 270f, out.bottomRight to 0f, out.bottomLeft to 90f)
    for ((point, turn) in turns) {
        val x = if (point.x == out.left) 1 else -1
        val y = if (point.y == out.top) 1 else -1
        drawArc(
            white, turn, 90f, false,
            Offset(if (x > 0) point.x else point.x - 2 * r, if (y > 0) point.y else point.y - 2 * r), Size(2 * r, 2 * r),
            style = stroke,
        )
        drawLine(white, Offset(point.x + x * r, point.y), Offset(point.x + x * (r + arm), point.y), 2 * d, StrokeCap.Round)
        drawLine(white, Offset(point.x, point.y + y * r), Offset(point.x, point.y + y * (r + arm)), 2 * d, StrokeCap.Round)
    }
    val half = 17 * d
    for (y in listOf(out.top, out.bottom)) {
        drawLine(white, Offset(out.center.x - half, y), Offset(out.center.x + half, y), 2 * d, StrokeCap.Round)
    }
    for (x in listOf(out.left, out.right)) {
        drawLine(white, Offset(x, out.center.y - half), Offset(x, out.center.y + half), 2 * d, StrokeCap.Round)
    }
}

private val Dim = Color(0x24FFFFFF)
private val Edge = Color(0x33FFFFFF)

@Composable
private fun Disc(name: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.size(44.dp)
            .clip(CircleShape)
            .background(Dim)
            .border(0.7.dp, Edge, CircleShape)
            .semantics { contentDescription = name }
            .clickable(role = Role.Button, onClick = onClick),
        Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun Pill(content: @Composable () -> Unit) {
    Row(
        Modifier.width(106.dp).height(44.dp).clip(CircleShape).background(Dim).border(0.7.dp, Edge, CircleShape)
    ) {
        content()
    }
}

@Composable
private fun Part(name: String, enabled: Boolean, onClick: () -> Unit, content: @Composable (Color) -> Unit) {
    Box(
        Modifier.width(53.dp)
            .height(44.dp)
            .semantics { contentDescription = name }
            .clickable(enabled, role = Role.Button, onClick = onClick),
        Alignment.Center,
    ) {
        content(Color.White.copy(alpha = if (enabled) 1f else 0.36f))
    }
}

/** The tip of a pen in a circle, that is full while drawing. */
@Composable
private fun Nib(on: Boolean) {
    Canvas(Modifier.size(25.dp)) {
        val u = size.width / 25
        if (on) drawCircle(Color.White) else drawCircle(Color.White, 11.4f * u, style = Stroke(1.9f * u))
        val tip =
            Path().apply {
                moveTo(12.5f * u, 5.6f * u)
                lineTo(7.8f * u, 17.4f * u)
                moveTo(12.5f * u, 5.6f * u)
                lineTo(17.2f * u, 17.4f * u)
                moveTo(9.4f * u, 13.6f * u)
                lineTo(15.6f * u, 13.6f * u)
            }
        drawPath(tip, if (on) Color.Black else Color.White, style = Stroke(1.9f * u, cap = StrokeCap.Round))
    }
}

@Composable
private fun Pop(shown: Boolean, modifier: Modifier, from: TransformOrigin, content: @Composable () -> Unit) {
    AnimatedVisibility(
        shown,
        modifier,
        enter = fadeIn(tween(140)) + scaleIn(spring(0.78f, 420f), 0.2f, from),
        exit = fadeOut(tween(160)) + scaleOut(spring(1f, 520f), 0.2f, from),
    ) {
        content()
    }
}

private enum class ShotSign { PHOTOS, FILES, COPY, BIN }

@Composable
private fun Line(name: Int, sign: ShotSign, color: Color = Color.White, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 28.dp, end = 18.dp)
            .height(47.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(24.dp)) { mark(sign, color) }
        AngelText(stringResource(name), Modifier.padding(start = 16.dp), color, 17.sp)
    }
}

private fun DrawScope.mark(sign: ShotSign, color: Color) {
    val u = size.width / 24
    val thin = 1.8f * u
    fun line(vararg at: Float) {
        for (i in 0..at.size - 4 step 2) {
            drawLine(color, Offset(at[i] * u, at[i + 1] * u), Offset(at[i + 2] * u, at[i + 3] * u), thin, StrokeCap.Round)
        }
    }
    fun box(l: Float, t: Float, r: Float, b: Float, round: Float) =
        drawRoundRect(
            color, Offset(l * u, t * u), Size((r - l) * u, (b - t) * u), CornerRadius(round * u), Stroke(thin),
        )
    when (sign) {
        ShotSign.PHOTOS -> {
            line(8f, 7f, 5.5f, 7f)
            line(4f, 8.5f, 4f, 19f)
            line(5.5f, 20.5f, 18.5f, 20.5f)
            line(20f, 19f, 20f, 8.5f)
            line(18.5f, 7f, 16f, 7f)
            line(12f, 3f, 12f, 15f)
            line(8.4f, 11.6f, 12f, 15.2f, 15.6f, 11.6f)
        }
        ShotSign.FILES -> {
            box(2.6f, 6.4f, 21.4f, 19.6f, 2.6f)
            line(3f, 7f, 3f, 5f, 9f, 5f, 10.6f, 6.6f)
            line(3f, 10.4f, 21f, 10.4f)
        }
        ShotSign.COPY -> {
            box(8.4f, 2.8f, 20f, 17f, 2.4f)
            line(4.4f, 7.6f, 4.4f, 21.2f, 15f, 21.2f)
            line(14.2f, 7f, 14.2f, 12.8f)
            line(11.3f, 9.9f, 17.1f, 9.9f)
        }
        ShotSign.BIN -> {
            line(4f, 6f, 20f, 6f)
            line(9.4f, 6f, 9.4f, 3.4f, 14.6f, 3.4f, 14.6f, 6f)
            line(5.8f, 6f, 6.8f, 20.6f, 17.2f, 20.6f, 18.2f, 6f)
            line(9.8f, 10f, 10f, 17f)
            line(14.2f, 10f, 14f, 17f)
        }
    }
}

private fun DrawScope.outline(one: Outline) {
    val stroke = Stroke(2 * density, cap = StrokeCap.Round)
    val inset = 2.5f * density
    val room = Size(size.width - 2 * inset, size.height - 2 * inset)
    when (one) {
        Outline.SQUARE -> drawRoundRect(Color.White, Offset(inset, inset), room, CornerRadius(3 * density), stroke)
        Outline.CIRCLE -> drawOval(Color.White, Offset(inset, inset), room, style = stroke)
        else -> {
            val a = Offset(inset, size.height - inset)
            val b = Offset(size.width - inset, inset)
            drawLine(Color.White, a, b, stroke.width, StrokeCap.Round)
            drawLine(Color.White, b, b + Offset(-10 * density, 0f), stroke.width, StrokeCap.Round)
            drawLine(Color.White, b, b + Offset(0f, 10 * density), stroke.width, StrokeCap.Round)
        }
    }
}

/**
 * Holds the tools. Taken to a side they fold into a disc with the one in use, which can be left at
 * either corner, and touching it brings them back.
 */
@Composable
private fun Dock(wide: Float, tool: Tool, ink: Color, tools: @Composable () -> Unit) {
    // The middle of it, in dp from that of the screen, and how folded it is.
    val place = remember { Animatable(0f) }
    val lift = remember { Animatable(0f) }
    val fold = remember { Animatable(0f) }
    var side by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    val corner = wide / 2 - 57
    fun settle(to: Int) {
        side = to
        scope.launch { place.animateTo(to * corner, spring(0.78f, 300f)) }
        scope.launch { lift.animateTo(0f, spring(0.78f, 300f)) }
        scope.launch { fold.animateTo(if (to == 0) 0f else 1f, spring(0.86f, 320f)) }
    }
    val f = fold.value.coerceIn(0f, 1f)
    val width = wide - 76 + (DISC - (wide - 76)) * f
    val height = 94 + (DISC - 94) * f
    Box(Modifier.fillMaxWidth().height(200.dp)) {
        Box(
            Modifier.align(Alignment.BottomCenter)
                .offset(place.value.dp, (lift.value - 18 - 4 * f).dp)
                .size(width.dp, height.dp)
                .clip(RoundedCornerShape((42 + (DISC / 2 - 42) * f).dp))
                .background(Color(0xF02B2B33))
                .border(0.7.dp, Edge, RoundedCornerShape((42 + (DISC / 2 - 42) * f).dp))
                .pointerInput(corner) {
                    var from = 0f
                    detectDragGestures(
                        onDragStart = { from = place.value },
                        onDragCancel = { settle(side) },
                        onDragEnd = {
                            val way = place.value - from
                            settle(
                                when {
                                    side == 0 && abs(way) > 70 -> if (way > 0) 1 else -1
                                    side == 0 -> 0
                                    // Left in the middle it opens there.
                                    abs(place.value) < corner * 0.4f -> 0
                                    else -> if (place.value > 0) 1 else -1
                                }
                            )
                        },
                    ) { change, by ->
                        change.consume()
                        scope.launch {
                            place.snapTo((place.value + by.x / density).coerceIn(-corner - 20, corner + 20))
                            lift.snapTo((lift.value + by.y / density).coerceIn(-70f, 14f))
                        }
                        val folds = side != 0 || abs(place.value - from) > 40
                        if (folds != (fold.targetValue == 1f)) {
                            scope.launch { fold.animateTo(if (folds) 1f else 0f, spring(0.86f, 320f)) }
                        }
                    }
                }
        ) {
            if (f < 0.6f) {
                Box(
                    Modifier.align(Alignment.Center)
                        .requiredSize((wide - 76).dp, 94.dp)
                        .graphicsLayer { alpha = 1 - f / 0.6f }
                ) {
                    tools()
                }
            }
            if (f > 0.4f) {
                Canvas(
                    Modifier.fillMaxSize()
                        .graphicsLayer { alpha = (f - 0.4f) / 0.6f }
                        .semantics { contentDescription = tool.name }
                        .clickable(null, null, role = Role.Button) { settle(0) }
                ) {
                    body(tool, 16.dp.toPx(), if (tool == Tool.ERASER) Color(0xFFF08FA0) else ink)
                }
            }
        }
    }
}

/** How wide the tools are once folded, in dp. */
private const val DISC = 68f

@Composable
private fun Tools(tool: Tool, ink: Color, onTool: (Tool) -> Unit, onInk: () -> Unit, onMore: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.align(Alignment.TopCenter)
                .padding(top = 5.dp)
                .size(28.dp, 4.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.22f))
        )
        Row(Modifier.fillMaxSize().padding(start = 34.dp, end = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), Arrangement.SpaceBetween) {
                for (one in Tool.entries) {
                    val low by animateDpAsState(if (one == tool) 22.dp else 34.dp, spring(0.7f, 420f), label = "tool")
                    Canvas(
                        Modifier.width(26.dp)
                            .height(94.dp)
                            .semantics { contentDescription = one.name }
                            .clickable(null, null, role = Role.Button) { onTool(one) }
                    ) {
                        body(one, low.toPx(), if (one == Tool.ERASER) Color(0xFFF08FA0) else ink)
                    }
                }
            }
            Spacer(Modifier.width(26.dp))
            Canvas(Modifier.size(30.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onInk)) {
                drawCircle(
                    Brush.sweepGradient(
                        listOf(0xFFFF4245, 0xFFFFD600, 0xFF30D158, 0xFF3CD3FE, 0xFF6D7CFF, 0xFFDB34F2, 0xFFFF4245)
                            .map { Color(it) }
                    ),
                    size.minDimension / 2 - 1.5f * density,
                    style = Stroke(3 * density),
                )
                drawCircle(ink, size.minDimension / 2 - 5 * density)
            }
            Spacer(Modifier.width(9.dp))
            Box(
                Modifier.size(28.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.2f))
                    .semantics { contentDescription = "+" }
                    .clickable(role = Role.Button, onClick = onMore),
                Alignment.Center,
            ) {
                PageMark(PageSign.PLUS, Color.White, Modifier.size(15.dp))
            }
        }
    }
}

/** One of the things to draw with, standing, that goes on under the edge. */
private fun DrawScope.body(tool: Tool, low: Float, ink: Color) {
    val d = density
    val x = size.width / 2
    val half = (if (tool == Tool.LINER) 9 else 10) * d
    val shade =
        Brush.horizontalGradient(
            listOf(Color(0xFF101013), Color(0xFF3A3A40), Color(0xFF17171A)), x - half, x + half,
        )
    val shoulder = low + 30 * d
    drawRect(shade, Offset(x - half, shoulder), Size(2 * half, size.height))
    fun cone(top: Float, wide: Float, brush: Brush) =
        drawPath(
            Path().apply {
                moveTo(x - half, shoulder)
                lineTo(x - wide, top)
                lineTo(x + wide, top)
                lineTo(x + half, shoulder)
                close()
            },
            brush,
        )
    when (tool) {
        Tool.PEN -> {
            cone(low + 4 * d, 1.6f * d, shade)
            drawLine(ink, Offset(x, low), Offset(x, low + 7 * d), 3 * d, StrokeCap.Round)
        }
        Tool.LINER -> {
            cone(low + 14 * d, 3.2f * d, shade)
            drawLine(ink, Offset(x, low + 5 * d), Offset(x, low + 14 * d), 2.4f * d, StrokeCap.Round)
        }
        Tool.MARKER -> {
            cone(low + 15 * d, 6 * d, shade)
            drawPath(
                Path().apply {
                    moveTo(x - 5 * d, low + 15 * d)
                    lineTo(x - 5 * d, low + 6 * d)
                    lineTo(x + 5 * d, low)
                    lineTo(x + 5 * d, low + 15 * d)
                    close()
                },
                ink,
            )
            drawRect(ink, Offset(x - half, shoulder + 12 * d), Size(2 * half, 5 * d))
        }
        Tool.ERASER -> {
            drawRect(Color(0xFF9A9AA2), Offset(x - half, low + 18 * d), Size(2 * half, 12 * d))
            drawRoundRect(ink, Offset(x - half, low), Size(2 * half, 20 * d), CornerRadius(4 * d))
        }
        Tool.PENCIL -> {
            cone(low, 0.8f * d, Brush.verticalGradient(listOf(ink, ink, Color(0xFFD9B48A)), low, low + 12 * d))
            for (i in 0..2) {
                rotate(-24f, Offset(x, shoulder)) {
                    drawLine(
                        Color.White.copy(alpha = 0.10f), Offset(x - half, shoulder + (6 + i * 7) * d),
                        Offset(x + half, shoulder + (6 + i * 7) * d), d,
                    )
                }
            }
        }
    }
}
