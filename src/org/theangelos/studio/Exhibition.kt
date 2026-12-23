/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import androidx.core.content.edit
import java.time.Duration
import org.theangelos.ui.settings.AngelStyles

/** Where the look of each day comes from. */
internal enum class Exhibition(val title: Int) {
    PERMANENT(R.string.exhibition_permanent),
    GALLERY(R.string.exhibition_gallery),
    IMPROVISED(R.string.exhibition_improvised);

    companion object {
        private const val KEY = "exhibition"
        private const val JOB = 1503

        fun current(context: Context): Exhibition {
            val name = preferences(context).getString(KEY, null)
            return entries.firstOrNull { it.name == name } ?: PERMANENT
        }

        fun choose(context: Context, exhibition: Exhibition) {
            preferences(context).edit { putString(KEY, exhibition.name) }
            val scheduler = context.getSystemService(JobScheduler::class.java)!!
            if (exhibition == PERMANENT) {
                scheduler.cancel(JOB)
            } else if (scheduler.getPendingJob(JOB) == null) {
                schedule(context)
            }
        }

        /** Once a day, while nobody is looking at the screen. */
        fun schedule(context: Context) {
            val job =
                JobInfo.Builder(JOB, ComponentName(context, ExhibitionService::class.java))
                    .setMinimumLatency(Duration.ofHours(20).toMillis())
                    .setRequiresDeviceIdle(true)
                    .setPersisted(true)
                    .build()
            context.getSystemService(JobScheduler::class.java)!!.schedule(job)
        }

        private fun preferences(context: Context) =
            context.getSharedPreferences("studio", Context.MODE_PRIVATE)
    }
}

/** Hangs the next look and books the one after it. */
class ExhibitionService : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        val style = AngelStyles.current(this)
        val model = StudioModel(this)
        val theme = UltraTheme.of(style)
        when (Exhibition.current(this)) {
            Exhibition.PERMANENT -> return false
            Exhibition.GALLERY ->
                (model.kept + theme.works.map { it.style })
                    .filter { it != style && UltraTheme.of(it) == theme }
                    .randomOrNull()
                    ?.let(model::save)
            Exhibition.IMPROVISED -> model.save(theme.shuffle(style))
        }
        // The look is applied on another thread; finish after it.
        StudioModel.afterForging {
            jobFinished(params, false)
            Exhibition.schedule(this)
        }
        return true
    }

    override fun onStopJob(params: JobParameters) = true
}
