/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.Manifest
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.provider.CalendarContract
import android.text.format.DateFormat
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

/** Which day it is and what comes next in it. For the home screen of the iOS UltraTheme. */
class NextWidget : AppWidgetProvider() {
    private class Event(val title: String, val color: Int, val from: Long, val to: Long)

    override fun onReceive(context: Context, intent: Intent) {
        // Something was written in the calendar.
        if (intent.action == Intent.ACTION_PROVIDER_CHANGED) refresh(context) else super.onReceive(context, intent)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        manager.updateAppWidget(ids, views(context))
        // The line of the hour goes down with it.
        wakeAtMidnight(context, NextWidget::class.java, 10 * 60_000L)
    }

    private fun refresh(context: Context) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        val ids = manager.getAppWidgetIds(ComponentName(context, NextWidget::class.java))
        if (ids.isNotEmpty()) manager.updateAppWidget(ids, views(context))
    }

    internal fun views(context: Context) =
        RemoteViews(
            mapOf(
                SizeF(110f, 110f) to views(context, R.layout.widget_next),
                SizeF(260f, 110f) to views(context, R.layout.widget_next_wide),
                SizeF(260f, 300f) to views(context, R.layout.widget_next_large, LARGE),
                SizeF(260f, 480f) to views(context, R.layout.widget_next_page, PAGE),
            )
        )

    /** With [hours] it has the hours of today and tomorrow, each with what happens in them. */
    private fun views(context: Context, layout: Int, hours: Pair<Int, Int>? = null): RemoteViews {
        val views = RemoteViews(context.packageName, layout)
        val locale = context.resources.configuration.locales[0]
        val today = LocalDate.now()
        views.setTextViewText(
            R.id.weekday,
            today.dayOfWeek.getDisplayName(TextStyle.FULL_STANDALONE, locale).uppercase(locale),
        )
        views.setTextViewText(R.id.number, today.dayOfMonth.toString())
        if (layout != R.layout.widget_next) {
            views.setTextViewText(R.id.tomorrow, context.getString(R.string.widget_tomorrow).uppercase(locale))
        }
        val (whole, timed) = events(context, today)
        if (hours == null) {
            list(context, views, R.id.events, R.id.none, whole, timed, 2)
            if (layout == R.layout.widget_next_wide) {
                val (all, some) = events(context, today.plusDays(1))
                list(context, views, R.id.next_events, R.id.none_next, all, some, 3)
            }
        } else {
            val now = LocalTime.now()
            day(context, views, R.id.today_hours, today, whole, timed, now.hour, hours.first, 90f, 55.7f, now)
            val (all, some) = events(context, today.plusDays(1))
            day(context, views, R.id.tomorrow_hours, today.plusDays(1), all, some, 9, hours.second, 52f, 40.3f, null)
        }
        val open = Intent(Intent.ACTION_VIEW)
            .setData(ContentUris.withAppendedId(CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build(), System.currentTimeMillis()))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        views.setOnClickPendingIntent(
            android.R.id.background,
            PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
        )
        return views
    }

    private fun list(
        context: Context, views: RemoteViews, place: Int, none: Int, whole: List<Event>, timed: List<Event>, most: Int,
    ) {
        views.setViewVisibility(none, if (whole.isEmpty() && timed.isEmpty()) View.VISIBLE else View.GONE)
        views.removeAllViews(place)
        var room = most
        if (whole.isNotEmpty()) {
            views.addView(place, row(context, allDay(context, whole), null, whole.first().color))
            room--
        }
        val locale = context.resources.configuration.locales[0]
        val hours = DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(context)) "H:mm" else "h:mm", locale)
        fun hour(at: Long) = LocalTime.ofInstant(Instant.ofEpochMilli(at), ZoneId.systemDefault()).format(hours)
        for (event in timed.take(room)) {
            val time = hour(event.from) + "\u2009\u2013\u2009" + hour(event.to)
            views.addView(place, row(context, event.title, time, event.color))
        }
    }

    private fun allDay(context: Context, whole: List<Event>) =
        if (whole.size == 1) whole.first().title else context.getString(R.string.widget_more_events, whole.size)

    /** [count] hours of [day] from [top], each [step] under the one before. */
    private fun day(
        context: Context, views: RemoteViews, place: Int, day: LocalDate, whole: List<Event>, timed: List<Event>,
        from: Int, count: Int, top: Float, step: Float, now: LocalTime?,
    ) {
        views.removeAllViews(place)
        val dp = TypedValue.COMPLEX_UNIT_DIP
        val zone = ZoneId.systemDefault()
        val midnight = day.atStartOfDay(zone).toInstant().toEpochMilli()
        fun hoursAt(time: Long) = (time - midnight) / 3600_000f
        // Tomorrow starts with the first thing there is to do, if it is early.
        val early = if (now != null || timed.isEmpty()) from else minOf(from, hoursAt(timed.first().from).toInt())
        val first = early.coerceIn(0, 24 - count)
        val names =
            DateTimeFormatter.ofPattern(
                if (DateFormat.is24HourFormat(context)) "H:mm" else "h a",
                context.resources.configuration.locales[0],
            )
        fun under(hour: Float) = top + (hour - first) * step
        for (i in 0..count) {
            val one = RemoteViews(context.packageName, R.layout.widget_next_hour)
            one.setTextViewText(R.id.hour, LocalTime.of((first + i) % 24, 0).format(names))
            one.setViewLayoutMargin(R.id.hour_row, RemoteViews.MARGIN_TOP, under((first + i).toFloat()) - 7, dp)
            views.addView(place, one)
        }
        if (whole.isNotEmpty()) {
            val one = row(context, allDay(context, whole), null, whole.first().color)
            one.setViewLayoutMargin(R.id.event, RemoteViews.MARGIN_TOP, if (now != null) 46f else 35f, dp)
            one.setViewLayoutMargin(R.id.event, RemoteViews.MARGIN_START, if (now != null) 52f else 35f, dp)
            views.addView(place, one)
        }
        // Those that happen at once go one next to the other.
        val ends = mutableListOf<Long>()
        for (event in timed) {
            val start = hoursAt(event.from).coerceAtLeast(first.toFloat())
            val end = hoursAt(event.to).coerceAtMost((first + count).toFloat())
            if (end <= start) continue
            var lane = ends.indexOfFirst { it <= event.from }
            if (lane < 0) {
                lane = ends.size
                ends += event.to
            } else {
                ends[lane] = event.to
            }
            val one = row(context, event.title, null, event.color)
            one.setViewLayoutMargin(R.id.event, RemoteViews.MARGIN_TOP, under(start) + 1, dp)
            one.setViewLayoutMargin(R.id.event, RemoteViews.MARGIN_START, 35f + 38 * lane.coerceAtMost(2), dp)
            one.setViewLayoutHeight(R.id.event, ((end - start) * step - 2).coerceAtLeast(19f), dp)
            views.addView(place, one)
        }
        if (now != null) {
            val at = now.hour + now.minute / 60f
            val one = RemoteViews(context.packageName, R.layout.widget_next_now)
            one.setViewLayoutMargin(R.id.now_row, RemoteViews.MARGIN_TOP, under(at) - 3, dp)
            views.addView(place, one)
        }
    }

    private fun row(context: Context, title: String, time: String?, color: Int): RemoteViews {
        val row = RemoteViews(context.packageName, R.layout.widget_next_event)
        val solid = color or (0xFF shl 24)
        row.setTextViewText(R.id.title, title)
        if (time == null) row.setViewVisibility(R.id.`when`, View.GONE) else row.setTextViewText(R.id.`when`, time)
        row.setInt(R.id.line, "setColorFilter", solid)
        row.setColorStateList(
            R.id.event, "setBackgroundTintList", ColorStateList.valueOf((solid and 0xFFFFFF) or (0x24 shl 24)),
        )
        return row
    }

    /** What lasts the whole day, and what is still to come. */
    private fun events(context: Context, day: LocalDate): Pair<List<Event>, List<Event>> {
        val whole = mutableListOf<Event>()
        val timed = mutableListOf<Event>()
        if (context.checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            return whole to timed
        }
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val from = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val to = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(uri, from)
        ContentUris.appendId(uri, to)
        val columns =
            arrayOf(
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.DISPLAY_COLOR,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END,
                CalendarContract.Instances.ALL_DAY,
                CalendarContract.Instances.START_DAY,
                CalendarContract.Instances.END_DAY,
            )
        // The ones of a whole day are written in the time of Greenwich.
        val julian = day.toEpochDay() + 2440588
        context.contentResolver
            .query(uri.build(), columns, "visible = 1", null, "begin ASC")
            ?.use {
                while (it.moveToNext()) {
                    val event = Event(it.getString(0).orEmpty(), it.getInt(1), it.getLong(2), it.getLong(3))
                    if (it.getInt(4) == 1) {
                        if (julian in it.getLong(5)..it.getLong(6)) whole += event
                    } else if (event.to > now) {
                        timed += event
                    }
                }
            }
        return whole to timed
    }

    private companion object {
        /** How many hours of today and of tomorrow there is room for. */
        val LARGE = 4 to 7
        val PAGE = 8 to 12
    }
}
