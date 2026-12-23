/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.core.content.edit
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.theangelos.ui.components.AngelButton
import org.theangelos.ui.components.AngelChoice
import org.theangelos.ui.components.AngelText
import org.theangelos.ui.glass.angelSurface
import org.theangelos.ui.material.angelPainted
import org.theangelos.ui.material.rememberAngelPaint
import org.theangelos.ui.shape.AngelCapsule
import org.theangelos.ui.theme.AngelPigments
import org.theangelos.ui.theme.AngelTheme

/**
 * A look turned into a picture to send to someone. Opened with a picture, it does the opposite and
 * offers the look that is in it.
 */
class PlateActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val picture = intent.data
        setContent {
            AngelTheme { if (picture == null) Signing() else Unwrapping(picture, ::finish) }
        }
    }
}

@Composable
private fun Signing() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preferences =
        remember(context) { context.getSharedPreferences("studio", Context.MODE_PRIVATE) }
    var author by rememberSaveable { mutableStateOf(preferences.getString(KEY_AUTHOR, "")!!) }
    val style = AngelTheme.style
    val signed = remember(style, author) { Signed(style, author) }
    val layer = rememberGraphicsLayer()
    var busy by remember { mutableStateOf(false) }

    fun use(action: suspend (Bitmap) -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            // The layer is on the graphics card, where it cannot be compressed.
            val picture = layer.toImageBitmap().asAndroidBitmap()
            action(picture.copy(Bitmap.Config.ARGB_8888, false))
            busy = false
        }
    }

    Page(stringResource(R.string.plate_title), stringResource(R.string.plate_summary)) {
        Plate(signed, layer)
        SignatureField(author) {
            author = it.take(24)
            preferences.edit { putString(KEY_AUTHOR, author) }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            AngelChoice(
                stringResource(R.string.easel_save),
                false,
                {
                    use { picture ->
                        val saved =
                            withContext(Dispatchers.IO) { save(context, picture, "angel_look") }
                        val text = if (saved) R.string.easel_saved else R.string.painting_failed
                        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
                    }
                },
                Modifier.weight(1f),
            )
            AngelButton(
                stringResource(R.string.plate_send),
                {
                    use { picture ->
                        val uri = withContext(Dispatchers.IO) { wrap(context, picture) }
                        if (uri != null) send(context, uri)
                    }
                },
                Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun Unwrapping(picture: Uri, onFinished: () -> Unit) {
    val context = LocalContext.current
    val model = remember { StudioModel(context) }
    var signed by remember { mutableStateOf<Signed?>(null) }
    LaunchedEffect(picture) {
        signed = withContext(Dispatchers.Default) { PlateCode.find(context, picture) }
        if (signed == null) {
            Toast.makeText(context, R.string.plate_missing, Toast.LENGTH_LONG).show()
            onFinished()
        }
    }
    val found = signed
    if (found == null) {
        Box(Modifier.fillMaxSize().background(AngelTheme.colors.canvas))
        return
    }
    val summary =
        if (found.author.isBlank()) stringResource(R.string.plate_found)
        else stringResource(R.string.plate_found_by, found.author)
    Page(stringResource(R.string.plate_received), summary) {
        Plate(found, rememberGraphicsLayer())
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            AngelChoice(
                stringResource(R.string.bench_keep),
                false,
                {
                    model.keep(found.look)
                    onFinished()
                },
                Modifier.weight(1f),
            )
            AngelButton(
                stringResource(R.string.plate_wear),
                {
                    model.replace(found.look)
                    onFinished()
                },
                Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun Page(title: String, summary: String, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize()
            .background(AngelTheme.colors.canvas)
            .statusBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(20.dp),
        Arrangement.spacedBy(16.dp),
    ) {
        Title(title)
        AngelText(summary, color = AngelTheme.colors.textSecondary, size = 16.sp)
        content()
    }
}

@Composable
private fun SignatureField(author: String, onChange: (String) -> Unit) {
    val colors = AngelTheme.colors
    val hint = stringResource(R.string.plate_sign)
    BasicTextField(
        author,
        onChange,
        Modifier.fillMaxWidth(),
        textStyle =
            TextStyle(
                color = colors.textPrimary,
                fontSize = 16.sp,
                fontFamily = AngelTheme.type.text,
            ),
        singleLine = true,
        cursorBrush = SolidColor(colors.accent),
        decorationBox = { field ->
            Box(
                Modifier.angelSurface(AngelCapsule, colors.glass)
                    .heightIn(min = 52.dp)
                    .padding(horizontal = 22.dp),
                Alignment.CenterStart,
            ) {
                if (author.isEmpty()) AngelText(hint, color = colors.textSecondary, size = 16.sp)
                field()
            }
        },
    )
}

/**
 * The plate itself, recorded in [layer]. It is always laid out at the same size, whatever the
 * screen is, and only then made to fit.
 */
@Composable
private fun Plate(signed: Signed, layer: GraphicsLayer) {
    val description = stringResource(R.string.plate_title)
    CompositionLocalProvider(LocalDensity provides Density(3f)) {
        Box(
            Modifier.fillMaxWidth()
                .clearAndSetSemantics { contentDescription = description }
                .layout { measurable, constraints ->
                    val scale = constraints.maxWidth / WIDTH.toFloat()
                    val plate = measurable.measure(Constraints.fixed(WIDTH, HEIGHT))
                    layout(constraints.maxWidth, (HEIGHT * scale).roundToInt()) {
                        plate.placeWithLayer(0, 0) {
                            scaleX = scale
                            scaleY = scale
                            transformOrigin = TransformOrigin(0f, 0f)
                        }
                    }
                }
                .drawWithContent {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                }
        ) {
            AngelTheme(signed.look) { PlateContent(signed) }
        }
    }
}

@Composable
private fun PlateContent(signed: Signed) {
    // Always gilded, and always with a dark code on light paint, whatever the look is.
    val gold = rememberAngelPaint(AngelPigments.Ochre)
    val code = remember(signed) { PlateCode.draw(signed, CodeInk.toArgb())?.asImageBitmap() }
    Box(Modifier.fillMaxSize().angelPainted(RoundedCornerShape(0), gold) { 1f }.padding(14.dp)) {
        Column(
            Modifier.fillMaxSize().background(AngelTheme.colors.canvas).padding(14.dp),
            Arrangement.spacedBy(14.dp),
        ) {
            StudioPreview(Modifier.fillMaxWidth().weight(1f))
            Row(
                Modifier.fillMaxWidth().height(CODE.dp),
                Arrangement.spacedBy(14.dp),
            ) {
                Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.SpaceBetween) {
                    Column {
                        AngelText(
                            "The Angel OS",
                            size = 24.sp,
                            weight = FontWeight.Bold,
                            font = AngelTheme.type.display,
                            maxLines = 2,
                        )
                        AngelText(
                            if (signed.author.isBlank()) stringResource(R.string.plate_anonymous)
                            else stringResource(R.string.plate_by, signed.author.trim()),
                            color = AngelTheme.colors.textSecondary,
                            size = 15.sp,
                            maxLines = 2,
                        )
                    }
                    AngelText(
                        stringResource(R.string.plate_hint),
                        color = AngelTheme.colors.textSecondary,
                        size = 12.sp,
                    )
                }
                Box(
                    Modifier.size(CODE.dp).background(AngelPigments.Chalk, RoundedCornerShape(6.dp)),
                    Alignment.Center,
                ) {
                    if (code != null) {
                        // Whole pixels for each module, with the clear margin that readers need.
                        val module = (CODE * 3) / (code.width + 6)
                        Image(
                            code,
                            null,
                            Modifier.size((code.width * module / 3f).dp),
                            contentScale = ContentScale.FillBounds,
                            filterQuality = FilterQuality.None,
                        )
                    }
                }
            }
        }
    }
}

/** Leaves the picture where other apps can be allowed to read it. */
private fun wrap(context: Context, picture: Bitmap): Uri? =
    try {
        val folder = File(context.cacheDir, "plates")
        folder.mkdirs()
        val file = File(folder, "angel_look.png")
        val written =
            file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (!written) throw IOException("The plate could not be written")
        FileProvider.getUriForFile(context, "org.theangelos.studio.plates", file)
    } catch (e: IOException) {
        Log.e("AngelStudio", "Could not wrap the plate", e)
        null
    }

private fun send(context: Context, plate: Uri) {
    val intent =
        Intent(Intent.ACTION_SEND)
            .setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, plate)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    // The grant follows the clip, also for the preview of the share sheet.
    intent.clipData = ClipData.newRawUri(null, plate)
    context.startActivity(Intent.createChooser(intent, null))
}

private const val KEY_AUTHOR = "author"
/** In pixels. No taller than what messaging apps leave alone. */
private const val WIDTH = 1080
private const val HEIGHT = 1560
/** The side of the code, in dp of the plate. */
private const val CODE = 156
private val CodeInk = Color(0xFF17130E)
