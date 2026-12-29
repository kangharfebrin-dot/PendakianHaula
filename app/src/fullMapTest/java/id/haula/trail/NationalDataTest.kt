package id.haula.trail

import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.zip.InflaterInputStream
import kotlin.math.abs
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Test
import org.mapsforge.core.model.Tile
import org.mapsforge.map.datastore.Way
import org.mapsforge.map.reader.MapFile

/** Run with -PfullMapTest=true against local production data. No network or device needed. */
class NationalDataTest {
    private val map = File("src/compact/assets/indonesia.map")
    private val dem = File("src/main/assets/terrain.bin")
    private val source = File("../mapdata/indonesia.map")

    private fun MessageDigest.hex() = digest().joinToString("") { "%02x".format(it) }

    @Test fun allPagesDecodeToTheVerifiedMapsforgeFile() {
        AssetSlice(FileInputStream(map).channel).use { slice ->
            assertEquals(93786558L, slice.size())
            val digest = MessageDigest.getInstance("SHA-256")
            // Unaligned reads intentionally cross page boundaries.
            val block = ByteBuffer.allocate(135001)
            while (true) {
                block.clear()
                if (slice.read(block) < 0) break
                block.flip()
                digest.update(block)
            }
            assertEquals(slice.size(), slice.position())
            assertEquals("6cd421d5fb6632b5ab67a3e244d128de8f07709ce7ed1dd02d150e8508935e80",digest.hex())
        }
    }

    private fun terrain(file: File) = Terrain(AssetSlice(FileInputStream(file).channel))
    private val reference = File("../mapdata/terrain-v1.bin")

    private fun readMasks(): MutableMap<Int, ByteArray> {
        val masks = mutableMapOf<Int, ByteArray>()
        DataInputStream(File("../mapdata/trail-mask.bin").inputStream().buffered()).use { input ->
            while (input.available() > 0) {
                val key = input.readInt()
                val data = ByteArray(input.readInt())
                input.readFully(data)
                assertNull(masks.put(key, data))
            }
        }
        return masks
    }

    // Expand a square at each hit, independently of the encoder's two passes.
    private fun protectedCells(mask: ByteArray?, radius: Int): ByteArray {
        val protected = ByteArray(65536)
        if (mask == null) return protected
        val line = InflaterInputStream(mask.inputStream()).use { it.readBytes() }
        assertEquals(65536, line.size)
        for (i in line.indices) if (line[i].toInt() != 0) {
            val x = i % 256
            val y = i / 256
            for (row in maxOf(0, y - radius)..minOf(255, y + radius)) {
                protected.fill(1, row*256 + maxOf(0, x - radius), row*256 + minOf(256, x + radius + 1))
            }
        }
        return protected
    }

    @Test fun allTerrainTilesKeepTrailElevationsAndBoundOtherChanges() {
        val masks = readMasks()
        val hash = MessageDigest.getInstance("SHA-256")
        val src = AssetSlice(FileInputStream(dem).channel)
        var exact = 0L
        terrain(reference).use { old ->
            Terrain(src).use { current ->
                assertEquals(6093, current.count)
                assertEquals(old.count, current.count)
                val entries = ByteBuffer.wrap(src.bytes(8, 12 * current.count))
                val raw = ByteBuffer.allocate(2 * 65536).order(ByteOrder.LITTLE_ENDIAN)
                val heights = raw.asShortBuffer()
                repeat(current.count) {
                    hash.update(entries.array(), entries.position(), 4)
                    val key = entries.int
                    entries.position(entries.position()+8)
                    val z = key ushr 26
                    val x = key ushr 13 and 8191
                    val y = key and 8191
                    val before = requireNotNull(old.tile(z,x,y))
                    val after = requireNotNull(current.tile(z,x,y))
                    heights.clear()
                    heights.put(before)
                    hash.update(raw.array())
                    val near = protectedCells(masks.remove(key), if (z == 12) 8 else 2)
                    val limit = if (z == 12) 14 else 45
                    for (i in before.indices) {
                        val diff = abs(before[i] - after[i])
                        val keep = near[i].toInt() != 0
                        if (keep) exact++
                        if (diff > limit || (keep && diff != 0)) {
                            fail("Changed by $diff at $z/$x/$y cell $i, protected=$keep")
                        }
                    }
                }
            }
        }
        assertTrue(masks.isEmpty())
        assertEquals(16802780L, exact)
        // The source HDEM must still match the decoded heights of Haula 2.1.
        assertEquals("e25e892e7ec2a72470aa2707d32bf315a595815a1e9bd742715696f9add1cd7a", hash.hex())
    }

    // Use Mapsforge itself to decode every hiking way. This independently
    // checks the Node geometry reader used to draw the protected DEM masks.
    @Test fun allWalkingVerticesAndSegmentMidpointsPreserveElevation() {
        val reader = MapFile(AssetSlice(FileInputStream(map).channel), 1L, "id")
        val old = terrain(reference)
        val latest = terrain(dem)
        var ways = 0
        var vertices = 0
        var samples = 0
        var unavailable = 0
        val previousFilter = MapFile.wayFilterEnabled
        fun checkHeight(lat: Double, lon: Double) {
            val point = Geo(lat,lon)
            val a = old.elevation(point)
            val b = latest.elevation(point)
            if (a != b) fail("Trail elevation at $lat,$lon changed from $a to $b")
            if (a != null) samples++ else unavailable++
        }
        try {
            val sub = reader.mapFileHeader.getSubFileParameter(21)
            // The renderer normally clips shapes outside the view at z21. For this
            // archive audit, include even the buffered fragments outside each strip.
            // This test runs sequentially and restores the global setting below.
            MapFile.wayFilterEnabled = false
            reader.setMapCallback { 21.toByte() }
            val z = sub.baseZoomLevel
            val name = Regex("""\b(pendakian|pendaki|base\s*camp|trekking|treking|hiking|trail|setapak|jalur gunung|jalur puncak)\b""", RegexOption.IGNORE_CASE)
            val keys = setOf("foot", "sac_scale", "mountain_pass", "trail_visibility", "hiking")
            for (y in sub.boundaryTileTop.toInt()..sub.boundaryTileBottom.toInt()) {
                for (x in sub.boundaryTileLeft.toInt()..sub.boundaryTileRight.toInt() step 16) {
                    val a = Tile(x, y, z, 256)
                    val b = Tile(minOf(x+15, sub.boundaryTileRight.toInt()), y, z, 256)
                    for (way in requireNotNull(reader.readMapData(a,b)).ways) {
                        val hiking = trail(way) || way.tags.any {
                            it.key in keys || (it.key == "sport" && it.value == "climbing") ||
                                (it.key == "route" && it.value in listOf("hiking","walking","foot"))
                        } || (way.tags.any { it.key == "highway" } &&
                            way.tags.any { it.key == "name" && name.containsMatchIn(it.value) })
                        if (!hiking) continue
                        ways++
                        for (line in way.latLongs) for (i in line.indices) {
                            vertices++
                            val v = line[i]
                            checkHeight(v.latitude, v.longitude)
                            if (i == 0) continue
                            val u = line[i-1]
                            checkHeight((v.latitude+u.latitude)*.5, (v.longitude+u.longitude)*.5)
                        }
                    }
                }
            }
            println("Ways=$ways vertices=$vertices elevations=$samples missingInBoth=$unavailable")
            // Mapsforge emits one Way per data block. A single source record can
            // encode several parts, giving 548,249 Ways from 536,312 records.
            assertEquals(548249, ways)
            assertEquals(7577795, vertices)
            assertEquals(14606914, samples)
            assertEquals(0, unavailable)
        } finally {
            MapFile.wayFilterEnabled = previousFilter
            reader.close()
            old.close()
            latest.close()
        }
    }

    @Test fun everyCompactSampleMatchesVersionThreeExactly() {
        val src = AssetSlice(FileInputStream(dem).channel)
        val baseline = File("../mapdata/trail-terrain.bin")
        val sum = MessageDigest.getInstance("SHA-256")
        baseline.inputStream().buffered().use { stream ->
            val buffer = ByteArray(65536)
            while (true) {
                val n = stream.read(buffer)
                if (n == -1) break
                sum.update(buffer, 0, n)
            }
        }
        assertEquals("4f491ed907d28f51335c62c1b958c66ce008b02ba2d6c1d6ab4efeb1b2f50d13", sum.hex())
        terrain(baseline).use { old ->
            Terrain(src).use { current ->
                assertEquals(6093, current.count)
                assertEquals(old.count, current.count)
                val entries = ByteBuffer.wrap(src.bytes(8, 12 * current.count))
                var oldTime = 0L
                var newTime = 0L
                var samples = 0L
                repeat(current.count) {
                    val id = entries.int
                    entries.position(entries.position() + 8)
                    val z = id ushr 26
                    val x = (id ushr 13) and 8191
                    val y = id and 8191
                    val start = System.nanoTime()
                    val before = requireNotNull(old.tile(z, x, y))
                    val middle = System.nanoTime()
                    val after = requireNotNull(current.tile(z, x, y))
                    val end = System.nanoTime()
                    oldTime += middle - start
                    newTime += end - middle
                    if (!before.contentEquals(after)) fail("Changed elevation at $z/$x/$y")
                    samples += after.size
                }
                assertEquals(399310848L, samples)
                println("Host cold tile read + decode, ${current.count} tiles (ms): HDE3=${oldTime/1_000_000}, HDE4=${newTime/1_000_000}")
            }
        }
    }

    @Test fun compactGridRejectsCorruptionAndCanReadAgain() {
        val grid = TerrainGrid(compact = true)
        AssetSlice(FileInputStream(dem).channel).use { src ->
            val entries = ByteBuffer.wrap(src.bytes(8, 12 * 6093))
            for (index in listOf(0, 1359, 5512, 6092)) {
                entries.position(index * 12 + 4)
                val valid = src.bytes(entries.int.toLong(), entries.int)
                val expected = grid.decode(valid)
                for (i in listOf(0, 2, valid.size / 2, valid.lastIndex)) {
                    val bad = valid.copyOf()
                    bad[i] = (bad[i].toInt() xor 1).toByte()
                    assertThrows(IOException::class.java) { grid.decode(bad) }
                }
                assertThrows(IOException::class.java) { grid.decode(valid.copyOf(8)) }
                assertThrows(IOException::class.java) { grid.decode(valid.copyOf(valid.size - 1)) }
                assertThrows(IOException::class.java) { grid.decode(valid + 1.toByte()) }
                assertArrayEquals(expected, grid.decode(valid))
            }
        }
    }

    @Test fun rejectsDamagedElevationRecords() {
        val grid = TerrainGrid()
        for (invalid in listOf(byteArrayOf(), byteArrayOf(3), byteArrayOf(4,2), byteArrayOf(2,0,0))) {
            assertThrows(IOException::class.java) { grid.decode(invalid) }
        }
    }

    private val foot = setOf("path","track","steps","footway","bridleway","cycleway","pedestrian","via_ferrata")
    private fun trail(w: Way) = w.tags.any { it.key == "highway" && it.value in foot }
    private fun national() = NationalMap(AssetSlice(FileInputStream(map).channel))

    @Test fun surveyUsesActualNationalTilesAndNeverConnectsSeparateLegs() {
        val route=listOf(Geo(-7.465,110.435),Geo(-7.454,110.44),Geo(-7.449,110.441),
            Geo(-7.433,110.45,start=true),Geo(-7.431,110.452))
        val reader=national()
        try {
            val result=survey(route,{ reader.readMapData(it) })
            assertTrue(result.tiles>0)
            assertFalse(result.partial)
            assertEquals(route.stats().distance,result.lengths.sum(),.5)
            assertTrue(result.flags.all { it.segment in 1..2 })
        } finally { reader.close() }
    }

    @Test fun rendererSkipsOnlyDuplicateCatalogSymbolsAtHighZoom() {
        val files = File("src/main/assets")
        val peaks = files.resolve("peaks.tsv").readLines().map {
            val c = it.split('\t')
            Peak(c[0], c[1], Geo(c[2].toDouble(), c[3].toDouble()))
        }
        val pins = files.resolve("spots.tsv").readLines().map {
            val c = it.split('\t')
            Pin(c[3], Geo(c[1].toDouble(),c[2].toDouble()), c[0])
        }
        val catalog = CatalogLabels(peaks, pins)
        val reader = national()
        val render = NationalMap(AssetSlice(FileInputStream(map).channel), catalog::covers)
        var removed = 0
        var left = 0
        try {
            for (at in (peaks.take(25).map { it.at } + pins.take(10).map { it.at })) {
                val tile = Tile(tileX(at.lon,14).toInt(), tileY(at.lat,14).toInt(),14,256)
                val before = requireNotNull(reader.readMapData(tile))
                val after = requireNotNull(render.readMapData(tile))
                assertEquals(before.pois.filterNot(catalog::covers), after.pois)
                assertEquals(before.ways, after.ways)
                assertEquals(reader.readPoiData(tile).pois,render.readPoiData(tile).pois)
                removed += before.pois.size - after.pois.size
                left += after.pois.size
            }
            println("Catalog overlay: $removed duplicate symbol records / $left unaffected POI records")
            assertTrue(removed > 0)
            assertTrue(left > 0)
        } finally {
            reader.close()
            render.close()
        }
    }

    @Test fun selectedMountainTilesReturnOriginalStreamsAndSmallAccessRoads() {
        val original = MapFile(source, "id")
        val current = national()
        fun category(w: Way, type: String) = w.tags.any { tag ->
            if (type == "stream") tag.key == "waterway" && tag.value == "stream"
            else tag.key == "highway" && tag.value in setOf("service", "residential", "living_street")
        }
        val centers = File("../scripts/detail.tsv").readLines().filter { it.isNotBlank() }.map {
            val f = it.split('\t')
            tileX(f[1].toDouble(), 14).toInt() to tileY(f[0].toDouble(), 14).toInt()
        }
        assertEquals(220, centers.size)
        val seen = HashSet<Tile>()
        var streams = 0
        var roads = 0
        try {
            for ((x, y) in centers) for (i in -1..1) for (j in -1..1) {
                val tile = Tile(x+i, y+j, 14, 256)
                if (!seen.add(tile)) continue
                val before = requireNotNull(original.readMapData(tile))
                val after = requireNotNull(current.readMapData(tile))
                for (type in listOf("stream","road")) {
                    val expected = before.ways.filter { category(it,type) }
                    val actual = after.ways.filter { category(it,type) }
                    if (expected.isNotEmpty()) assertEquals("$tile $type", expected, actual)
                    if (type == "stream") streams += expected.size else roads += expected.size
                }
            }
            assertTrue(streams > 0 && roads > 0)
            println("z14 sample: ${seen.size} tiles / $streams streams / $roads access records")
        } finally {
            original.close()
            current.close()
        }
    }

    @Test fun concurrentReadersKeepTheRequestedZoomAndLayer() {
        val reader = national()
        val pool = Executors.newFixedThreadPool(4)
        try {
            val tiles = listOf(9, 11, 12, 14, 15, 18).map { z ->
                Tile(tileX(110.44, z).toInt(), tileY(-7.454,z).toInt(), z.toByte(), 256)
            }
            val expected = tiles.map { requireNotNull(reader.readMapData(it)) }
            val tasks = List(48) { i ->
                Callable {
                    val j = i % tiles.size
                    val fresh = requireNotNull(reader.readMapData(tiles[j]))
                    assertEquals(expected[j].ways, fresh.ways)
                    assertEquals(expected[j].pois, fresh.pois)
                }
            }
            pool.invokeAll(tasks).forEach { it.get() }
        } finally {
            pool.shutdownNow()
            reader.close()
        }
    }

    @Test fun allZoomGroupsKeepRoadsPathsPoiAndTerrainAcrossTheArchipelago() {
        val original = MapFile(source, "id")
        val current = national()
        val old = terrain(reference)
        val latest = terrain(dem)
        val points = listOf(
            Geo(5.89,95.32), Geo(3.59,98.67), Geo(-0.95,100.36), Geo(-1.69718,101.26465),
            Geo(-5.43,105.26), Geo(-6.175,106.827), Geo(-6.788,106.982), Geo(-7.197,109.932),
            Geo(-7.454,110.44), Geo(-7.627,111.194), Geo(-8.108,112.922), Geo(-8.35,115.50),
            Geo(-8.412,116.458), Geo(-8.74,121.81), Geo(-10.16,123.61), Geo(-0.02,109.34),
            Geo(-3.32,114.59), Geo(0.07,117.48), Geo(1.49,124.84), Geo(-5.15,119.43),
            Geo(-3.70,128.18), Geo(0.79,127.39), Geo(-0.87,131.26), Geo(-4.08,137.18),
            Geo(-2.54,140.71), Geo(-8.49,140.40)
        )
        try {
            assertEquals(original.boundingBox(), current.boundingBox())
            assertEquals(original.mapFileInfo.zoomLevelMin, current.mapFileInfo.zoomLevelMin)
            assertEquals(original.mapFileInfo.zoomLevelMax, current.mapFileInfo.zoomLevelMax)
            var roads = 0
            var poi = 0
            var paths = 0
            var samples = 0
            for (p in points) {
                assertTrue(current.boundingBox().contains(p.ll()))
                for (z in listOf(7,10,11,12,14,15,17,19)) {
                    val tile = Tile(tileX(p.lon, z).toInt(),tileY(p.lat,z).toInt(),z.toByte(),256)
                    val before = requireNotNull(original.readMapData(tile))
                    val after = requireNotNull(current.readMapData(tile))
                    val place = "at ${p.lat},${p.lon} z$z"
                    assertEquals(place, before.pois, after.pois)
                    if (z <= 11) {
                        assertEquals(place, before.ways, after.ways)
                    } else {
                        val trails = before.ways.filter(::trail)
                        assertEquals(place, trails, after.ways.filter(::trail))
                        paths += trails.size
                        roads += after.ways.count { w -> w.tags.any { it.key == "highway" && it.value == "primary" } }
                        if (z == 14) for (way in trails) for (line in way.latLongs) {
                            for (i in line.indices) {
                                val a = line[i]
                                val b = line.getOrNull(i+1) ?: a
                                for (q in listOf(Geo(a.latitude,a.longitude),
                                    Geo((a.latitude+b.latitude)*.5, (a.longitude+b.longitude)*.5))) {
                                    val h = old.elevation(q) ?: continue
                                    assertEquals("Trail point $q",h, latest.elevation(q))
                                    samples++
                                }
                            }
                        }
                    }
                    poi += after.pois.size
                }
            }
            assertTrue("No high-zoom background roads returned", roads > 0)
            assertTrue("No POIs returned", poi > 0)
            assertTrue("No paths returned", paths > 0)
            assertTrue("Few trail elevations checked ($samples)", samples > 100)
        } finally {
            old.close()
            latest.close()
            current.close()
            original.close()
        }
    }
}
