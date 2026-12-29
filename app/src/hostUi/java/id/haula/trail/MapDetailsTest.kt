package id.haula.trail

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Tag
import org.mapsforge.core.model.Tile
import org.mapsforge.map.datastore.MapReadResult
import org.mapsforge.map.datastore.Way
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w390dp-h820dp-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MapDetailsTest {
    @Test fun inspectStepsBridgeAndAccessAcrossTileSeamsInBothPalettes() {
        for (z in listOf(16,19)) {
            val plane = MapPlane(Geo(0.0,0.0),z.toDouble(),0.0,256)
            val lines = TrailLines(1f)
            val tile = 1 shl (z-1)
            val data = MapReadResult()
            fun add(y: Double, type: String, vararg extra: Tag) {
                val a = plane.at(-115.0,y).ll()
                val b = plane.at(115.0,y).ll()
                data.ways.add(Way(0,listOf(Tag("highway",type),*extra),arrayOf(arrayOf(a,b)),null))
            }
            add(35.0,"steps")
            add(89.0,"path",Tag("bridge","yes"))
            add(135.0,"steps",Tag("access","private"))
            add(181.0,"track",Tag("foot","no"))
            add(225.0,"track",Tag("access","destination"))
            for (dx in -1..0) lines.collect(Tile(tile+dx,tile,z.toByte(),256),data)
            val rotated = plane.copy(zoom=plane.zoom+.75,angle=-121.25)
            fun read(x: Double,y: Double): TrailDetail? {
                val p = plane.at(x,y)
                return lines.nearest(rotated.at(rotated.px(p),rotated.py(p)),rotated)
            }
            for (x in listOf(-12.0,0.0,12.0)) {
                assertEquals(TrailDetail.Stairs,read(x,35.0))
                assertEquals(TrailDetail.Bridge,read(x,89.0))
                assertEquals(TrailDetail.Private,read(x,135.0))
                assertEquals(TrailDetail.Closed,read(x,181.0))
                assertEquals(TrailDetail.Destination,read(x,225.0))
                assertNull(read(x,62.0))
            }
            for (night in listOf(false,true)) {
                val bitmap = Bitmap.createBitmap(512,256,Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                val origin = Point(plane.scale*.5-256,plane.scale*.5)
                fun draw(): IntArray {
                    bitmap.eraseColor(0)
                    lines.draw(canvas,z,256,origin,night)
                    return IntArray(512*256).also { bitmap.getPixels(it,0,512,0,0,512,256) }
                }
                val first = draw()
                assertArrayEquals(first,draw())
                assertTrue((146..366).all { bitmap.getPixel(it,35) != 0 && bitmap.getPixel(it,89) != 0 })
                assertTrue((146..366).all { bitmap.getPixel(it,135) == 0 && bitmap.getPixel(it,181) == 0 })
                assertTrue((146..366).map { bitmap.getPixel(it,32) }.distinct().size > 1)
                assertNotEquals(bitmap.getPixel(257,89),bitmap.getPixel(257,86))
                bitmap.recycle()
            }
        }
    }

    @Test fun ringsMatchLocalDistanceAndTiltedTerrainCanReturnToTheSameFrame() {
        for (p in listOf(Geo(-8.5,116.4),Geo(5.0,97.0),Geo(-4.0,138.0))) {
            for (z in listOf(11.0,13.5,15.0,17.8,20.0)) {
                val plane = MapPlane(p,z,81.0,512)
                val ring = plane.barLength(220f) * 2.0
                val marker = plane.at(ring / plane.metersPerPixel(p), 0.0)
                assertEquals(ring,distance(p,marker),maxOf(.01,ring*.001))
            }
        }
        val app = RuntimeEnvironment.getApplication()
        val demo = listOf(Geo(-7.454,110.44),Geo(-7.452,110.446),Geo(-7.46,110.45,start=true))
        val model = TerrainScene(requireNotNull(app.store.terrain),demo.first(),3500.0,demo)
        val first = model.render(32f,44f,1.4f,1f,demo)
        assertEquals(800,first.width)
        assertEquals(760,first.height)
        val next = model.render(137f,65f,.8f,2.2f)
        assertFalse(first.sameAs(next))
        val restored = model.render(32f,44f,1.4f,1f,demo)
        assertTrue(first.sameAs(restored))
        for (image in listOf(first,next,restored)) image.recycle()
    }
    @Test fun rotatePreviewAndSettleInDenseSlopeModeAtPhoneAspect() {
        val terrain = requireNotNull(RuntimeEnvironment.getApplication().store.terrain)
        val center = Geo(-7.454,110.44)
        val points = listOf(center.copy(lat=-7.459),center,center.copy(lat=-7.449))
        val scene = TerrainScene(terrain,center,4800.0,points)
        val quick = TerrainRaster.fit(1220,2712,true,4f,true)
        val quality = TerrainRaster.fit(1220,2712,false,4f,true)
        val time = mutableListOf<Long>()
        for (i in 0..10) {
            val start = System.nanoTime()
            val preview = scene.render(TerrainPose(-50f+i*5,58f,4f),1.1f,quick,slopeMap=true)
            if (i>1) time.add(System.nanoTime()-start)
            preview.recycle()
        }
        val pose = TerrainPose(0f,58f,4f)
        val start = System.nanoTime()
        val hd = scene.render(pose,1.1f,quality,slopeMap=true)
        val elapsed = System.nanoTime()-start
        val pixels = IntArray(hd.width*hd.height)
        hd.getPixels(pixels,0,hd.width,0,0,hd.width,hd.height)
        val ink = pixels.count { it==0xff332e91.toInt() }
        println("Slope view ${hd.width} x ${hd.height}, GPX pixels $ink, preview median ${time.sorted()[4]/1e6} ms, settled ${elapsed/1e6} ms")
        assertTrue(ink > 500)
        assertTrue(pixels.count { it!=0 } > pixels.size/2)
        System.getProperty("haula.screens")?.let { folder ->
            val dir = java.io.File(folder)
            dir.mkdirs()
            java.io.File(dir,"lereng-hd.png").outputStream().use { hd.compress(Bitmap.CompressFormat.PNG,100,it) }
        }
        hd.recycle()
    }

    @Test fun hdUsesTheNativeTerrainAndContoursPreserveTheTrackAndGpxBreak() {
        val app = RuntimeEnvironment.getApplication()
        val terrain = requireNotNull(app.store.terrain)
        val center = Geo(-7.454,110.44)
        val source = listOf(center.copy(lat=-7.465),center.copy(lat=-7.446),
            center.copy(lon=110.45,start=true),center.copy(lat=-7.45,lon=110.445))
        val scene = TerrainScene(terrain,center,4800.0,source)
        assertTrue(scene.n > 104)
        val path = scene.surface(source)
        assertTrue(path.size > source.size)
        assertEquals(2,path.count { it[3] == 1f })
        val quality = TerrainRaster.fit(1220,1410,false,2.5f)
        val pose = TerrainPose(-16f,58f,2.5f)
        val a = scene.render(pose,1.1f,quality,contours=true)
        val b = scene.render(pose,1.1f,quality,contours=false)
        assertTrue(a.width >= 1220 && a.height >= 1410)
        val first = IntArray(a.width*a.height)
        val other = IntArray(first.size)
        a.getPixels(first,0,a.width,0,0,a.width,a.height)
        b.getPixels(other,0,b.width,0,0,b.width,b.height)
        val pathInk = 0xffed5118.toInt()
        val before = other.count { it == pathInk }
        val changed = first.indices.count { first[it] != other[it] }
        println("HD terrain ${a.width} x ${a.height}, ${scene.n} cells per edge, ${path.size} surface points, $before GPX pixels, $changed contour pixels")
        assertTrue(before > 200)
        assertEquals(before,first.count { it == pathInk })
        assertTrue(changed > 2000)
        assertTrue(changed < first.size * .55)
        System.getProperty("haula.screens")?.let { folder ->
            val dir = java.io.File(folder)
            dir.mkdirs()
            java.io.File(dir, "medan-hd.png").outputStream().use { a.compress(Bitmap.CompressFormat.PNG,100,it) }
        }
        a.recycle()
        b.recycle()
        var steps = 0
        assertThrows(java.util.concurrent.CancellationException::class.java) {
            scene.render(pose,1.1f,quality) {
                if (++steps == 8) throw java.util.concurrent.CancellationException()
            }
        }
    }
}
