/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.os.Bundle
import android.provider.MediaStore

/** Asks for a picture on behalf of the editor of the lock screen, which is not an activity. */
class LockPhotoActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return
        try {
            startActivityForResult(
                Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*").apply {
                    if (intent.getBooleanExtra("many", false)) {
                        putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, MOST.coerceAtMost(MediaStore.getPickImagesMaxLimit()))
                    }
                },
                /* requestCode= */ 1,
            )
        } catch (e: ActivityNotFoundException) {
            answer(null)
        }
    }

    @Deprecated("The platform still calls it")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) =
        answer(data?.clipData ?: data?.data?.let { ClipData.newRawUri(null, it) })

    private fun answer(pictures: ClipData?) {
        sendBroadcast(
            Intent("org.theangelos.action.LOCK_PHOTO")
                .setPackage("com.android.systemui")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .apply { clipData = pictures }
        )
        finish()
        overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
    }

    private companion object {
        /** Of the pictures that take turns on the lock screen. */
        const val MOST = 30
    }
}
