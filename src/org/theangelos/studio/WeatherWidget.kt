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
import android.util.SizeF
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
        private const val SPAN = 360

        internal fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, WeatherWidget::class.java))
            if (ids.isNotEmpty()) show(context, manager, ids)
            DrawnWidget.refresh(context)
        }

        private fun show(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val almanac = Almanac.of(context)
            val city = almanac.cities.firstOrNull()
            val sky = city?.let { almanac.skies[it.key] }
            manager.updateAppWidget(ids, views(context, city?.name, sky))
        }

        /** What the gallery shows: a fine morning, as nobody has chosen a city yet. */
        internal fun sample(context: Context): RemoteViews {
            val now = System.currentTimeMillis()
            // From the last midnight, the ten days that come.
            val midnight =
                java.time.LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            val codes = listOf(2, 0, 1, 3, 61, 2, 0, 0, 3, 2)
            val lows = listOf(12, 11, 13, 14, 12, 10, 11, 13, 14, 12)
            val highs = listOf(23, 24, 26, 21, 18, 20, 23, 25, 22, 21)
            val days =
                codes.indices.map {
                    val at = midnight + it * 86_400_000L
                    Day(at, codes[it], lows[it].toDouble(), highs[it].toDouble(), 0, at, at, 4.0, 0.0)
                }
            val first = now - now % 3_600_000L
            val warm = listOf(21, 21, 22, 23, 23, 22, 21, 20)
            val hours =
                warm.indices.map {
                    Hour(first + it * 3_600_000L, warm[it].toDouble(), if (it < 3) 2 else 0, true, 0, 0.0, 8.0, 12.0)
                }
            val zone = java.util.TimeZone.getDefault()
            val sky =
                Sky(zone, 21.0, 21.0, 50, 10.0, true, 2, 8.0, 12.0, 0, 1015.0, 20000.0, hours, days, 0.0, 0.0)
            // The city that names the zone of the phone.
            val city = zone.id.substringAfterLast('/').replace('_', ' ')
            return views(context, city, sky)
        }

        private fun views(context: Context, city: String?, sky: Sky?) =
            RemoteViews(
                mapOf(
                    SizeF(110f, 110f) to views(context, city, sky, R.layout.widget_weather),
                    SizeF(260f, 110f) to views(context, city, sky, R.layout.widget_weather_wide),
                    SizeF(260f, 300f) to views(context, city, sky, R.layout.widget_weather_large, 5),
                    SizeF(260f, 480f) to views(context, city, sky, R.layout.widget_weather_page, 9),
                )
            )

        private fun views(context: Context, city: String?, sky: Sky?, layout: Int, days: Int = 0): RemoteViews {
            val views = RemoteViews(context.packageName, layout)
            if (days > 0) addDays(context, views, sky?.days.orEmpty().drop(1).take(days))
            if (layout != R.layout.widget_weather && sky != null) addHours(context, views, sky)
            views.setImageViewBitmap(R.id.sky, ground(sky))
            views.setTextViewText(R.id.city, city ?: context.getString(R.string.weather))
            views.setTextViewText(R.id.degrees, if (sky == null) "--" else skyDegrees(sky.degrees))
            if (sky != null) {
                views.setImageViewBitmap(R.id.picture, picture(sky.code, sky.day))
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
            return views
        }

        private fun addHours(context: Context, views: RemoteViews, sky: Sky) {
            views.removeAllViews(R.id.hours)
            val locale = context.resources.configuration.locales[0]
            val whole = android.text.format.DateFormat.is24HourFormat(context)
            fun format(shape: String) =
                java.text.SimpleDateFormat(shape, locale).apply { timeZone = sky.zone }
            val hours = format(if (whole) "HH" else "ha")
            val minutes = format(if (whole) "HH:mm" else "h:mma")
            val now = System.currentTimeMillis()
            // The hour at which the sun comes and goes has a place of its own.
            val turns =
                sky.days.flatMap { listOf(it.sunrise to true, it.sunset to false) }.map { (at, rises) ->
                    Triple(at, minutes.format(java.util.Date(at)), rises to null)
                }
            val steady =
                sky.hours.map {
                    Triple(
                        it.at,
                        hours.format(java.util.Date(it.at)),
                        null to it,
                    )
                }
            var warm = sky.degrees
            for ((_, name, what) in (turns + steady).sortedBy { it.first }.filter { it.first > now }.take(6)) {
                val (sun, hour) = what
                if (hour != null) warm = hour.degrees
                val one = RemoteViews(context.packageName, R.layout.widget_weather_hour)
                one.setTextViewText(R.id.hour, name)
                one.setImageViewBitmap(
                    R.id.sign,
                    if (hour != null) picture(hour.code, hour.day) else picture { horizon(sun == true) },
                )
                one.setTextViewText(R.id.warm, skyDegrees(warm))
                views.addView(R.id.hours, one)
            }
        }

        private fun addDays(context: Context, views: RemoteViews, days: List<Day>) {
            views.removeAllViews(R.id.days)
            if (days.isEmpty()) return
            val low = days.minOf { it.low }
            val high = days.maxOf { it.high }.coerceAtLeast(low + 1)
            val names =
                java.text.SimpleDateFormat("EEE", context.resources.configuration.locales[0])
            for (day in days) {
                val row = RemoteViews(context.packageName, R.layout.widget_weather_day)
                // Its noon is that day in any place near enough.
                val name = names.format(java.util.Date(day.at + 12 * 3600_000L))
                row.setTextViewText(R.id.name, name.replaceFirstChar { it.uppercase() }.removeSuffix("."))
                row.setImageViewBitmap(R.id.sign, picture(day.code, true))
                row.setTextViewText(R.id.low, skyDegrees(day.low))
                row.setTextViewText(R.id.high, skyDegrees(day.high))
                row.setImageViewBitmap(R.id.span, span(day, low, high))
                views.addView(R.id.days, row)
            }
        }

        /** From the coldest to the warmest of the day, within those of all of them. */
        private fun span(day: Day, low: Double, high: Double): Bitmap {
            val image = Bitmap.createBitmap(SPAN, SPAN / 30, Bitmap.Config.ARGB_8888)
            val half = image.height / 2f
            val way = SPAN - 2 * half
            val paint =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    strokeWidth = image.height.toFloat()
                    strokeCap = Paint.Cap.ROUND
                    val colors = IntArray(7) { warmth(low + (high - low) * it / 6).toArgb() }
                    shader = LinearGradient(half, 0f, half + way, 0f, colors, null, Shader.TileMode.CLAMP)
                }
            val from = half + way * ((day.low - low) / (high - low)).toFloat()
            val to = half + way * ((day.high - low) / (high - low)).toFloat()
            val canvas = Canvas(image)
            val rail =
                Paint(paint).apply {
                    shader = null
                    this.color = 0x14000000
                }
            canvas.drawLine(half, half, half + way, half, rail)
            canvas.drawLine(from, half, to, half, paint)
            return image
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

        internal fun picture(code: Int, day: Boolean) = picture { paintSky(code, day) }

        private fun picture(paint: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit): Bitmap {
            val side = 84
            val image = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
            CanvasDrawScope().draw(
                Density(1f),
                LayoutDirection.Ltr,
                androidx.compose.ui.graphics.Canvas(image.asImageBitmap()),
                Size(side.toFloat(), side.toFloat()),
            ) {
                paint()
            }
            return image
        }
    }
}
