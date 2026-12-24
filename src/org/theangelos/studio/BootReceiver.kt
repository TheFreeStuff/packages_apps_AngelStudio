/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import org.theangelos.ui.settings.AngelSettings

/** Dresses the system on the first boot and after updates. Later boots have nothing to do. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        Agenda.of(context).callAll()
        val result = goAsync()
        val style = AngelSettings.read(context.contentResolver)
        StudioModel.forge(context.applicationContext, style) { result.finish() }
    }
}
