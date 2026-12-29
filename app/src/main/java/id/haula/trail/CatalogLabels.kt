package id.haula.trail

import kotlin.math.roundToInt
import org.mapsforge.map.datastore.PointOfInterest

/**
 * The high zoom Mapsforge subfile and the Haula catalog share OSM nodes.
 * Suppress a second rendered icon only at a catalog coordinate and only for
 * matching categories. The POI archive and readPoiData remain unchanged.
 */
internal class CatalogLabels(peaks: List<Peak>, places: List<Pin>) {
    private fun key(lat: Double, lon: Double) =
        ((lat * 1e6).roundToInt().toLong() shl 32) or ((lon * 1e6).roundToInt().toLong() and 0xffffffffL)

    private fun key(p: Geo) = key(p.lat, p.lon)
    private val summits = LongArray(peaks.size) { key(peaks[it].at) }.apply { sort() }
    private val spots = places.groupBy { key(it.at) }

    fun covers(node: PointOfInterest): Boolean {
        val code = key(node.position.latitude, node.position.longitude)
        if (summits.binarySearch(code) >= 0 &&
            node.tags.any { it.key == "natural" && (it.value == "peak" || it.value == "volcano") }) return true
        val matches = spots[code] ?: return false
        return node.tags.any { tag ->
            when (tag.key) {
                "name" -> matches.any { it.name.equals(tag.value, ignoreCase = true) }
                "tourism" -> tag.value == "camp_site" || tag.value == "alpine_hut"
                "amenity" -> tag.value == "shelter" || tag.value == "drinking_water"
                "natural" -> tag.value == "spring"
                else -> false
            }
        }
    }
}
