/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.widget.RemoteViews
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** The sky of the first city in a square. For the home screen of the iOS UltraTheme. */
class WeatherWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        show(context, manager, ids)
        val almanac = Almanac.of(context)
        val city = almanac.cities.firstOrNull() ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.Main).launch {
            // It shows itself again when it knows.
            withTimeoutOrNull(9_000) { almanac.look(city) }
            pending.finish()
        }
    }

    companion object {
        private const val SIDE = 304

        internal fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, WeatherWidget::class.java))
            if (ids.isNotEmpty()) show(context, manager, ids)
        }

        private fun show(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val almanac = Almanac.of(context)
            val city = almanac.cities.firstOrNull()
            val sky = city?.let { almanac.skies[it.key] }
            val views = RemoteViews(context.packageName, R.layout.widget_weather)
            views.setImageViewBitmap(R.id.sky, ground(sky))
            views.setTextViewText(R.id.city, city?.name ?: context.getString(R.string.weather))
            views.setTextViewText(R.id.degrees, if (sky == null) "--" else skyDegrees(sky.degrees))
            if (sky != null) {
                views.setImageViewBitmap(R.id.picture, picture(sky))
                views.setTextViewText(R.id.says, context.getString(skyName(sky.code, sky.day)))
                val today = sky.days.first()
                views.setTextViewText(
                    R.id.range,
                    context.getString(R.string.weather_range, skyDegrees(today.high), skyDegrees(today.low)),
                )
            } else {
                views.setImageViewBitmap(R.id.picture, null)
                views.setTextViewText(
                    R.id.says,
                    if (city == null) context.getString(R.string.weather_search) else "",
                )
                views.setTextViewText(R.id.range, "")
            }
            views.setOnClickPendingIntent(
                android.R.id.background,
                PendingIntent.getActivity(
                    context,
                    0,
                    Intent(context, WeatherActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            manager.updateAppWidget(ids, views)
        }

        private fun ground(sky: Sky?): Bitmap {
            val image = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)
            val colors = skyColors(sky).map { it.toArgb() }.toIntArray()
            val paint =
                Paint().apply {
                    shader = LinearGradient(0f, 0f, 0f, SIDE.toFloat(), colors, null, Shader.TileMode.CLAMP)
                }
            Canvas(image).drawPaint(paint)
            return image
        }

        private fun picture(sky: Sky): Bitmap {
            val side = 84
            val image = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
            CanvasDrawScope().draw(
                Density(1f),
                LayoutDirection.Ltr,
                androidx.compose.ui.graphics.Canvas(image.asImageBitmap()),
                Size(side.toFloat(), side.toFloat()),
            ) {
                paintSky(sky.code, sky.day)
            }
            return image
        }
    }
}
