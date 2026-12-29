package id.haula.trail

import kotlin.math.*
import org.junit.Assert.*
import org.junit.Test

class ProjectedTrackTest {
    private fun at(n: Int, gap: Boolean = false) = Geo(0.0, n/EARTH/RAD, n*.1, start = gap)
    private fun ProjectedTrack.markers(origin: Geo, width: Int, step: Int): List<TrackGuide> {
        val scale = EARTH * 2*PI
        val guides = mutableListOf<TrackGuide>()
        guides(scale,tileX(origin.lon,0)*scale,scale/2 - 10,width,20,step,guides::add)
        return guides
    }

    @Test fun arrowsAndKilometresNeverCrossBreaks() {
        val points = listOf(at(0),at(1100),at(9000,true),at(10100))
        val track = ProjectedTrack(points)
        assertEquals(points.stats().distance,track.meters.last(),.001)
        assertEquals(-1,track.grade[2].toInt())
        val marks = track.markers(at(-50),12000,1000)
        assertEquals(4,marks.size)
        assertEquals(listOf(0L,1000L,0L,2000L),marks.map { it.distance })
        assertTrue(marks.all { it.ux > .999f && abs(it.uy) < .01f })
        assertTrue(marks.none { it.x in 1151f..9049f })
        val reversed = ProjectedTrack(reversePath(points)).markers(at(-50),12000,1000)
        assertTrue(reversed.all { it.ux < -.999f })
    }

    @Test fun blockBoundsIncludeFirstIncomingEdgeAndCullFarAwayBlocks() {
        val points = List(1024) { if (it < 128) at(it-10000) else at(it+10000) }
        val data = ProjectedTrack(points)
        val scale = EARTH*2*PI
        val seen = mutableListOf<Int>()
        data.visible(scale,scale/2-200,scale/2-200,400,400) { a,b ->
            assertTrue(b > a)
            seen.add(a)
        }
        assertEquals(listOf(128),seen)
        val marked = data.markers(at(-200),400,100)
        assertTrue(marked.size in 7..9)
        val disconnected = ProjectedTrack(points.mapIndexed { i,p -> p.copy(start = i == 128) })
        assertTrue(disconnected.markers(at(-200),400,100).isEmpty())
    }

    @Test fun denseAndSparseTracksKeepIdenticalPositionsAndScaleIntervals() {
        val dense = ProjectedTrack(List(101) { at(it*25) })
        val sparse = ProjectedTrack(listOf(at(0),at(2500)))
        val a = dense.markers(at(-10),3000,500)
        val b = sparse.markers(at(-10),3000,500)
        assertEquals(9,a.size)
        assertEquals(a.size,b.size)
        for (i in a.indices) {
            assertEquals(a[i].distance,b[i].distance)
            assertEquals(a[i].x,b[i].x,.001f)
            assertEquals(a[i].y,b[i].y,.001f)
        }
        assertTrue(guideStep(12)>guideStep(16))
        val marker = ProjectedTrack(listOf(at(0),at(5000000))).markers(at(4200000),400,100)
        assertTrue(marker.size in 7..9)
    }
}
