package id.haula.trail

import android.content.res.AssetManager
import org.mapsforge.core.model.Tile
import org.mapsforge.map.datastore.MapReadResult
import kotlin.math.*

/** Context lines are map features. They never enter the route or recorder. */
internal class TerrainDetails(
    val streams: List<FloatArray>,
    val paths: List<FloatArray>,
    val names: List<Pair<String, FloatArray>>,
    val limited: Boolean,
)

/** The national archive is local and immutable. Open a separate channel from the
 * 2D worker pool, keep a bounded neighbourhood, then close it before drawing. */
internal fun TerrainScene.readDetails(
    assets: AssetManager, peaks: List<Peak>, pins: List<Pin>, check: () -> Unit = {},
): TerrainDetails {
    AssetSlice(assets, "indonesia.map").use { src ->
        val map = NationalMap(src)
        try { return details(peaks,pins,{ map.readMapData(it) },check) }
        finally { map.close() }
    }
}

internal fun TerrainScene.details(
    peaks: List<Peak>, pins: List<Pin>, read: (Tile) -> MapReadResult?, check: () -> Unit = {},
): TerrainDetails {
    val names = ArrayList<Pair<String,FloatArray>>()
    fun name(text: String, p: Geo) {
        if (names.size >= 18 || text.isBlank()) return
        val pt = surface(listOf(p),context=true).firstOrNull() ?: return
        if (names.none { it.first == text }) names.add(text.take(24) to pt)
    }
    val area = min(175000.0,radius*1.65)
    peaks.asSequence().filter { abs(it.at.lat-center.lat) <= area/(EARTH*RAD) }
        .filter { distance(it.at,center) <= area }
        .sortedBy { distance(it.at,center) }.take(6).forEach { name(it.name,it.at) }
    for (pin in pins) {
        if (names.size >= 18) break
        name(pin.name,pin.at)
    }
    val streams = ArrayList<Geo>()
    val paths = ArrayList<Geo>()
    val seen = HashSet<Long>()
    val z = when {
        radius <= 3400 -> 14
        radius <= 7000 -> 13
        radius <= 14000 -> 12
        else -> return TerrainDetails(emptyList(),emptyList(),names,true)
    }
    val x = tileX(center.lon,z)
    val y = tileY(center.lat,z)
    val span = area*(1 shl z)/(2*PI*EARTH*cos(center.lat*RAD))
    val tiles = buildList {
        for (v in floor(y-span).toInt()..floor(y+span).toInt())
            for (u in floor(x-span).toInt()..floor(x+span).toInt())
                add(Tile(u,v,z.toByte(),256))
    }.sortedBy { hypot(it.tileX+.5-x,it.tileY+.5-y) }
    var limited = false
    var remaining = 48_000
    tileLoop@ for (tile in tiles) {
        check()
        val data = read(tile)
        if (data == null) { limited = true; continue }
        for (way in data.ways) {
            var kind = 0
            var skip = false
            for (tag in way.tags) when (tag.key) {
                "highway" -> when (tag.value) {
                    "path","track","steps","bridleway","footway" -> kind = 1
                }
                "waterway" -> if (tag.value == "river" || tag.value == "stream") kind = 2
                "access","foot" -> if (tag.value == "no" || tag.value == "private") skip = true
                "area" -> if (tag.value == "yes") skip = true
            }
            if (kind == 0 || skip) continue
            val dest = if (kind == 1) paths else streams
            for (line in way.latLongs) {
                if (line.size < 2) continue
                val key = (line.contentHashCode().toLong() shl 32) xor (line.size.toLong() shl 2) xor kind.toLong()
                if (!seen.add(key)) continue
                for ((index,pt) in line.withIndex()) {
                    if (--remaining < 0) { limited = true; break@tileLoop }
                    dest.add(Geo(pt.latitude,pt.longitude,start=index==0))
                }
            }
        }
    }
    check()
    val water = surface(streams,context=true,limit=32_000)
    val trails = surface(paths,context=true,limit=32_000)
    return TerrainDetails(water,trails,names,limited || water.size==32_000 || trails.size==32_000)
}
