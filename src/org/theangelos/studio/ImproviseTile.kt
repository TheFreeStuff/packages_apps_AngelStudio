/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** A tile that repaints everything at random. Holding it opens the workshop. */
class ImproviseTile : TileService() {
    override fun onStartListening() {
        // It does something each time, instead of being on or off.
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            updateTile()
        }
    }

    override fun onClick() = StudioModel(this).improvise()
}
