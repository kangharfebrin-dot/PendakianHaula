package id.haula.trail

import org.junit.Assert.*
import org.junit.Test

class MeasureTest {
    private val a = Geo(-7.454,110.44)
    private val b = Geo(-7.444,110.44)
    private val c = Geo(-7.444,110.45)

    @Test fun undoRedoAndBranchKeepOnlyExplicitAnchors() {
        val sketch = Sketch().add(a).add(b)
        assertTrue(sketch.points.first().start)
        assertFalse(sketch.points.last().start)
        assertEquals(sketch, sketch.undo().undo().redo().redo())
        assertEquals(sketch, sketch.add(b).add(b.copy(lat = b.lat + .000001)).add(Geo(89.0, 100.0)))
        assertEquals(sketch, sketch.add(Geo(Double.NaN, 100.0)))
        assertTrue(sketch.undo().undo().dirty)
        assertFalse(Sketch().dirty)
        val fork = sketch.undo().add(c)
        assertEquals(c, fork.points.last())
        assertEquals(fork, fork.redo())
        assertEquals(listOf(a.copy(start = true), b), sketch.points)
    }

    @Test fun usesGeographicDirectionsAndDoesNotInventABearingAtRest() {
        assertEquals("0° U",directionText(a,b))
        assertEquals("90° T",directionText(b,c))
        assertEquals("180° S",directionText(b,a))
        assertEquals("270° B",directionText(c,b))
        assertEquals("—",directionText(a,a))
        assertTrue(trailDistance(127.0).endsWith(" m"))
        assertTrue(trailDistance(1100.0).endsWith(" km"))
    }

    @Test fun terrainProfileSamplesInteriorButDoesNotChangeSketchOrFillMissingHeights() {
        val anchors = Sketch().add(a).add(b).add(c).points
        val preview = measureProfile(anchors) { p ->
            when {
                p.lat in -7.451..-7.447 -> 900.0
                p.lon > 110.446 -> null
                else -> 500.0
            }
        }
        assertTrue(preview.size > anchors.size)
        assertEquals(3, anchors.size)
        assertTrue(anchors.all { it.ele == null })
        assertEquals(900.0, preview.stats().high!!, .001)
        assertNull(preview.last().ele)
        assertFalse(preview.last().estimated)
        assertTrue(preview.first().estimated)
        assertEquals(anchors.stats().distance, preview.stats().distance, .05)
        assertNull(estimatedPoint(a) { Double.NaN }.ele)
    }

    @Test fun noLineAcrossGapsAndBoundedSamplingOnLongMeasurements() {
        val points = listOf(a, b.copy(start = true), c, Geo(1.0, 130.0))
        val sampled = measureProfile(points) { 0.0 }
        assertTrue(sampled.size in 4..324)
        assertTrue(sampled[1].start)
        assertEquals(b.lat, sampled[1].lat, .000001)
        assertEquals(2, sampled.stats().segments)
        assertTrue(measureProfile(emptyList()) { error("no inputs") }.isEmpty())
    }
}
