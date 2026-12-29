package id.haula.trail

import java.nio.channels.FileChannel
import org.mapsforge.core.model.Tile
import org.mapsforge.map.datastore.MapReadResult
import org.mapsforge.map.datastore.PointOfInterest
import org.mapsforge.map.reader.MapFile

/**
 * Preserve the renderer's requested Tile, bounding box, zoom and bitmask. Only
 * the background lookup uses the national zoom-11 subfile. The second lookup
 * supplies the original trail geometry, attributes and POIs at their native zoom.
 */
class NationalMap(file: FileChannel, private val overlay: ((PointOfInterest) -> Boolean)? = null) : MapFile(file, 1L, "id") {
    // The Mapsforge worker pool can request unrelated zooms simultaneously.
    private val background = ThreadLocal<Boolean>()
    private val detailed = mapFileInfo.zoomLevelMax >= 12
    internal var tileRead: ((Tile, MapReadResult) -> Unit)? = null

    init {
        setMapCallback { z -> if (background.get() == true && z > 11) 11.toByte() else z }
    }

    private inline fun layers(zoom: Byte, query: () -> MapReadResult?): MapReadResult? {
        if (!detailed || zoom <= 11) return query()
        val base = try {
            background.set(true)
            query()
        } finally {
            background.remove()
        }
        val detail = query() ?: return null
        overlay?.let { covers -> detail.pois.removeAll(covers) }
        if (base == null) return detail
        // Every source POI already belongs to the detailed subfile. Avoid
        // labelling towns twice or drawing a generalised path over the real one.
        base.pois.clear()
        base.ways.removeAll { way ->
            way.tags.any { t ->
                t.key == "highway" && t.value in footTypes ||
                    t.key == "tourism" && t.value in landmarks ||
                    t.key == "amenity" && t.value in services ||
                    t.key == "building" && t.value in shelters ||
                    // Rare z11 generalizations can coincide with detailed local
                    // access roads or streams. Only replace the same category
                    // when its full-resolution representation is available.
                    (t.key == "waterway" && t.value == "stream" ||
                        t.key == "highway" && t.value in accessTypes) &&
                        detail.ways.any { it.tags.contains(t) }
            }
        }
        base.add(detail)
        return base
    }

    override fun readMapData(tile: Tile) = layers(tile.zoomLevel) { super.readMapData(tile) }
        ?.also { tileRead?.invoke(tile, it) }

    override fun readMapData(upperLeft: Tile, lowerRight: Tile) =
        layers(upperLeft.zoomLevel) { super.readMapData(upperLeft, lowerRight) }

    override fun readNamedItems(tile: Tile) = layers(tile.zoomLevel) { super.readNamedItems(tile) }

    override fun readNamedItems(upperLeft: Tile, lowerRight: Tile) =
        layers(upperLeft.zoomLevel) { super.readNamedItems(upperLeft, lowerRight) }

    private companion object {
        val accessTypes = setOf("service", "living_street", "residential")
        val footTypes = setOf("path", "track", "footway", "steps", "bridleway", "cycleway", "pedestrian", "via_ferrata")
        val landmarks = setOf("camp_site", "alpine_hut", "picnic_site", "viewpoint", "wilderness_hut")
        val services = setOf("shelter", "drinking_water", "hospital", "police", "pharmacy", "toilets")
        val shelters = setOf("hut", "cabin", "shelter")
    }
}
