package id.haula.trail

import java.io.File
import java.io.FileInputStream
import kotlin.math.*
import org.junit.Assert.*
import org.junit.Test

/** Public points and the actual national assets. No private route or live device required. */
class AndongProfileTest {
    private val peak=Geo(-7.388670,110.371554)
    private val west=Geo(-7.389376,110.368703)
    private val east=Geo(-7.386952,110.372795)
    private val spots=File("src/main/assets/spots.tsv").readLines().mapNotNull {
        val cols=it.split('\t')
        val a=cols.getOrNull(1)?.toDoubleOrNull() ?: return@mapNotNull null
        val b=cols.getOrNull(2)?.toDoubleOrNull() ?: return@mapNotNull null
        Geo(a,b).takeIf { point->distance(point,peak)<1250 }?.let { point -> cols[3] to point }
    }.toMap()
    private fun asset(name:String) = AssetSlice(FileInputStream("src/main/assets/$name").channel)

    @Test fun examineTheLocalSummitAndAccessPaths() {
        val map=NationalMap(AssetSlice(FileInputStream("src/compact/assets/indonesia.map").channel))
        try {
            CorridorGrid(asset("corridors.bin")).use { grid ->
                Terrain(asset("terrain.bin"),grid).use { dem ->
                    val targets=spots+mapOf("Puncak Andong" to peak,"Puncak Makam" to west,"Puncak Alap-alap" to east)
                    val network=FootNetwork.load(targets.values.toList(),true,{map.readMapData(it)})
                    assertFalse(network.partial)
                    val paths=targets.mapNotNull { (label,at) ->
                        val line=network.trace(listOf(at,peak))
                        val near=line?.first()?.let { distance(it,at).roundToInt() }
                        val d=line?.stats()?.distance?.roundToInt()
                        val model=dem.surfaceHeight(at)
                        println("Andong • $label • DEM ${dem.elevation(at)} • surface $model • first offset $near • path $d")
                        line
                    }
                    assertTrue(paths.isNotEmpty())
                    assertTrue(dem.surfaceHeight(peak)!! in 1400.0..1900.0)
                    val reference=paths.maxBy { it.stats().distance }
                    val review=compareTrace(reference,{map.readMapData(it)})
                    assertEquals(reference.size,review.checked)
                    assertEquals(0,review.skipped)
                    assertEquals(0,review.outside)
                    assertTrue(review.median!!<2.0)
                    assertTrue(review.farthest in reference)
                    val atPeak=reference.last()
                    val elev=reference.map { it.copy(ele=dem.surfaceHeight(it)) }.stats()
                    println("Andong longest ${reference.size} vertices • $elev • at peak ±${distance(atPeak,peak)} m")
                    assertTrue(distance(atPeak,peak)<18.0)
                }
            }
        } finally { map.close() }
    }
}
