package id.haula.trail

import org.mapsforge.core.graphics.Canvas
import org.mapsforge.core.graphics.TileBitmap
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Tile
import kotlin.math.roundToInt

/**
 * A short-lived, RAM-only cover for the blank squares between zoom levels or
 * two map views. Entries are unfiltered national tiles, before Haula draws
 * paths, pins, GPS, night tint or any personal information. Never report a
 * substitute as a cache hit to Mapsforge: the native job must always run.
 */
internal class TileBackdrop(private val budget: Long = minOf(20L shl 20, Runtime.getRuntime().maxMemory() / 14)) {
    private val recent = LinkedHashMap<Tile, TileBitmap>(32, .75f, true)
    private var bytes = 0L
    private fun weight(tile: Tile) = tile.tileSize * tile.tileSize * 4L

    @Synchronized
    fun retain(tile: Tile, image: TileBitmap) {
        if (recent[tile] === image || weight(tile) > budget) return
        image.incrementRefCount()
        val old = recent.put(tile, image)
        if (old == null) bytes += weight(tile) else old.decrementRefCount()
        while (bytes > budget) {
            val entry = recent.entries.iterator().next()
            bytes -= weight(entry.key)
            recent.remove(entry.key)?.decrementRefCount()
        }
    }

    @Synchronized
    fun clear() {
        recent.values.forEach { it.decrementRefCount() }
        recent.clear()
        bytes = 0
    }

    @Synchronized
    private fun acquire(tile: Tile): TileBitmap? = recent[tile]?.also { it.incrementRefCount() }

    // Hold a reference for the draw, not a lock on the cache.
    private fun patch(canvas: Canvas, tile: Tile, x: Int, y: Int, w: Int, h: Int,
                      u: Int = 0, v: Int = 0, size: Int = tile.tileSize): Boolean {
        val image = acquire(tile) ?: return false
        try {
            canvas.drawBitmap(image, u, v, u + size, v + size, x, y, x + w, y + h, 1f)
        } finally { image.decrementRefCount() }
        return true
    }

    fun draw(canvas: Canvas, tile: Tile, origin: Point): Boolean {
        val s = tile.tileSize
        val x = (tile.tileX * s.toDouble() - origin.x).roundToInt()
        val y = (tile.tileY * s.toDouble() - origin.y).roundToInt()
        if (patch(canvas, tile, x, y, s, s)) return true
        val z = tile.zoomLevel.toInt()
        var covered = false
        // Reuse a coarser view on re-entry. Mapsforge already handles the
        // deeper parent chain within the current view.
        tile.parent?.let { parent ->
            covered = patch(canvas, parent, x, y, s, s, (tile.tileX and 1) * (s/2),
                (tile.tileY and 1) * (s/2), s/2)
        }
        // During zoom-out, retain all available quadrants at the previous
        // native resolution. Odd tile sizes must not leave a one-pixel seam.
        if (z < 19) for (j in 0..1) for (i in 0..1) {
            val child = Tile(tile.tileX * 2 + i, tile.tileY * 2 + j, (z+1).toByte(), s)
            val left = i * (s/2)
            val top = j * (s/2)
            if (patch(canvas, child, x + left, y + top, (i+1)*s/2 - left, (j+1)*s/2 - top)) covered = true
        }
        return covered
    }
}
