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
import android.media.AudioAttributes
import android.media.RingtoneManager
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
    val notes: String = "",
    val url: String = "",
    /** It sounds as an alarm, even with the phone silenced. */
    val urgent: Boolean = false,
    /** How often it comes back: one of [REPEATS], 0 for never. */
    val repeats: Int = 0,
    /** The last day that it may come back, or 0 for always. */
    val until: Long = 0,
    /** How many minutes before it is told as well: one of [EARLY]. */
    val early: Int = 0,
    val tags: List<String> = emptyList(),
    /** The one it is a part of, or 0. */
    val parent: Long = 0,
) {
    /** The one that follows it, or null if there are no more. */
    fun again(): Reminder? {
        if (repeats == 0 || due == 0L) return null
        val next = next()
        // The whole of the last day counts.
        return if (until != 0L && next >= until + 86_400_000L) null
        else copy(id = System.currentTimeMillis(), due = next, done = 0)
    }

    /** When it comes back after [due], always later than now. */
    fun next(): Long {
        val at = java.util.Calendar.getInstance()
        val now = at.timeInMillis
        at.timeInMillis = due
        fun step(field: Int, many: Int) {
            do at.add(field, many) while (at.timeInMillis <= now)
        }
        fun rests() =
            at.get(java.util.Calendar.DAY_OF_WEEK).let {
                it == java.util.Calendar.SATURDAY || it == java.util.Calendar.SUNDAY
            }
        when (repeats) {
            1 -> step(java.util.Calendar.DAY_OF_YEAR, 1)
            2 -> do step(java.util.Calendar.DAY_OF_YEAR, 1) while (rests())
            3 -> do step(java.util.Calendar.DAY_OF_YEAR, 1) while (!rests())
            4 -> step(java.util.Calendar.DAY_OF_YEAR, 7)
            5 -> step(java.util.Calendar.DAY_OF_YEAR, 14)
            6 -> step(java.util.Calendar.MONTH, 1)
            7 -> step(java.util.Calendar.MONTH, 3)
            8 -> step(java.util.Calendar.MONTH, 6)
            else -> step(java.util.Calendar.YEAR, 1)
        }
        return at.timeInMillis
    }
}

internal val REPEATS =
    listOf(
        R.string.reminders_never, R.string.reminders_daily, R.string.reminders_weekdays,
        R.string.reminders_weekends, R.string.reminders_weekly, R.string.reminders_biweekly,
        R.string.reminders_monthly, R.string.reminders_three_months, R.string.reminders_six_months,
        R.string.reminders_yearly,
    )

/** In minutes, with their names. */
internal val EARLY =
    listOf(
        0 to R.string.reminders_no_one, 5 to R.string.reminders_early_5, 15 to R.string.reminders_early_15,
        30 to R.string.reminders_early_30, 60 to R.string.reminders_early_hour, 120 to R.string.reminders_early_hours,
        1440 to R.string.reminders_early_day, 2880 to R.string.reminders_early_days,
        10080 to R.string.reminders_early_week, 43200 to R.string.reminders_early_month,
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
                            it.optString("notes"),
                            it.optString("url"),
                            it.optBoolean("urgent"),
                            it.optInt("repeats"),
                            it.optLong("until"),
                            it.optInt("early"),
                            it.optJSONArray("tags")?.let { tags -> List(tags.length(), tags::getString) }.orEmpty(),
                            it.optLong("parent"),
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
                        .put("notes", it.notes)
                        .put("url", it.url)
                        .put("urgent", it.urgent)
                        .put("repeats", it.repeats)
                        .put("until", it.until)
                        .put("early", it.early)
                        .put("tags", JSONArray(it.tags))
                        .put("parent", it.parent)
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
        TodoWidget.refresh(context)
    }

    /** All those that some reminder has. */
    val tags
        get() = all.flatMap { it.tags }.distinct().sortedBy { it.lowercase() }

    fun parts(id: Long) = all.filter { it.parent == id }

    /** Done or not, and its parts with it. */
    fun tick(reminder: Reminder) {
        val now = if (reminder.done == 0L) System.currentTimeMillis() else 0
        put(reminder.copy(done = now))
        if (now != 0L) parts(reminder.id).filter { it.done == 0L }.forEach { put(it.copy(done = now)) }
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
        val old = all.filter { it.id == id || it.parent == id }.ifEmpty { return }
        all = all - old.toSet()
        write()
        old.forEach { call(it.copy(due = 0)) }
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
        call(reminder, "reminder", 0)
        call(reminder, "early", reminder.early)
    }

    private fun call(reminder: Reminder, name: String, before: Int) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val intent =
            Intent(context, ReminderReceiver::class.java).setData(Uri.parse("$name:${reminder.id}"))
        val wait =
            PendingIntent.getBroadcast(
                context,
                0,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        // Those without an hour are told at nine in the morning.
        val at = (if (reminder.timed) reminder.due else reminder.due + 9 * 3600_000L) - before * 60_000L
        if (reminder.due == 0L || reminder.done != 0L || (name == "early" && before == 0) || at <= System.currentTimeMillis()) {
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
            agenda.tick(reminder)
            reminder.again()?.let(agenda::put)
            manager.cancel(TAG, id.hashCode())
            return
        }
        if (reminder.done != 0L) return
        manager.createNotificationChannel(
            NotificationChannel(TAG, context.getString(R.string.reminders), NotificationManager.IMPORTANCE_HIGH)
        )
        manager.createNotificationChannel(
            NotificationChannel(URGENT, context.getString(R.string.reminders_urgent), NotificationManager.IMPORTANCE_HIGH)
                .apply {
                    setSound(
                        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build(),
                    )
                    enableVibration(true)
                }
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
            Notification.Builder(context, if (reminder.urgent) URGENT else TAG)
                .setSmallIcon(R.drawable.reminders_mono)
                .setColor(list?.color ?: Agenda.BLUE)
                .setContentTitle(reminder.text)
                .setContentText(reminder.notes.ifBlank { list?.name })
                .setCategory(if (reminder.urgent) Notification.CATEGORY_ALARM else Notification.CATEGORY_REMINDER)
                .setContentIntent(open)
                .setAutoCancel(true)
                .addAction(Notification.Action.Builder(null, context.getString(R.string.reminders_mark), done).build())
                .build(),
        )
    }

    private companion object {
        const val TAG = "reminders"
        const val URGENT = "urgent"
        const val DONE = "org.theangelos.studio.REMINDER_DONE"
    }
}
