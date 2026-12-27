package id.haula.trail

import android.content.Context
import android.content.pm.PackageManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.*
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.mapsforge.core.model.Tile
import org.mapsforge.map.reader.MapFile

@RunWith(AndroidJUnit4::class)
class DeviceTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun tallScreenNeverEvictsVisibleTiles() {
        assertFalse(org.mapsforge.core.util.Parameters.SQUARE_FRAME_BUFFER)
        val cache = ViewportTileCache()
        val jobs = mutableSetOf<org.mapsforge.map.layer.queue.Job>()
        // 8 x 8 exceeds the old limit of 42 and also exercises a resize.
        for (x in 0..7) for (y in 0..7) {
            jobs.add(org.mapsforge.map.layer.queue.Job(Tile(x, y, 9, 256), false))
        }
        cache.setWorkingSet(jobs)
        assertTrue(cache.capacity >= jobs.size + 8)
        val factory = org.mapsforge.map.android.graphics.AndroidGraphicFactory.INSTANCE
        for (job in jobs) {
            val tile = factory.createTileBitmap(256, false)
            cache.put(job, tile)
            tile.decrementRefCount()
        }
        cache.setWorkingSet(jobs)
        assertTrue(jobs.all(cache::containsKey))
        cache.destroy()
    }

    @Test
    fun localMapAndTerrain() {
        val p = ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.GET_PERMISSIONS)
        assertFalse(p.requestedPermissions.orEmpty().contains("android.permission.INTERNET"))
        val map = MapFile(AssetSlice(ctx.assets, "indonesia.map"))
        val points =
            listOf(
                Geo(-7.62738, 111.1943),
                Geo(-8.42, 116.46),
                Geo(-0.9, 100.4),
                Geo(-4.08, 137.18),
                Geo(1.5, 124.8),
            )
        for (point in points) {
            assertTrue(map.boundingBox().contains(point.ll()))
            for (z in listOf(7, 10, 14)) {
                val tile =
                    Tile(tileX(point.lon, z).toInt(), tileY(point.lat, z).toInt(), z.toByte(), 256)
                val res = map.readMapData(tile)
                assertNotNull(res)
                if (z == 7) assertTrue(res!!.ways.isNotEmpty())
            }
        }
        map.close()
        val dem = Terrain(ctx.assets)
        assertTrue(dem.count > 5000)
        assertTrue((dem.elevation(points.first()) ?: 0.0) > 2600)
        assertNull(dem.elevation(Geo(51.5, -.12)))
    }

    @Test
    fun offlineTerrainProjection() {
        val center = Geo(-7.627382, 111.194315)
        val dem = Terrain(ctx.assets)
        val scene = TerrainScene(dem, center, 5300.0, listOf(center, Geo(-7.63, 111.20)))
        assertTrue(scene.high > 2600)
        assertTrue(scene.high > scene.low)
        val a = scene.render(-32f, 41f, 1.3f, 1f)
        val b = scene.render(80f, 30f, 1f, 1f)
        assertFalse(a.sameAs(b))
        assertTrue((0 until a.width step 4).count { x -> a.getPixel(x, a.height / 2) != 0 } > 50)
        a.recycle()
        b.recycle()
    }

    @Test
    fun gpxOnAndroid() {
        val track =
            Gpx.read(
                """<gpx version="1.1"><metadata><name>Haula &amp; gunung</name></metadata><trk>
            <trkseg><trkpt lat="-7.6" lon="111"/><trkpt lat="-7.61" lon="111.1"/></trkseg></trk></gpx>"""
                    .byteInputStream()
            ) {
                ctx.store.terrain?.elevation(it)
            }
        assertEquals("Haula & gunung", track.name)
        assertEquals(2, track.points.size)
        assertTrue(track.points.first().estimated)
    }

    @Test
    fun databaseAndBackup() {
        // Run only in the isolated test AVD. Use a separate Room database under a test context.

        val local =
            Store(
                object : android.content.ContextWrapper(ctx) {
                    override fun getApplicationContext(): Context = this

                    override fun getDatabasePath(name: String): File =
                        ctx.getDatabasePath("test-" + name)

                    override fun getFilesDir(): File =
                        File(ctx.filesDir, "testing").apply { mkdirs() }
                }
            )
        runBlocking {
            kotlinx.coroutines.withTimeout(12000) {
                while (!local.ready.value) kotlinx.coroutines.delay(50)
            }
            local.replace(Library(), emptyList())
            val g = Gear("Headlamp • Uji", "Lampu kepala", weight = 85.0)
            val plan = Plan("Gunung uji")
            val h = Hike("Uji", end = now())
            val t =
                Trail("Simulasi", List(8000) { Geo(-7.1 + it * .00001, 110.1, time = it * 1000L) })
            local.save(g)
            local.save(plan)
            local.save(h)
            local.save(t)
            local.change(
                Sample(
                    hike = h.id,
                    lat = -7.0,
                    lon = 110.0,
                    altitude = 560.0,
                    time = now(),
                    accuracy = 5.0,
                )
            ) {
                it
            }
            local.flush()
            assertNull(local.error.value)
            val original = local.data
            for (pwd in listOf("", "uji-lokal-haula")) {
                val buffer = ByteArrayOutputStream()
                local.archive(buffer, pwd)
                local.replace(Library(), emptyList())
                val bytes = buffer.toByteArray()
                if (pwd.isNotEmpty()) {
                    assertTrue(
                        runCatching { local.restore(bytes.inputStream(), "wrong-password") }
                            .isFailure
                    )
                    assertTrue(local.data.gear.isEmpty())
                }
                assertTrue(
                    runCatching { local.restore(bytes.copyOf(bytes.size / 2).inputStream(), pwd) }
                        .isFailure
                )
                local.restore(bytes.inputStream(), pwd)
                assertEquals(original.gear, local.data.gear)
                assertEquals(original.trails.first().points, local.data.trails.first().points)
                assertEquals(1, local.path(h.id).size)
            }
        }
    }
}
