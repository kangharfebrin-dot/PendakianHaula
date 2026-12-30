package id.haula.trail

import org.junit.Test
import org.junit.Assert.*
class TrailHabitsTest {
    private fun points(start:Long,dt:Long=20000L,variable:Boolean=false):List<Geo> {
        var time=start
        return (0..30).map { n->
            if (n>0) time+=if (variable && n in 7..12) 2*dt else dt
            Geo(-7.0+n*.00017,110.0,100.0,time)
        }
    }
    private fun trip(grams:Double=4000.0)=Hike("uji",end=2000000L,started=1,
        activeTime=1200000,moving=1000000,
        packed=listOf(PackedGear("1","Tas",1.0,grams,false,false,"Carrier")))
    @Test fun eachTripHasOneVotePerCellAndGrade() {
        val history=TrailHabits()
        val samples=points(1000)
        history.add(trip(),samples)
        assertTrue(history.heat().all { it.count==1 })
        history.add(trip(),samples)
        assertEquals(1,history.sessions)
        assertNull(history.pace(1))
        history.add(trip(5000.0),points(1000000,21000))
        history.add(trip(10000.0),points(2000000,30000))
        assertTrue(history.heat().all { it.count==3 })
        assertEquals(3,history.pace(1)!!.trips)
        assertEquals(2,history.pace(1,4000.0)!!.trips)
        assertTrue(history.pace(1,4000.0)!!.matched)
        assertFalse(history.pace(1,14000.0)!!.matched)
        assertEquals(12.0,history.rest()!!,.001)
        val route=RouteIndex(samples)
        val range=history.timing(route,RouteSplits(route,500).part(0),4000.0)!!
        assertTrue(range.fast<range.typical && range.slow>range.typical)
        assertTrue(range.typical in 8.0..10.0)
        assertEquals(2,range.trips)
        assertNull(trip(0.0).knownLoad)
    }

    @Test fun noTimingAcrossGapsOrMissingHeights() {
        val history=TrailHabits()
        for (n in 1..2) history.add(trip(),points(1000000L*n))
        val data=points(10).mapIndexed {i,g->g.copy(start=i==15)}
        val route=RouteIndex(data)
        assertNull(history.timing(route,RoutePart(route.point(0.0),route.point(route.last)),null))
        val unknown=RouteIndex(data.map {it.copy(ele=null)})
        assertNull(history.timing(unknown,unknown.segment(0),null))
        val blocked=TrailHabits()
        blocked.add(trip(),data.map {it.copy(start=true)})
        assertTrue(blocked.trips.isEmpty())
    }
    @Test fun repeatedSlowerSegmentsAndActiveTimeDelta() {
        val study=TrailHabits()
        for (n in 1..2) study.add(trip(),points(1000000L*n,variable=true))
        assertTrue(study.slower().isNotEmpty())
        assertEquals(2,study.slower().first().count)
        assertEquals(-10L,trip().copy(plannedMinutes=30).observedPlanDelta)
        assertNull(trip().observedPlanDelta)
    }
    @Test fun virtualPartnerNeverJumpsOverPauseOrExtrapolates() {
        val log=RelativeLog(points(1000).mapIndexed {i,g ->g.copy(start=i==3)},true)
        assertNotNull(log.companion(35000L,50.0))
        assertNull(log.companion(50000L,50.0))
        assertNull(log.companion(log.duration+100,500.0))
        assertTrue(log.companion(20000L,50.0)!!.difference>25)
        val s=Scene()
        assertTrue(s.sameLayers(s.copy(companion=Geo(-7.0,110.0))))
        assertFalse(s.sameLayers(s.copy(visits=listOf(VisitCell(Geo(-7.0,110.0),1)))))
    }
}
