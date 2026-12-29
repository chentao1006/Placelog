package com.ct106.placelog.ui.screens.map

import android.graphics.BitmapFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WorldMapSnapshotSmokeTest {
    @Test fun worldTileRendersOnTheDeviceGraphicsBackend() {
        // Public synthetic location near Paris, not a user's footprint. The
        // TileProvider performs the same overseas raster work as the app map.
        val tile = WorldMapTiles("en", false).getTile(129, 88, 8)
        val data = tile.mData
        assertNotNull("MapLibre must return actual raster data", data)
        assertTrue("PNG must not be empty", data.isNotEmpty())
        val bitmap = BitmapFactory.decodeByteArray(data, 0, data.size)
        assertNotNull("Tile must decode to a bitmap", bitmap)
        assertEquals(256, bitmap.width)
        assertEquals(256, bitmap.height)
        bitmap.recycle()
    }
}
