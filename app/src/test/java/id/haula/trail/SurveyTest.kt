package id.haula.trail

import org.junit.Assert.*
import org.junit.Test
import org.mapsforge.core.model.Tag as OsmTag
import org.mapsforge.map.datastore.MapReadResult
import org.mapsforge.map.datastore.Way
import java.time.*

class SurveyTest {
    val base = Geo(-7.45,110.44)
    fun east(m:Double) = projectPoint(base,90.0,m)!!
    private fun result() = MapReadResult().apply {
        fun way(a:Geo,b:Geo,vararg tags:OsmTag) {
            ways.add(Way(0,tags.toList(),arrayOf(arrayOf(a.ll(),b.ll())),null))
        }
        way(base,east(58.0),OsmTag("highway","path"))
        way(east(58.0),east(90.0),OsmTag("highway","steps"))
        way(east(90.0),east(132.0),OsmTag("highway","path"),OsmTag("bridge","yes"))
        way(projectPoint(east(114.0),0.0,50.0)!!,projectPoint(east(114.0),180.0,50.0)!!,OsmTag("waterway","stream"))
        way(east(150.0),east(189.0),OsmTag("highway","track"),OsmTag("access","private"))
    }

    @Test fun trace43MeasuresPerpendicularGapsAndSeparatesUnknownCoverage() {
        val path=result()
        val at=east(30.0)
        val sequence=listOf(at,projectPoint(at,0.0,10.0)!!,projectPoint(at,0.0,40.0)!!,
            projectPoint(at,0.0,86.0)!!,Geo(Double.NaN,0.0))
        val saved=sequence.map { it.copy() }
        val report=compareTrace(sequence,{path})
        assertEquals(5,report.total)
        assertEquals(3,report.checked)
        assertEquals(1,report.outside)
        assertEquals(1,report.skipped)
        assertEquals(1,report.over25)
        assertEquals(10.0,report.median!!,.02)
        assertEquals(40.0,report.farthestGap!!,.02)
        assertEquals(sequence[2],report.farthest)
        assertEquals(saved,sequence)
        assertEquals(1,compareTrace(listOf(at),{null}).skipped)
        val missing=compareTrace(listOf(at),{MapReadResult()})
        assertEquals(1,missing.outside)
        assertNull(missing.median)
        assertNull(missing.farthest)
        assertNull(compareTrace(emptyList(),{error("Unexpected map read")}).farthestGap)
    }

    @Test fun trace43SamplesBothEndsAndCancelsBeforeOpeningAnotherTile() {
        val path=result()
        val end=projectPoint(east(30.0),0.0,55.0)!!
        val sequence=List(5002) { if(it==5001) end else base }
        var calls=0
        val report=compareTrace(sequence,{calls++;path})
        assertEquals(2400,report.checked)
        assertEquals(5002,report.total)
        assertEquals(1,report.over25)
        assertEquals(end,report.farthest)
        assertTrue(calls in 1..6)
        val cancelled=runCatching {
            compareTrace(sequence,{error("Cannot read when cancelled")},{throw java.util.concurrent.CancellationException()})
        }
        assertTrue(cancelled.exceptionOrNull() is java.util.concurrent.CancellationException)
    }

    @Test fun auditDoesNotMultiplyAdjacentTileHitsOrDoubleCountDistance() {
        val line=listOf(base,east(240.0))
        val audit=survey(line,{result()})
        assertEquals(240.0,audit.lengths.sum(),.01)
        assertTrue(audit.lengths[Ground.STEPS.ordinal]>0.0)
        assertTrue(audit.lengths[Ground.UNKNOWN.ordinal]>0.0)
        assertTrue(audit.flags.any { it.label=="Akses privat" })
        val crossing=audit.flags.single { it.label.startsWith("Aliran air") }
        assertEquals(114.0,crossing.along,.1)
        assertTrue(crossing.label.contains("jembatan"))
        val broken=survey(listOf(base,east(60.0),east(156.0).copy(start=true),east(235.0)),{result()})
        assertTrue(broken.flags.none { it.label.contains("air") })
        assertEquals(139.0,broken.lengths.sum(),.05)
    }
    @Test fun unknownCoverageAndParallelStreamsDoNotInventAnIntersection() {
        assertNull(crossing(base,east(50.0),base,east(200.0)))
        val route=listOf(base,east(60.0))
        val unknown=survey(route,{null})
        assertTrue(unknown.partial)
        assertEquals(60.0,unknown.lengths[Ground.UNKNOWN.ordinal],.01)
        assertTrue(unknown.flags.isEmpty())
    }
    @Test fun dateWindowsAndFootwearOnlyCountConfirmedCompleteActivities() {
        val zone=ZoneId.of("Asia/Jakarta")
        val week=periodStart(LocalDate.parse("2027-01-01"),0)
        assertEquals("2026-12-28",week.toString())
        val time=week.atStartOfDay(zone).toInstant().toEpochMilli()
        val a=Hike("A",started=time,end=time+1000,shoeId="one",length=1700.0)
        val b=a.copy(id="B",started=time-1,end=time)
        val c=a.copy(id="C",end=0)
        val collection=Library(hikes=listOf(a,b,c))
        assertEquals(listOf(a),periodHikes(collection.hikes,week,0,zone))
        assertEquals(3400.0,collection.mileage("one"),0.0)
        assertEquals(0.0,collection.mileage(""),0.0)
    }
}
