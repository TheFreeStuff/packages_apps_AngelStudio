/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.util.Calendar

/** The portrait with the time and an opinion about it, renewed every hour. */
class PortraitWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val remark =
            when (hour) {
                in 0..5 -> night
                in 6..11 -> morning
                in 12..18 -> afternoon
                else -> evening
            }.random()
        val views = RemoteViews(context.packageName, R.layout.widget_portrait)
        views.setTextViewText(R.id.remark, context.getString(remark))
        views.setOnClickPendingIntent(
            android.R.id.background,
            PendingIntent.getActivity(
                context,
                0,
                Intent(context, StudioActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE,
            ),
        )
        manager.updateAppWidget(ids, views)
    }

    private companion object {
        val night = listOf(R.string.widget_night_0, R.string.widget_night_1, R.string.widget_night_2)
        val morning =
            listOf(R.string.widget_morning_0, R.string.widget_morning_1, R.string.widget_morning_2)
        val afternoon =
            listOf(
                R.string.widget_afternoon_0,
                R.string.widget_afternoon_1,
                R.string.widget_afternoon_2,
            )
        val evening =
            listOf(R.string.widget_evening_0, R.string.widget_evening_1, R.string.widget_evening_2)
    }
}
