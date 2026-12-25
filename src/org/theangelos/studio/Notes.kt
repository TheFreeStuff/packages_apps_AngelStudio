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
    /** The folder it is in, or nothing for the one there always is. */
    val folder: String = "",
    /** When it was deleted, or 0. */
    val gone: Long = 0,
    /** The letters that are not plain: what they have and where, as [NotePaper] writes it. */
    val marks: String = "",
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

private fun String.removeTask() = removePrefix(TASK).removePrefix(TASK_DONE).removePrefix(DOT).removePrefix(DASH).trim()

/** For how long what is deleted can be brought back. */
internal const val KEPT = 30 * android.text.format.DateUtils.DAY_IN_MILLIS

/** The notes, in a file of the app. */
internal class Notebook(context: Context) {
    private val file = AtomicFile(File(context.filesDir, "notes.json"))

    private val prefs = context.getSharedPreferences("notes", Context.MODE_PRIVATE)

    /** The last one changed comes first, and those that are deleted are here too. */
    private var all by mutableStateOf(read().filter { it.gone == 0L || System.currentTimeMillis() - it.gone < KEPT })

    val notes
        get() = all.filter { it.gone == 0L }

    val deleted
        get() = all.filter { it.gone != 0L }.sortedByDescending { it.gone }

    /** Those made by the user, in the order they were made. */
    var folders by mutableStateOf(prefs.getString(FOLDERS, "").orEmpty().split('\n').filter { it.isNotEmpty() })
        private set

    /** Where it was left, to open it there. */
    var place: String?
        get() = prefs.getString(PLACE, null)
        set(value) = prefs.edit().putString(PLACE, value).apply()

    fun addFolder(name: String): String {
        val clean = name.replace('\n', ' ').trim()
        if (clean.isNotEmpty() && clean !in folders) keep(folders + clean)
        return clean
    }

    fun renameFolder(old: String, name: String) {
        val clean = name.replace('\n', ' ').trim()
        if (clean.isEmpty() || clean in folders) return
        keep(folders.map { if (it == old) clean else it })
        write(all.map { if (it.folder == old) it.copy(folder = clean) else it })
    }

    /** What it had goes with what is deleted. */
    fun removeFolder(name: String) {
        keep(folders - name)
        val now = System.currentTimeMillis()
        write(all.map { if (it.folder == name) it.copy(folder = "", gone = if (it.gone == 0L) now else it.gone) else it })
    }

    private fun keep(names: List<String>) {
        folders = names
        prefs.edit().putString(FOLDERS, names.joinToString("\n")).apply()
    }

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
                    one.optString("folder"),
                    one.optLong("gone"),
                    one.optString("marks"),
                )
            }
        } catch (e: java.io.IOException) {
            emptyList()
        } catch (e: JSONException) {
            emptyList()
        }

    private fun write(next: List<Note>) {
        all = next.sortedByDescending { it.time }
        val text = JSONArray()
        for (note in all) {
            text.put(
                JSONObject()
                    .put("id", note.id)
                    .put("text", note.text)
                    .put("time", note.time)
                    .put("pinned", note.pinned)
                    .put("folder", note.folder)
                    .put("gone", note.gone)
                    .put("marks", note.marks)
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

    operator fun get(id: Long) = all.firstOrNull { it.id == id }

    /** One that is left blank is not kept. */
    fun put(id: Long, text: String, folder: String = "", marks: String = "") {
        val old = this[id]
        if (old?.text == text && old.marks == marks) return
        if (text.isBlank()) {
            if (old != null) write(all.filter { it.id != id })
            return
        }
        val now = System.currentTimeMillis()
        write(all.filter { it.id != id } + (old?.copy(text = text, time = now, marks = marks) ?: Note(id, text, now, folder = folder, marks = marks)))
    }

    fun pin(id: Long) = write(all.map { if (it.id == id) it.copy(pinned = !it.pinned) else it })

    fun move(id: Long, folder: String) = write(all.map { if (it.id == id) it.copy(folder = folder) else it })

    /** The first time it goes with what is deleted, and from there for good. */
    fun remove(id: Long) {
        val now = System.currentTimeMillis()
        write(all.mapNotNull { if (it.id != id) it else if (it.gone != 0L) null else it.copy(gone = now, pinned = false) })
    }

    fun recover(id: Long) = write(all.map { if (it.id == id) it.copy(gone = 0) else it })

    private companion object {
        const val FOLDERS = "folders"
        const val PLACE = "place"
    }
}
