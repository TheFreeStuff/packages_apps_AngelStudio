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
import android.net.Uri
import android.view.View
import android.widget.RemoteViews

/** The first things of a list, that can be marked from there. For the iOS UltraTheme. */
class TodoWidget : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != DONE) return super.onReceive(context, intent)
        val agenda = Agenda.of(context)
        val reminder = intent.data?.schemeSpecificPart?.toLongOrNull()?.let { agenda[it] } ?: return
        // It writes the widgets again.
        agenda.put(reminder.copy(done = System.currentTimeMillis()))
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        manager.updateAppWidget(ids, views(context))
    }

    companion object {
        private const val DONE = "org.theangelos.studio.TODO_DONE"
        private const val ROWS = 3

        internal fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, TodoWidget::class.java))
            if (ids.isNotEmpty()) manager.updateAppWidget(ids, views(context))
        }

        internal fun views(context: Context): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_todo)
            val agenda = Agenda.of(context)
            val list = agenda.lists.first()
            val left = agenda.all.filter { it.list == list.id && it.done == 0L }
            views.setTextViewText(R.id.list, list.name)
            views.setTextColor(R.id.list, list.color)
            views.setTextViewText(R.id.count, left.size.toString())
            views.setViewVisibility(R.id.none, if (left.isEmpty()) View.VISIBLE else View.GONE)
            views.removeAllViews(R.id.rows)
            for (reminder in left.take(ROWS)) {
                val row = RemoteViews(context.packageName, R.layout.widget_todo_row)
                row.setTextViewText(R.id.text, reminder.text)
                val done =
                    Intent(context, TodoWidget::class.java)
                        .setAction(DONE)
                        .setData(Uri.parse("reminder:${reminder.id}"))
                row.setOnClickPendingIntent(
                    R.id.mark,
                    PendingIntent.getBroadcast(context, 0, done, PendingIntent.FLAG_IMMUTABLE),
                )
                views.addView(R.id.rows, row)
            }
            val open = Intent(context, RemindersActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            views.setOnClickPendingIntent(
                android.R.id.background,
                PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE),
            )
            return views
        }
    }
}
