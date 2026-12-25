/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.widget.RemoteViews
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

/** The month in a square, with today in a red circle. For the home screen of the iOS UltraTheme. */
class MonthWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        manager.updateAppWidget(ids, views(context))
        wakeAtMidnight(context, MonthWidget::class.java)
    }

    internal fun views(context: Context): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_month)
        val today = LocalDate.now()
        val locale = context.resources.configuration.locales[0]
        views.setTextViewText(
            R.id.month,
            today.month.getDisplayName(TextStyle.FULL_STANDALONE, locale).uppercase(locale),
        )
        // One for each background, so that nothing has to be drawn again when it changes.
        views.setIcon(
            R.id.days,
            "setImageIcon",
            Icon.createWithBitmap(draw(today, locale, BLACK)),
            Icon.createWithBitmap(draw(today, locale, WHITE)),
        )
        views.setOnClickPendingIntent(
            android.R.id.background,
            PendingIntent.getActivity(
                context,
                0,
                Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE,
            ),
        )
        return views
    }

    private fun draw(today: LocalDate, locale: Locale, ink: Int): Bitmap {
        val start = WeekFields.of(locale).firstDayOfWeek
        val first = today.withDayOfMonth(1)
        val skipped = (first.dayOfWeek.value - start.value + 7) % 7
        val rows = (skipped + today.lengthOfMonth() + 6) / 7
        val image = Bitmap.createBitmap(SIDE, SIDE * (rows + 1) / 7, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        val cell = SIDE / 7f
        val paint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER
                textSize = cell * 0.62f
                typeface = Typeface.create(Typeface.create("angel-inter", Typeface.NORMAL), 600, false)
            }
        fun write(text: String, column: Int, row: Int, color: Int) {
            paint.color = color
            val y = (row + 0.5f) * cell - (paint.ascent() + paint.descent()) / 2
            canvas.drawText(text, (column + 0.5f) * cell, y, paint)
        }
        val faint = (ink and 0xFFFFFF) or (0x73 shl 24)
        for (i in 0L..6L) {
            val day = start.plus(i)
            val name = day.getDisplayName(TextStyle.NARROW_STANDALONE, locale)
            write(name, i.toInt(), 0, if (day.value > 5) faint else ink)
        }
        for (number in 1..today.lengthOfMonth()) {
            val place = skipped + number - 1
            val row = place / 7 + 1
            val now = number == today.dayOfMonth
            if (now) {
                paint.color = RED
                canvas.drawCircle((place % 7 + 0.5f) * cell, (row + 0.5f) * cell, cell * 0.5f, paint)
            }
            val rest = first.withDayOfMonth(number).dayOfWeek.value > 5
            write(number.toString(), place % 7, row, if (now) WHITE else if (rest) faint else ink)
        }
        return image
    }

    private companion object {
        const val SIDE = 420
        const val RED = 0xFFFF3B30.toInt()
        const val WHITE = 0xFFFFFFFF.toInt()
        const val BLACK = 0xFF000000.toInt()
    }
}

private const val DAY = 24 * 3600_000L

/** The widgets of [kind] are written again as soon as it is another day, or [within] some time. */
internal fun wakeAtMidnight(context: Context, kind: Class<out AppWidgetProvider>, within: Long = Long.MAX_VALUE) {
    val again =
        PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, kind)
                .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                .putExtra(
                    AppWidgetManager.EXTRA_APPWIDGET_IDS,
                    AppWidgetManager.getInstance(context)
                        .getAppWidgetIds(ComponentName(context, kind)),
                ),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    val midnight =
        LocalDateTime.now().toLocalDate().plusDays(1).atStartOfDay(ZoneId.systemDefault())
    context
        .getSystemService(AlarmManager::class.java)
        ?.set(
            AlarmManager.RTC,
            minOf(midnight.toInstant().toEpochMilli() + 1000, System.currentTimeMillis() + within.coerceAtMost(DAY)),
            again,
        )
}
