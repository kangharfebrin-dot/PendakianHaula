package id.haula.trail

import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.*
import org.junit.Assert.*
import org.junit.Test

class RouteIndexTest {
    private fun p(x: Double, z: Double?, start: Boolean = false, time: Long = 0L) =
        Geo(0.0, x/EARTH/RAD, z, time, start)

    @Test fun demoGpxKeepsItsBreakAndWaypointsThroughExplorerAndExport() {
        val trail = checkNotNull(javaClass.getResourceAsStream("/Simulasi-Penjelajah.gpx")).use {
            Gpx.read(it) { error("Demo elevations must be self-contained") }
        }
        assertTrue(trail.name.startsWith("SIMULASI"))
        assertEquals(listOf("Pos Cemara", "Batu besar"), trail.pins.map { it.name })
        assertEquals(181, trail.points.size)
        assertEquals(listOf(0,112), trail.points.indices.filter { trail.points[it].start })
        val route = RouteIndex(trail.points)
        assertEquals(2, route.segments)
        assertEquals(5143.23, route.distance, 0.2)
        assertEquals(4_296_000L, route.totals.duration)
        assertEquals(1185.0, route.totals.up, 1.0)
        assertEquals(219.0, route.totals.down, 1.0)
        assertEquals(5, route.climbs.size)
        assertEquals(12, RouteSplits(route,500).count)
        assertEquals(listOf(0,1), trail.pins.map { route.nearest(it.at,1.0)?.segment })
        val bytes = java.io.ByteArrayOutputStream()
        Gpx.write(trail, bytes)
        val again = Gpx.read(bytes.toByteArray().inputStream())
        assertEquals(trail.name, again.name)
        assertEquals(trail.points, again.points)
        // GPX carries waypoint data. IDs and creation times belong to each local import.
        assertEquals(trail.pins.size, again.pins.size)
        trail.pins.zip(again.pins).forEach { (original, imported) ->
            assertEquals(original.name, imported.name)
            assertEquals(original.type, imported.type)
            assertEquals(original.note, imported.note)
            assertEquals(original.at, imported.at)
            assertNotEquals(original.id, imported.id)
        }
    }

    @Test fun sparseEdgesKeepTheirFractionalEndpointsAndTime() {
        val input = listOf(p(0.0,100.0,true,5000), p(2500.0,350.0,false,2505000))
        val index = RouteIndex(input)
        val parts = RouteSplits(index,500)
        assertEquals(5,parts.count)
        for (i in 0..4) {
            val split = parts.part(i)
            assertEquals(500.0,split.length,1e-5)
            assertEquals(50.0,split.gain,1e-5)
            assertEquals(10.0,split.grade!!,1e-5)
            assertEquals(500000L,split.elapsed!!)
            val copy = index.slice(split)
            assertEquals(2,copy.size)
            assertTrue(copy.first().start && !copy.last().start)
        }
        assertEquals(3,RouteSplits(index,1000).count)
        assertEquals(1,RouteSplits(index,5000).count)
        assertEquals(index.totals,input.stats())
        assertEquals(input,index.slice(index.segment(0)))
        assertEquals(10.0,index.slope(index.at(1111.0))!!,1e-7)
        assertEquals(1111.0,index.nearest(p(1111.0,null),.1)!!.along,1e-6)
    }

    @Test fun breaksHaveTwoSidesAndCannotBeSavedAsAConnectingEdge() {
        val input = listOf(p(0.0,100.0), p(600.0,140.0), p(5000.0,3700.0,true),
            p(5600.0,3680.0), p(6300.0,3690.0,true))
        val index = RouteIndex(input)
        val left = index.segment(0).end
        val right = index.segment(1).start
        assertEquals(left.along,right.along,0.0)
        assertEquals(left,index.at(left.along))
        assertEquals(right,index.at(left.along,1))
        assertEquals(right,index.nearest(input[2],.1))
        assertEquals(left,index.point(1.99))
        assertNull(index.nearest(p(1800.0,0.0),500.0))
        assertTrue(runCatching { index.slice(RoutePart(left,right)) }.isFailure)
        assertEquals(1200.0,index.distance,1e-5)
        assertEquals(1,index.climbs.size)
        assertEquals(40.0,index.totals.up,1e-6)
        assertEquals(20.0,index.totals.down,1e-6)
        assertEquals(3,RouteSplits(index,0).count)
        val parts = RouteSplits(index,500)
        assertEquals(5,parts.count)
        assertEquals(1,index.slice(parts.part(4)).size)
        val rows = (0 until parts.count).map(parts::part)
        assertTrue(rows.all { it.start.segment == it.end.segment })
        assertEquals(1200.0,rows.sumOf { it.length },1e-5)
        assertEquals(40.0,rows.sumOf { it.gain },1e-6)
        assertEquals(20.0,rows.sumOf { it.loss },1e-6)
    }

    @Test fun gradeAndHillsRespectMissingSamplesAndDrops() {
        val route = RouteIndex(listOf(p(0.0,100.0),p(200.0,160.0),p(300.0,150.0),p(400.0,190.0),
            p(500.0,178.0),p(700.0,218.0),p(715.0,null),p(730.0,505.0),p(800.0,600.0)))
        assertEquals(2,route.climbs.size)
        assertEquals(90.0,route.climbs[0].end.at.ele!! - route.climbs[0].start.at.ele!!,1e-4)
        assertEquals(40.0,route.climbs[1].gain,1e-4)
        assertEquals(8,route.highest)
        assertEquals(0,route.lowest)
        assertNull(route.slope(route.point(5.0)))
        assertNull(route.at(720.0).at.ele)
        assertEquals(30.0,route.grades[4],1e-5)
        assertEquals(route.distance,route.grades.sum(),1e-5)
        assertArrayEquals(intArrayOf(0,1,1,2,2,3), doubleArrayOf(-.06,-.05,.04,.05,.14,.15).map(::gradeBand).toIntArray())
    }

    @Test fun flatOrUnknownAtRepeatedCoordinatesNeverDividesByZero() {
        val index = RouteIndex(listOf(p(0.0,null),p(0.0,null),p(0.0,null,true)))
        assertEquals(-1,index.highest)
        assertNull(index.slope(index.at(0.0)))
        assertEquals(2,RouteSplits(index,500).count)
        assertEquals(0.0,index.distance,0.0)
        assertEquals(0.0,index.at(-5.0).index,0.0)
        assertEquals(2.0,index.at(7.0).index,0.0)
        assertNull(index.segment(0).elapsed)
    }

    @Test fun largeTrackPreservesTheInputAndChecksCancellation() {
        val pts = List(150000) { i -> p(i*1.5, (i%400).toDouble(),i%30000==0) }
        var checked = 0
        val index = RouteIndex(pts) { checked++ }
        assertTrue(checked > 200)
        assertSame(pts,index.points)
        assertEquals(5,index.segments)
        val splits = RouteSplits(index,1000)
        assertEquals(225,splits.count)
        assertEquals(index.distance,(0 until splits.count).sumOf { splits.part(it).length },.001)
        assertEquals(30000,index.slice(index.segment(4)).size)
        assertTrue(runCatching { RouteIndex(pts) { error("cancel") } }.isFailure)
    }

    @Test fun bendsAreDirectionalAndNeverJumpToAnotherSegment() {
        val normal = listOf(Geo(0.0,0.0),Geo(.001,0.0),Geo(.001,.001),
            Geo(1.0,1.0,start = true),Geo(1.0,1.001),Geo(1.001,1.001))
        val route = RouteIndex(normal)
        val bends = route.bends()
        assertEquals(2,bends.size)
        assertEquals(90.0,bends[0].angle,1e-4)
        assertEquals(-90.0,bends[1].angle,1e-3)
        assertNull(bends.aheadOf(route.point(1.5)))
        assertEquals(bends[1],bends.aheadOf(route.point(3.0)))
        val straight = RouteIndex(List(1000) { i -> p(i.toDouble(), 100.0) })
        assertTrue(straight.bends().isEmpty())
    }

    @Test fun scheduleAddsPausesOnlyBeforeTheEndAndUsesArrivalDate() {
        val pace = WalkPace(3.0,10,5)
        assertEquals(60L,pace.total(3000.0,0.0))
        assertEquals(66L,pace.total(3001.0,0.0))
        assertEquals(125L,pace.total(3000.0,600.0))
        assertEquals(131L,pace.total(3000.0,601.0))
        assertEquals("00:10 (+1 hari)",timeText(1450))
        assertEquals("00:00",timeText(0))
        val at = Geo(-7.0,110.0)
        val date = LocalDate.of(2026,12,10)
        val wib = timeZoneAt(1)
        val rise = LocalTime.parse(daylight(at,date,wib)!!.first)
        assertEquals(rise.plusHours(1),LocalTime.parse(daylight(at,date,timeZoneAt(2))!!.first))
        assertEquals(rise.plusHours(2),LocalTime.parse(daylight(at,date,timeZoneAt(3))!!.first))
        assertNull(daylightMargin(at,date,1,wib))
        val set = LocalTime.parse(daylight(at,date.plusDays(1),wib)!!.second).toSecondOfDay()/60
        assertEquals(-10L,daylightMargin(at,date,1440L+set+10,wib)!!)
        assertTrue(runCatching { WalkPace(0.0) }.isFailure)
    }
}
