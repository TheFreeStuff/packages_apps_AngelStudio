/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.content.Context
import android.util.AtomicFile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Something written down. The first line is its title. */
internal data class Note(
    val id: Long,
    val text: String,
    val time: Long,
    val pinned: Boolean = false,
) {
    val title
        get() = lines.firstOrNull().orEmpty().removeTask()

    /** What comes after the title, in one line. */
    val rest
        get() = lines.drop(1).joinToString(" ") { it.removeTask() }

    private val lines
        get() = text.lineSequence().map { it.trim() }.filter { it.removeTask().isNotEmpty() }.toList()
}

/** The marks before a task, that the page draws as a circle. */
internal const val TASK = "○ "
internal const val TASK_DONE = "● "

private fun String.removeTask() = removePrefix(TASK).removePrefix(TASK_DONE).trim()

/** The notes, in a file of the app. */
internal class Notebook(context: Context) {
    private val file = AtomicFile(File(context.filesDir, "notes.json"))

    /** The last one changed comes first. */
    var notes by mutableStateOf(read())
        private set

    private fun read(): List<Note> =
        try {
            val all = JSONArray(String(file.readFully()))
            List(all.length()) {
                val one = all.getJSONObject(it)
                Note(
                    one.getLong("id"),
                    one.getString("text"),
                    one.getLong("time"),
                    one.optBoolean("pinned"),
                )
            }
        } catch (e: java.io.IOException) {
            emptyList()
        } catch (e: JSONException) {
            emptyList()
        }

    private fun write(all: List<Note>) {
        notes = all.sortedByDescending { it.time }
        val text = JSONArray()
        for (note in notes) {
            text.put(
                JSONObject()
                    .put("id", note.id)
                    .put("text", note.text)
                    .put("time", note.time)
                    .put("pinned", note.pinned)
            )
        }
        val out = file.startWrite()
        try {
            out.write(text.toString().toByteArray())
            file.finishWrite(out)
        } catch (e: java.io.IOException) {
            file.failWrite(out)
        }
    }

    operator fun get(id: Long) = notes.firstOrNull { it.id == id }

    /** One that is left blank is not kept. */
    fun put(id: Long, text: String) {
        val old = this[id]
        if (old?.text == text) return
        if (text.isBlank()) {
            if (old != null) remove(id)
            return
        }
        val now = System.currentTimeMillis()
        write(notes.filter { it.id != id } + Note(id, text, now, old?.pinned == true))
    }

    fun pin(id: Long) = write(notes.map { if (it.id == id) it.copy(pinned = !it.pinned) else it })

    fun remove(id: Long) = write(notes.filter { it.id != id })
}
