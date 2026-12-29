package id.haula.trail

import kotlin.math.*
import org.junit.Assert.*
import org.junit.Test

class TerrainCameraTest {
    @Test fun rendersAtScreenAspectWithinABoundedMemoryBudget() {
        for ((w,h) in listOf(390 to 455, 1220 to 1810, 2712 to 1220, 2560 to 3200, 4000 to 1700)) {
            val quick = TerrainRaster.fit(w,h,true,2f)
            val sharp = TerrainRaster.fit(w,h,false,2f)
            assertTrue(quick.width * quick.height <= 245000)
            assertTrue(sharp.width * sharp.height <= 2560000)
            assertTrue(sharp.width * sharp.height > 800*760)
            assertTrue(max(sharp.width,sharp.height) <= 2048)
            assertEquals(w.toDouble()/h, sharp.width.toDouble()/sharp.height,.006)
            assertTrue(sharp.width > quick.width && sharp.height > quick.height)
        }
    }

    @Test fun denseCloseUpUsesSparePixelsOnlyAfterMotionStops() {
        val w = 1220; val h = 2712
        assertEquals(TerrainRaster.fit(w,h,true,5f),TerrainRaster.fit(w,h,true,5f,true))
        assertEquals(TerrainRaster.fit(w,h,false,1f),TerrainRaster.fit(w,h,false,1f,true))
        val standard = TerrainRaster.fit(w,h,false,5f)
        val detailed = TerrainRaster.fit(w,h,false,5f,true)
        assertTrue(detailed.height > standard.height)
        assertTrue(detailed.height <= 2560 && detailed.width * detailed.height <= 3300000)
        assertEquals(w.toDouble()/h,detailed.width.toDouble()/detailed.height,.001)
    }

    @Test fun twoFingerPanAndPinchRetainFocalPointThroughTurns() {
        val p = TerrainPose(tilt=49f)
        val q = p.move(.14f,-.1f,.08f,.03f,2f,0f)
        assertEquals(.22f,q.x + 2*.14f,.0001f)
        assertEquals(-.07f,q.y - 2*.1f,.0001f)
        val r = p.move(.1f,.1f,0f,0f,2f,35f).move(.1f,.1f,0f,0f,.5f,-35f)
        assertEquals(p.angle,r.angle,.0001f)
        assertEquals(p.x,r.x,.0001f)
        assertEquals(p.y,r.y,.0001f)
        assertEquals(8f,p.zoomBy(30f).zoom,0f)
        assertEquals(.6f,p.zoomBy(.01f).zoom,0f)
        assertEquals(86f,p.orbit(82f,-8f).tilt,0f)
        assertEquals(12f,p.orbit(1f,9f).tilt,0f)
        assertEquals(p,p.zoomBy(Float.NaN))
        assertEquals(p,p.move(Float.NaN,0f,0f,0f,1f,12f))
    }

    @Test fun contoursStayCoarserOnTheCoarseDem() {
        assertEquals(100,contourInterval(5500.0,1f,true))
        assertEquals(25,contourInterval(5500.0,4f,true))
        assertEquals(10,contourInterval(5500.0,8f,true))
        assertEquals(50,contourInterval(5500.0,8f,false))
        assertEquals(200,contourInterval(80_000.0,1f,true))
    }
}
