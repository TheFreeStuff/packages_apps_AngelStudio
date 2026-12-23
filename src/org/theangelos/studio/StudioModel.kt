/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference
import org.json.JSONArray
import org.json.JSONException
import org.theangelos.ui.settings.AngelSettings
import org.theangelos.ui.settings.AngelStyle
import org.theangelos.ui.settings.AngelStyles

/** Stores styles, has them forged, and remembers the looks the user kept. */
internal class StudioModel(context: Context) {
    private val context = context.applicationContext
    private val preferences = this.context.getSharedPreferences("studio", Context.MODE_PRIVATE)

    /** The look before the last wholesale change, so that shuffling is never a one-way trip. */
    var previous by mutableStateOf(read(KEY_PREVIOUS))
        private set

    var kept by mutableStateOf(readKept())
        private set

    /** For adjustments of one option. */
    fun save(style: AngelStyle) {
        AngelSettings.write(context.contentResolver, style)
        forge(context, style)
    }

    /** For changes that replace the whole look. */
    fun replace(style: AngelStyle) {
        remember(AngelStyles.current(context))
        save(style)
    }

    /** Several in a row still leave a way back to the look the user had before the first. */
    fun improvise() {
        val style = AngelStyles.current(context)
        if (style != read(KEY_IMPROVISED)) remember(style)
        val next = style.shuffled()
        preferences.edit { putString(KEY_IMPROVISED, next.toJson()) }
        save(next)
    }

    /** The tile of the control centre may have changed things while the Studio was open. */
    fun refresh() {
        previous = read(KEY_PREVIOUS)
    }

    private fun remember(style: AngelStyle) {
        previous = style
        preferences.edit { putString(KEY_PREVIOUS, style.toJson()) }
    }

    private fun read(key: String): AngelStyle? =
        preferences.getString(key, null)?.let { AngelStyle.fromJson(it) }

    fun keep(style: AngelStyle) {
        if (style !in kept) writeKept(kept + style)
    }

    fun discard(style: AngelStyle) = writeKept(kept - style)

    private fun writeKept(styles: List<AngelStyle>) {
        kept = styles
        val json = JSONArray(styles.map { it.toJson() })
        preferences.edit { putString(KEY_KEPT, json.toString()) }
    }

    private fun readKept(): List<AngelStyle> =
        try {
            val json = JSONArray(preferences.getString(KEY_KEPT, "[]"))
            (0 until json.length()).mapNotNull { AngelStyle.fromJson(json.getString(it)) }
        } catch (e: JSONException) {
            emptyList()
        }

    companion object {
        private const val KEY_KEPT = "kept"
        private const val KEY_PREVIOUS = "previous"
        private const val KEY_IMPROVISED = "improvised"
        private const val KEY_FORGED = "forged"
        private val executor = Executors.newSingleThreadExecutor()
        private val pending = AtomicReference<AngelStyle?>()

        /** Applies [style] in the background. If several arrive together only the last is used. */
        fun forge(context: Context, style: AngelStyle, onDone: () -> Unit = {}) {
            pending.set(style)
            executor.execute {
                val next = pending.getAndSet(null)
                if (next != null) {
                    val preferences = context.getSharedPreferences("studio", Context.MODE_PRIVATE)
                    val stored = preferences.getString(KEY_FORGED, null)
                    val stamp = stamp(context, next)
                    if (stored != stamp) {
                        // A first run, or an update that may forge things differently.
                        val last = stored?.let { AngelStyle.fromJson(it.substringAfter('|')) }
                        try {
                            Forge.apply(context, next, last)
                            preferences.edit { putString(KEY_FORGED, stamp) }
                        } catch (e: RuntimeException) {
                            // Without the stamp it is tried again with the next change.
                            Log.e("AngelStudio", "Could not apply the look to the system", e)
                        }
                    }
                }
                onDone()
            }
        }

        /** Runs [action] once every look saved so far has been applied. */
        fun afterForging(action: () -> Unit) = executor.execute(action)

        private fun stamp(context: Context, style: AngelStyle): String {
            val updated =
                context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode
            return "$updated ${Build.TIME}|${style.toJson()}"
        }
    }
}
