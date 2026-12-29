package id.haula.trail

import kotlin.math.*
import org.junit.Assert.*
import org.junit.Test

class MapPlaneTest {
    private val start = Geo(-7.454321, 110.445678)

    @Test fun pivotStaysOnTheSameCoordinateEvenWhenZoomClampsOrNorthWraps() {
        var camera = MapPlane(start, 14.3, 179.6, 512)
        val marker = camera.at(145.75, -103.125)
        var x = 145.75
        var y = -103.125
        for (i in 1..240) {
            val u = sin(i * .02) * 188
            val v = cos(i * .02) * 116
            camera = camera.transform(x, y, u, v, 13 + 10 * sin(.05 * i), camera.angle + 6.25)
            assertEquals(u, camera.px(marker), .0001)
            assertEquals(v, camera.py(marker), .0001)
            assertTrue(camera.zoom in MIN_ZOOM..MAX_ZOOM)
            assertTrue(camera.angle in -180.0..180.0)
            assertTrue(camera.level in 3..19)
            x = u
            y = v
        }
    }

    @Test fun dragsAndInverseTapsUseTheSameAxesAtAllOrientations() {
        for (zoom in listOf(3.0, 11.233, 19.0, 20.0)) for (angle in -180..180 step 9) {
            val camera = MapPlane(start, zoom, angle.toDouble(), 384)
            val target = camera.at(-45.75, 121.5)
            val moved = camera.pan(52.0, -138.0)
            assertEquals(6.25, moved.px(target), .00001)
            assertEquals(-16.5, moved.py(target), .00001)
            assertTrue(distance(target, moved.at(6.25, -16.5)) < .001)
            assertTrue(distance(start, moved.pan(-52.0, 138.0).center) < .001)
        }
    }

    @Test fun rulerAndTouchRadiusScaleContinuouslyAndRespectTheArchiveLimit() {
        for (i in 30..200) {
            val plane = MapPlane(start, i / 10.0, 33.0, 512)
            val pixels = plane.barLength(188f) / plane.metersPerPixel(start)
            assertTrue(pixels in 75.0..188.01)
            if (i >= 190) assertEquals(19, plane.level)
            assertEquals(2 * plane.metersPerPixel(start),
                plane.copy(zoom=plane.zoom-1).metersPerPixel(start), 1E-9)
        }
    }

    @Test fun invalidSamplesDoNotPoisonTheCamera() {
        val plane = MapPlane(start, 17.4, 0.0, 512)
        assertSame(plane, plane.transform(Double.NaN, 0.0, 1.0, 2.0))
        assertSame(plane, plane.transform(0.0, 0.0, 0.0, 0.0, Double.POSITIVE_INFINITY))
        assertTrue(plane.pan(1E20, -1E20).center.valid())
        assertEquals(-2.0, signedAngle(179.0 - -179.0), .0001)
        assertEquals(2.0, signedAngle(-179.0 - 179.0), .0001)
    }
}
