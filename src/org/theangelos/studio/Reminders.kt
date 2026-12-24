/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.AtomicFile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.IOException
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Something to do. [due] is 0 if it has no date, and [timed] says whether its hour counts. */
internal data class Reminder(
    val id: Long,
    val list: Long,
    val text: String,
    val due: Long = 0,
    val timed: Boolean = false,
    val flagged: Boolean = false,
    val done: Long = 0,
)

internal data class ReminderList(val id: Long, val name: String, val color: Int)

/** The reminders and their lists, in a file of the app. There is only one for the whole process. */
internal class Agenda private constructor(private val context: Context) {
    private val file = AtomicFile(File(context.filesDir, "reminders.json"))

    var lists by mutableStateOf(emptyList<ReminderList>())
        private set

    var all by mutableStateOf(emptyList<Reminder>())
        private set

    init {
        read()
        if (lists.isEmpty()) {
            lists = listOf(ReminderList(1, context.getString(R.string.reminders), BLUE))
        }
    }

    private fun read() {
        try {
            val whole = JSONObject(String(file.readFully()))
            lists =
                whole.getJSONArray("lists").objects().map {
                    ReminderList(it.getLong("id"), it.getString("name"), it.getInt("color"))
                }
            all =
                whole
                    .getJSONArray("reminders")
                    .objects()
                    .map {
                        Reminder(
                            it.getLong("id"),
                            it.getLong("list"),
                            it.getString("text"),
                            it.optLong("due"),
                            it.optBoolean("timed"),
                            it.optBoolean("flagged"),
                            it.optLong("done"),
                        )
                    }
                    // One that was being written when the app ended.
                    .filter { it.text.isNotBlank() }
        } catch (e: IOException) {
            return
        } catch (e: JSONException) {
            return
        }
    }

    private fun JSONArray.objects() = List(length()) { getJSONObject(it) }

    private fun write() {
        val whole = JSONObject()
        whole.put(
            "lists",
            JSONArray(lists.map { JSONObject().put("id", it.id).put("name", it.name).put("color", it.color) }),
        )
        whole.put(
            "reminders",
            JSONArray(
                all.map {
                    JSONObject()
                        .put("id", it.id)
                        .put("list", it.list)
                        .put("text", it.text)
                        .put("due", it.due)
                        .put("timed", it.timed)
                        .put("flagged", it.flagged)
                        .put("done", it.done)
                }
            ),
        )
        val out = file.startWrite()
        try {
            out.write(whole.toString().toByteArray())
            file.finishWrite(out)
        } catch (e: IOException) {
            file.failWrite(out)
        }
    }

    operator fun get(id: Long) = all.firstOrNull { it.id == id }

    /** Adds it, or puts it in place of the one it was. */
    fun put(reminder: Reminder) {
        val old = this[reminder.id]
        if (old == reminder) return
        all = if (old == null) all + reminder else all.map { if (it.id == reminder.id) reminder else it }
        write()
        call(reminder)
    }

    fun remove(id: Long) {
        val old = this[id] ?: return
        all = all.filter { it.id != id }
        write()
        call(old.copy(due = 0))
    }

    fun add(list: ReminderList) {
        lists = lists + list
        write()
    }

    /** With everything it has. */
    fun removeList(id: Long) {
        all.filter { it.list == id }.forEach { call(it.copy(due = 0)) }
        all = all.filter { it.list != id }
        lists = lists.filter { it.id != id }
        write()
    }

    /** The alarms are lost when the phone is turned off. */
    fun callAll() = all.forEach(::call)

    private fun call(reminder: Reminder) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val intent =
            Intent(context, ReminderReceiver::class.java).setData(Uri.parse("reminder:${reminder.id}"))
        val wait =
            PendingIntent.getBroadcast(
                context,
                0,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        // Those without an hour are told at nine in the morning.
        val at = if (reminder.timed) reminder.due else reminder.due + 9 * 3600_000L
        if (reminder.due == 0L || reminder.done != 0L || at <= System.currentTimeMillis()) {
            alarms.cancel(wait)
        } else {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, wait)
        }
    }

    companion object {
        const val BLUE = 0xFF0088FF.toInt()
        private var one: Agenda? = null

        fun of(context: Context): Agenda =
            one ?: Agenda(context.applicationContext).also { one = it }
    }
}

/** Tells one when it is its time, and marks it as done from the notice. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.data?.schemeSpecificPart?.toLongOrNull() ?: return
        val agenda = Agenda.of(context)
        val reminder = agenda[id] ?: return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (intent.action == DONE) {
            agenda.put(reminder.copy(done = System.currentTimeMillis()))
            manager.cancel(TAG, id.hashCode())
            return
        }
        if (reminder.done != 0L) return
        manager.createNotificationChannel(
            NotificationChannel(TAG, context.getString(R.string.reminders), NotificationManager.IMPORTANCE_HIGH)
        )
        val open =
            PendingIntent.getActivity(
                context,
                0,
                Intent(context, RemindersActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE,
            )
        val done =
            PendingIntent.getBroadcast(
                context,
                0,
                Intent(DONE, intent.data, context, ReminderReceiver::class.java),
                PendingIntent.FLAG_IMMUTABLE,
            )
        val list = agenda.lists.firstOrNull { it.id == reminder.list }
        manager.notify(
            TAG,
            id.hashCode(),
            Notification.Builder(context, TAG)
                .setSmallIcon(R.drawable.reminders_mono)
                .setColor(list?.color ?: Agenda.BLUE)
                .setContentTitle(reminder.text)
                .setContentText(list?.name)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setContentIntent(open)
                .setAutoCancel(true)
                .addAction(Notification.Action.Builder(null, context.getString(R.string.reminders_mark), done).build())
                .build(),
        )
    }

    private companion object {
        const val TAG = "reminders"
        const val DONE = "org.theangelos.studio.REMINDER_DONE"
    }
}
