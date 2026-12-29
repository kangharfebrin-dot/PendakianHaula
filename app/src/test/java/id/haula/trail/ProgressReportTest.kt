package id.haula.trail

import java.time.*
import org.junit.Assert.*
import org.junit.Test

class ProgressReportTest {
    @Test fun summaryIsOffByDefaultAndFiresOnceAcrossPauseAndRecovery() {
        val start=Hike("Uji",length=1000.2,activeTime=901000L,moving=784000L,up=166.0)
        val step=Profile(reportMeters=1000)
        val timed=Profile(reportMinutes=15)
        assertNull(nextReport(start,Profile(),72,900000L))
        assertNull(nextReport(start.copy(length=999.99),step,72,900000L))
        assertNull(nextReport(start.copy(paused=true),step,72,900000L))
        val event=requireNotNull(nextReport(start,step,72,901000L))
        assertEquals(784000L,event.moving)
        assertTrue(event.label().contains("72%"))
        val saved=start.copy(report=event)
        assertNull(nextReport(saved,step,71,940000L))
        assertNull(nextReport(saved,timed,71,940000L))
        assertNotNull(nextReport(saved.copy(length=2050.0),step,70,1800000L))
        assertNotNull(nextReport(saved.copy(activeTime=1800000L),timed,70,1800000L))
        assertNull(nextReport(saved.copy(activeTime=1800000L,end=1700000L),timed,70,1800000L))
        assertNull(nextReport(saved,Profile(reportMinutes=-5),70,1800000L))
    }

    @Test fun selectedPinGroupKeepsActiveGoalAndGpxWithoutDeletingOtherGroups() {
        val a=Pin("Tenda",Geo(-7.2,111.2),group="A")
        val b=a.copy(id="b",group="B")
        val c=a.copy(id="c",group="")
        val gpx=a.copy(id="gpx",group="")
        val pins=listOf(a,b,c)
        val route=listOf(gpx)
        val profile=Profile(mapGroup="A")
        assertEquals(listOf(a,b,gpx),mapPins(pins,route,profile,b.id))
        assertEquals(listOf(a,gpx),mapPins(pins,route,profile,null))
        assertEquals(pins+route,mapPins(pins,route,profile.copy(mapGroup="Gone"),null))
        assertEquals(3,pins.size)
    }

    @Test fun elevationSelectionMatchesALinearSearchIncludingRepeatedDistances() {
        val cumulative=DoubleArray(100001) { (it/3).toDouble() }
        for (target in listOf(-10.0,0.0,.499,.5,.51,1.0,250.4,10000.9,33333.0,50000.0)) {
            val expected=cumulative.indices.minByOrNull { kotlin.math.abs(cumulative[it]-target) }
            assertEquals(expected,nearestReading(cumulative,target))
        }
        assertEquals(-1,nearestReading(doubleArrayOf(),0.0))
        assertEquals(-1,nearestReading(cumulative,Double.NaN))
    }

    @Test fun compareOnRelativeAndDistanceAxesClipsShorterRoutesWithoutMutatingThem() {
        val p=List(45) { Geo(-7.45+it*.0001,110.4,2000.0+3*it) }
        val route=RouteIndex(p)
        val length=route.distance
        val local=requireNotNull(route.compareWindow(length,.25f,.75f))
        assertEquals(length/2,local.end-local.start,.01)
        assertTrue(requireNotNull(local.gain)>0)
        val clipped=requireNotNull(route.compareWindow(length*2,.25f,.75f))
        assertEquals(length,clipped.end,.01)
        assertNull(route.compareWindow(length*2,.55f,.75f))
        assertNull(route.compareWindow(length,.75f,.75f))
        assertEquals(p,route.points)
        val flat=RouteIndex(p.map { it.copy(ele=null) })
        assertNull(requireNotNull(flat.compareWindow(length,.25f,.75f)).gain)
    }

    @Test fun theTripUsedForValidationIsNeverUsedToPredictItself() {
        fun series(start:Long)=List(101) { i -> Geo(-7.451+ .00009*i,110.44,2300.0,start+12000L*i) }
        val review=PaceReview()
        val h=Hike("Uji",started=3000000L,end=4200000L,moving=1200000L,activeTime=1200000L,length=1000.0)
        review.add(h,series(h.started))
        review.add(h.copy(id="duplicate"),series(h.started))
        assertNull(review.result().second)
        review.add(h.copy(id="earlier",started=1L,end=1200001L),series(1L))
        val test=requireNotNull(review.result().second)
        assertEquals(20L,test.actual)
        assertEquals(20L,test.predicted)
        assertEquals(1,test.trainedOn)
    }

    @Test fun matchingDateIsNeverEnoughToRelinkFinishedRecordings() {
        val first=Plan("A")
        val second=Plan("B",date=first.date)
        val h=Hike("Selesai",started=4000,end=64000)
        val active=Hike("Aktif")
        val db=Library(plans=listOf(first,second),hikes=listOf(active,h))
        assertSame(db,db.linkFreeRecording(second.id,active.id))
        val done=db.linkFreeRecording(second.id,h.id)
        assertEquals(h.copy(plan=second.id),done.history.single())
        assertSame(done,done.linkFreeRecording(first.id,h.id))
        assertEquals(db.plans,done.plans)
        assertEquals(db.gear,done.gear)
    }

    @Test fun arrivalTargetCannotExtendDaylightOrChangeAnAlarm() {
        val zone=ZoneId.of("Asia/Jakarta")
        val date=LocalDate.of(2026,6,1)
        val now=date.atTime(9,0).atZone(zone).toInstant().toEpochMilli()
        val h=Hike("Uji",turnAt=now+222000L,length=6700.0,down=400.0)
        val base=Geo(-7.45,110.44)
        val earlier=requireNotNull(returnWindow(h,base,now,zone,45,15*60))
        assertEquals(15,Instant.ofEpochMilli(earlier.deadline).atZone(zone).hour)
        assertTrue(earlier.breaks>0L)
        assertEquals((earlier.minutes+45)*60000,earlier.deadline-earlier.turn)
        val late=requireNotNull(returnWindow(h,base,now,zone,45,22*60))
        assertEquals(late.deadline,late.sunset)
        assertNull(returnWindow(h,base,now,zone,45,1440))
        assertEquals(now+222000L,h.turnAt)
    }
}
