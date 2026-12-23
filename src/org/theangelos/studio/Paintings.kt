/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.theangelos.ui.components.AngelText
import org.theangelos.ui.material.angelPainted
import org.theangelos.ui.material.rememberAngelPaint
import org.theangelos.ui.theme.AngelTheme

/** The wallpapers painted for the system by vendor/angel/art. */
internal enum class Painting(
    private val picture: String,
    @StringRes val title: Int,
    /** Set if its eyes move. */
    private val sitter: Sitter? = null,
    val theme: UltraTheme = UltraTheme.LISA,
) {
    LISA("angel_lisa", R.string.painting_lisa),
    LISA_WATCHING("angel_lisa", R.string.painting_lisa_watching, Sitter.LISA),
    LISA_DUSK("angel_lisa_dusk", R.string.painting_lisa_dusk),
    LISA_DUSK_WATCHING("angel_lisa_dusk", R.string.painting_lisa_dusk_watching, Sitter.LISA_DUSK),
    VALLEY("angel_valley", R.string.painting_valley),
    DUSK("angel_dusk", R.string.painting_dusk),
    HARBOUR("angel_harbour", R.string.painting_harbour),
    MORNING("angel_morning", R.string.painting_morning),
    GLASS_BLUE("angel_glass_blue", R.string.ios_wall_blue, theme = UltraTheme.IOS),
    GLASS_DAWN("angel_glass_dawn", R.string.ios_wall_dawn, theme = UltraTheme.IOS),
    GLASS_NIGHT("angel_glass_night", R.string.ios_wall_night, theme = UltraTheme.IOS);

    val file = File("/product/media/angel/wallpapers/$picture.webp")

    fun thumbnail(context: Context): ImageBitmap? {
        if (sitter != null) {
            // Caught looking away, to tell it from the still one.
            val living = sitter.load(context, Bitmap.Config.ARGB_8888) ?: return null
            living.gazeX = -0.9f
            living.gazeY = -0.4f
            val small = Bitmap.createBitmap(270, 600, Bitmap.Config.ARGB_8888)
            living.draw(Canvas(small), 270f, 600f)
            return small.asImageBitmap()
        }
        val options = BitmapFactory.Options().apply { inSampleSize = 4 }
        return BitmapFactory.decodeFile(file.path, options)?.asImageBitmap()
    }

    /** Hangs it on the home and lock screens. Returns whether it worked. */
    fun hang(context: Context): Boolean {
        if (sitter != null) return Sitter.hang(context, sitter)
        return try {
            val manager = context.getSystemService(WallpaperManager::class.java)
            val id = file.inputStream().use { manager?.setStream(it, null, true) ?: 0 }
            // SystemUI cuts the clock around the figure while this is the wallpaper.
            if (id != 0) {
                Figure.note(context, id, picture)
            }
            id != 0
        } catch (e: IOException) {
            Log.e("AngelStudio", "Could not hang $file", e)
            false
        }
    }

    companion object {
        private const val FIRST = 2

        /** The first one of each theme is the one it comes with. */
        fun of(theme: UltraTheme) = entries.first { it.theme == theme }

        /** Whether the wallpaper is one of these, and not something the user brought. */
        fun isHung(context: Context): Boolean {
            val manager = context.getSystemService(WallpaperManager::class.java) ?: return false
            manager.wallpaperInfo?.let { return it.packageName == context.packageName }
            val id = manager.getWallpaperId(WallpaperManager.FLAG_SYSTEM)
            val note =
                Settings.Secure.getString(context.contentResolver, "angel_depth")
                    // The one the system comes with has the first number after the spare one.
                    ?: return id <= FIRST
            return entries.any { note == "$id:${it.picture}" }
        }
    }
}

@Composable
internal fun PaintingRow(theme: UltraTheme) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val paintings = remember { Painting.entries.filter { it.theme == theme && it.file.canRead() } }
    LazyRow(
        Modifier.padding(top = 12.dp),
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (theme == UltraTheme.LISA) item { Commission() }
        items(paintings) { painting ->
            val picture by
                produceState<ImageBitmap?>(null, painting) {
                    value = withContext(Dispatchers.IO) { painting.thumbnail(context) }
                }
            Column(
                Modifier.width(112.dp).clickable(null, null, role = Role.Button) {
                    scope.launch {
                        val hung = withContext(Dispatchers.IO) { painting.hang(context) }
                        val message =
                            when {
                                !hung -> R.string.painting_failed
                                theme == UltraTheme.IOS -> R.string.ios_hung
                                else -> R.string.painting_hung
                            }
                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    }
                },
                Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    Modifier.fillMaxWidth()
                        .height(200.dp)
                        .clip(RoundedCornerShape(if (theme == UltraTheme.IOS) 20.dp else 6.dp))
                        .background(AngelTheme.colors.glass)
                ) {
                    picture?.let {
                        Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                }
                AngelText(
                    stringResource(painting.title),
                    color = AngelTheme.colors.textSecondary,
                    size = 14.sp,
                    maxLines = 2,
                )
            }
        }
    }
}

/** An empty canvas: the user brings the photo and it is painted for them. */
@Composable
private fun Commission() {
    val context = LocalContext.current
    val picker =
        rememberLauncherForActivityResult(PickVisualMedia()) { photo ->
            if (photo != null) {
                context.startActivity(Intent(context, EaselActivity::class.java).setData(photo))
            }
        }
    val paint = rememberAngelPaint(AngelTheme.colors.accent)
    Column(
        Modifier.width(112.dp).clickable(null, null, role = Role.Button) {
            picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
        },
        Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier.fillMaxWidth()
                .height(200.dp)
                .angelPainted(RoundedCornerShape(6.dp), paint) { 1f }
                .padding(12.dp),
            Alignment.Center,
        ) {
            AngelText(
                stringResource(R.string.easel_offer),
                color = paint.ink,
                size = 19.sp,
                align = TextAlign.Center,
                font = AngelTheme.type.display,
            )
        }
        AngelText(
            stringResource(R.string.easel_title),
            color = AngelTheme.colors.textSecondary,
            size = 14.sp,
            maxLines = 2,
        )
    }
}
