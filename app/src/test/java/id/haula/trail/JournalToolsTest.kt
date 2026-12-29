package id.haula.trail

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class JournalToolsTest {
    private val p=Geo(-7.45,110.44)
    private fun pt(m:Int,time:Long,first:Boolean=false)=
        (if (m==0) p else projectPoint(p,90.0,m.toDouble())!!).copy(time=time,start=first,ele=100.0)
    private fun s(m:Int,seconds:Int,reason:String=""):Sample {
        val at=pt(m,seconds*1000L)
        return Sample(hike="1",lat=at.lat,lon=at.lon,altitude=null,time=at.time,accuracy=7.0,reason=reason)
    }
    @Test fun visitsHaveHysteresisAndAllowMultiplePassesAndEdits() {
        val samples=listOf(s(100,1),s(25,10),s(39,21),s(40,30,"Diam"),s(90,40),
            s(8,50,"Lonjakan GPS"),s(10,60),s(80,70))
        val rows=visits(samples,listOf(Pin("Pos",p)))
        assertEquals(2,rows.size)
        assertFalse(rows[0].tentative)
        assertEquals(10000L to 30000L,rows[0].corrected(emptyMap()))
        assertTrue(rows[1].tentative)
        val edits=mapOf(rows[1].key to listOf(61000L,63000L))
        assertEquals(61000L to 63000L,rows[1].corrected(edits))
        assertEquals(60000L,rows[1].arrived)
    }

    @Test fun dayLogSeparatesMidnightAndNeverCountsTheOvernightJump() {
        val zone=ZoneId.of("Asia/Jakarta")
        val t=LocalDate.parse("2026-10-10").atStartOfDay(zone).toInstant().toEpochMilli()
        val rows=dayLog(listOf(listOf(pt(0,t-20000),pt(60,t+10000),pt(2300,t+999999)),
            listOf(pt(2500,t+1020000),pt(2520,t+1040000))),zone)
        assertEquals(2,rows.size)
        assertEquals(40.0,rows.first().meters,.01)
        assertEquals(40.0,rows.last().meters,.01)
        assertEquals(50000L,rows.sumOf { it.walkingMs })
    }

    @Test fun relativeReplayHonorsGapsOnSeparateClocks() {
        val points=listOf(pt(0,1),pt(20,20001),pt(400,90001,true),pt(430,120001))
        val with=RelativeLog(points,true)
        val without=RelativeLog(points,false)
        assertEquals(120000,with.duration)
        assertEquals(50000,without.duration)
        assertNull(with.meters(60000))
        assertEquals(10.0,with.meters(10000)!!,.001)
        assertEquals(30.0,without.meters(30000)!!,.001)
        assertEquals(50.0,with.meters(999999)!!,.001)
        assertFalse(RelativeLog(points.reversed(),true).valid)
    }

    @Test fun receiverRequiresStableFreshDistinctReadingsAndNeverExportsCoordinates() {
        val test=ReceiverCheck()
        test.begin(1000)
        test.receive(p,5.0,500,1000)
        test.receive(p,56.0,1100,1200)
        test.receive(p,Double.NaN,1200,1200)
        assertNull(test.average(1300))
        repeat(6) { test.receive(pt(it,0),8.0,2000+it*1000L,2000+it*1000L) }
        test.receive(pt(200,0),8.0,8000,8000)
        test.receive(pt(200,0),8.0,8000,8000)
        assertEquals(6,test.average(8000)!!.count)
        assertEquals(11,test.total)
        assertEquals(7,test.good)
        assertEquals(2,test.late)
        assertEquals(1000L,test.first)
        assertNull(test.average(20200L))
        val text=test.report(8020,12,6,922)
        assertFalse(text.contains("110.44") || text.contains("-7.45"))
        test.begin(9000)
        assertEquals(0,test.good)
    }

    @Test fun overlappingPassesPreserveProgressAndChooseTheRightPost() {
        val track=(listOf(0,100,200,300,400,500,400,300,200,100,0)).mapIndexed { i,m -> pt(m,i*1000L,i==0) }
        val course=Course(track)
        val stops=itinerary(Trail("Out and back",track,listOf(Pin("Pos",track[2]))))
        assertEquals(2,stops.size)
        val outbound=course.locate(track[1],80.0)!!
        val inbound=course.locate(track[7],670.0)!!
        assertEquals(100.0,outbound.covered,.01)
        assertEquals(700.0,inbound.covered,.01)
        assertEquals(200.0,nextStop(stops,track,outbound)!!.along,.01)
        assertEquals(800.0,nextStop(stops,track,inbound)!!.along,.01)
        assertEquals(300.0,inbound.alternative!!,.01)
        assertEquals(300.0,course.locate(track[7],inbound.alternative)!!.covered,.01)
        val near=course.locate(pt(476,0),500.0,pt(498,0))!!
        assertEquals(524.0,near.covered,.01)
    }

    @Test fun paceSkipsDuplicatedOrMissingHistory() {
        val study=PaceStudy()
        val data=List(81) { pt(it*10,it*12000L+5) }
        assertNull(study.hint())
        study.add(data,1200000,960000)
        study.add(data,1200000,960000)
        study.add(data.map { it.copy(ele=null,time=it.time+50) },1200000,960000)
        val hint=study.hint()!!
        assertEquals(1,hint.sessions)
        assertEquals(3.0,hint.level,.01)
        assertEquals(15,hint.rests)
        assertNull(hint.climb)
    }

    @Test fun conservativeReturnAndDashboardDefaults() {
        val h=Hike("Test",length=3000.0,down=100.0)
        val zone=ZoneId.of("Asia/Jakarta")
        val now=LocalDate.parse("2026-09-10").atStartOfDay(zone).toInstant().toEpochMilli()
        val a=returnWindow(h,p,now,zone,60)!!
        assertEquals(80L,a.minutes)
        assertEquals(140*60000L,a.sunset-a.turn)
        assertNull(returnWindow(h.copy(length=0.0),p,now,zone,60))
        assertEquals(listOf(3,1,0),dashboardOrder(listOf(-1,3,3,1,33)))
    }
}
