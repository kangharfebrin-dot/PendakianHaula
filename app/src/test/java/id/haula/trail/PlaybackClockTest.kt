package id.haula.trail

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class PlaybackClockTest {
    private fun track(steps: Int = 10) = RouteIndex(List(steps + 1) { i ->
        val fraction = (i.toDouble()/steps).pow(2)
        Geo(-7.0 + fraction*.045, 110.0, 100 + 600*fraction, 1000 + (100000*fraction).roundToLong())
    })

    @Test fun directionOnlyUsesTheCurrentLegAndRejectsStationarySamples() {
        val route = RouteIndex(listOf(Geo(0.0,110.0),Geo(0.0,110.01),
            Geo(-7.2,108.5,start=true),Geo(-7.19,108.5),Geo(-7.18,108.5)))
        assertEquals(90.0,PlaybackClock(route,null,route.point(1.0)).heading()!!,.01)
        assertEquals(0.0,PlaybackClock(route,null,route.point(2.0)).heading()!!,.01)
        val still = RouteIndex(listOf(Geo(-7.2,108.5),Geo(-7.2,108.5)))
        assertNull(PlaybackClock(still,null,still.point(0.0)).heading())
    }

    @Test fun progressIsIndependentOfRefreshAndSamplingDensity() {
        val base = track(1)
        for (route in listOf(base, track(143), track(100_000))) {
            val pace = previewPace(route.distance)
            assertEquals(124.0, route.distance / pace, 1.0)
            for (hz in listOf(24, 30, 60, 90, 120, 144)) {
                val clock = PlaybackClock(route, null, route.point(0.0))
                var last = -1.0
                for (i in 0..hz*5) {
                    val next = clock.frame(i * 1_000_000_000L / hz, 1.0)
                    assertTrue(next.along > last)
                    assertEquals(pace * i / hz, next.along, .00001)
                    last = next.along
                }
                assertTrue(distance(base.at(5*pace).at, clock.point.at) < .01)
            }
        }
    }

    @Test fun speedChangesDoNotRestartAndMissedFramesDoNotTeleport() {
        val route = track()
        val begin = route.at(101.25)
        val clock = PlaybackClock(route, null, begin)
        assertEquals(begin, clock.frame(1_000_000, 1.0))
        val pace = previewPace(route.distance)
        val a = clock.frame(21_000_000, .5)
        assertEquals(begin.along + .01 * pace, a.along, .00001)
        val b = clock.frame(41_000_000, 2.0)
        assertEquals(a.along + .04 * pace, b.along, .00001)
        val c = clock.frame(91_000_000_000, 1.0, 4.0)
        assertEquals(b.along + .2, c.along, .00001)
        val paused = PlaybackClock(route, null, c)
        assertEquals(c, paused.frame(200_000_000_000, 1.0))
        assertEquals(c, paused.frame(200_000_000_000, 1.0))
        assertEquals(c, paused.frame(200_000_001_000, Double.NaN))
    }

    @Test fun selectedFractionalEndsAreExactAndRestartAtTheCorrectEdge() {
        val route = track(3)
        val part = RoutePart(route.at(312.345), route.at(820.345))
        val clock = PlaybackClock(route, part, part.end)
        assertEquals(part.start, clock.point)
        for (i in 0..1200) clock.frame(i * 43_000_000L, 1.0)
        assertTrue(clock.done)
        assertEquals(part.end, clock.point)
        assertTrue(clock.point.at.time > 1000)
        assertTrue(clock.point.at.ele != null)
        assertEquals(part.start, PlaybackClock(route, part, route.point(0.0)).point)
        val tiny = RoutePart(route.at(0.0),route.at(1.01))
        val playback = PlaybackClock(route,tiny,tiny.start)
        for (i in 0..600) playback.frame(i * 25_000_000L,1.0)
        assertFalse(playback.done)
        assertTrue(playback.point.along > .9)
    }

    @Test fun breaksAndDuplicatePointsNeverBecomeStraightEdges() {
        val a = Geo(-7.0,110.0,122.0,500L)
        val b = a.copy(lat = -7.001, time = 0)
        val c = Geo(-7.90,111.0,null,8000L,start = true)
        val d = c.copy(lat = -7.901, start = false, time=10000L)
        val points = listOf(a,a,b,c,d,d)
        val route = RouteIndex(points)
        val clock = PlaybackClock(route, null, route.point(0.0))
        var held = 0
        var after = false
        for (i in 0..3000) {
            val q = clock.frame(i*16_000_000L,1.0)
            assertTrue(q.at.lon == a.lon || q.at.lon == c.lon)
            if (q.index in 1.1..1.9) assertEquals(0L,q.at.time)
            if (q.index == 2.0) held++
            if (q.segment == 1 && !after) {
                assertEquals(c, q.at)
                after = true
            }
        }
        assertTrue(held >= 28)
        assertTrue(after && clock.done)
        assertEquals(route.last,clock.point.index,0.0)
        assertEquals(points, route.points)
        val still = RouteIndex(listOf(a,a,a))
        val zero = PlaybackClock(still, null, still.point(0.0))
        zero.frame(0L,1.0)
        zero.frame(1L,1.0)
        assertTrue(zero.done)
    }

    @Test fun chartFiltersWaypointsAtIdenticalDistancesBySegment() {
        val a = Geo(-7.0,110.0)
        val route = RouteIndex(listOf(a, a.copy(lat=-7.01), a.copy(lon=111.0,start=true),
            a.copy(lat=-7.02,lon=111.0)))
        val marker = route.segment(0).end.along
        val left = Milestone(Pin("A",a),marker,1,0)
        val right = Milestone(Pin("B",a),marker,2,1)
        val stops = listOf(left,right)
        assertEquals(listOf(right),profileStops(stops,route.segment(1)))
        assertEquals(listOf(left),profileStops(stops,route.segment(0)))
        assertEquals(stops,profileStops(stops,null))
    }
}
