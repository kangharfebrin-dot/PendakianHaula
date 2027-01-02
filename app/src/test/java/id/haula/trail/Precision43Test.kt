package id.haula.trail

import kotlin.math.*
import org.junit.Assert.*
import org.junit.Test

class Precision43Test {
    private val origin=Geo(-7.0,109.0)
    private fun point(x:Double,t:Long,z:Double?=null,first:Boolean=false) =
        origin.copy(lon=origin.lon+x/(EARTH*RAD*cos(origin.lat*RAD)),time=t*1000,ele=z,start=first)

    @Test fun rawCsvKeepsNegativeNumbersAndGuardsTextWithoutChangingTheColumns() {
        val input=Sample(hike="demo",lat=-7.0123456,lon=109.0123456,altitude=null,time=1_700_000_000_000L,
            accuracy=4.7,rawAltitude=-2.05,reason="=SUM(1)",speed=0.0,start=true)
        val bytes=java.io.ByteArrayOutputStream()
        writeGpsCsv(listOf(input,input.copy(rawAltitude=null,reason="",speed=null,start=false)),bytes)
        val lines=bytes.toString("UTF-8").lineSequence().filter(String::isNotBlank).toList()
        assertEquals(3,lines.size)
        assertEquals("UTC,Latitude,Longitude,Raw altitude,Accuracy,Speed,Rejected,Segment",lines[0])
        val row=lines[1].split(',').map { it.removeSurrounding("\"") }
        assertEquals(8,row.size)
        assertEquals(java.time.Instant.ofEpochMilli(input.time).toString(),row.first())
        assertEquals(input.lat,row[1].toDouble(),0.0)
        assertEquals(input.lon,row[2].toDouble(),0.0)
        assertEquals(-2.05,row[3].toDouble(),0.0)
        assertEquals(listOf("4.7","0.0","'=SUM(1)","true"),row.drop(4))
        assertTrue(lines[2].endsWith("\"\",\"4.7\",\"\",\"\",\"false\""))
    }

    @Test fun warmStartKeepsRawObservationsAndRejectsAFastUncertainOrigin() {
        val f=TrailPrecision()
        fun initial(x:Double,t:Long,s:Double,a:Double)=f.read(null,point(x,t,first=true),t*1000,a,1,StepState.UNKNOWN,s,null)
        assertFalse(initial(0.0,1,4.5,8.0).live)
        assertFalse(initial(9.0,2,2.5,4.0).live)
        assertNull(initial(9.4,3,1.2,3.0).reason)
        f.reset()
        assertNull(initial(0.0,1,0.0,6.0).reason)
        f.reset()
        assertFalse(initial(0.0,1,0.0,29.0).live)
        assertNull(initial(0.0,6,0.0,29.0).reason)
        assertFalse(initial(0.0,7,0.0,60.0).live)
    }
    @Test fun coldFixWithNoVelocityGetsOneConfirmationAndPreservesMeasuredMovement() {
        val f=TrailPrecision()
        fun initial(x:Double,t:Long,accuracy:Double,speed:Double?=null,error:Double?=null)=
            f.read(null,point(x,t,first=true),t*1000,accuracy,1,StepState.UNKNOWN,speed,error)
        assertEquals("Menstabilkan GPS",initial(-9.0,1,8.0).reason)
        assertNull(initial(0.0,2,3.0).reason)
        val start=point(0.0,2,first=true)
        val next=f.read(start,point(6.0,8),8000L,3.0,6,StepState.STEPPING,null,null)
        assertTrue(next.derived)
        assertEquals(1.0,next.pace,.01)
        f.reset()
        assertFalse(initial(0.0,1,10.0,0.0).live)
        assertNull(initial(.1,2,10.0,0.0).reason)
        f.reset()
        assertNull(initial(0.0,1,9.0,1.0,.25).reason)
    }

    @Test fun briefRelocationAfterARestNeedsCorroborationAndSlowWalkingDoesNotFreeze() {
        val f=TrailPrecision()
        val start=point(0.0,1,first=true)
        f.read(null,start,1000L,4.0,6,StepState.UNKNOWN,null,null)
        for(i in 1..16) {
            val time=1L+6*i
            assertEquals("Diam",f.read(start,point(sin(i.toDouble()),time),time*1000,4.0,6,StepState.STILL,0.0,.15).reason)
        }
        val spike=f.read(start,point(55.0,103),103000L,4.0,6,StepState.STILL,0.0,.15)
        assertFalse(spike.live)
        val next=f.read(start,point(.4,109),109000L,3.0,6,StepState.UNKNOWN,0.0,.15)
        assertTrue(next.live)
        val step=f.read(start,point(1.9,115),115000L,3.0,6,StepState.STEPPING,.45,.15)
        assertEquals(SMALL_MOVE,step.reason)
        assertEquals(.45,step.pace,.001)
        val resume=f.read(start,point(4.8,121),121000L,3.0,6,StepState.STEPPING,.52,.15)
        assertNull(resume.reason)
    }
    @Test fun repeatedPositionDuringStepsStopsGuidanceUntilAPositionChanges() {
        val f=TrailPrecision()
        val p=point(0.0,1,first=true)
        f.read(null,p,1000,4.0,5,StepState.UNKNOWN,null,null)
        fun still(t:Long,step:StepState)=f.read(p,point(0.0,t),t*1000,4.0,5,step,0.0,.25)
        for(t in 6L..126L step 5L) assertTrue(still(t,StepState.STILL).live)
        for(t in 131L..141L step 5L) assertTrue(still(t,StepState.STEPPING).live)
        val stale=still(146L,StepState.STEPPING)
        assertEquals(HELD_POSITION,stale.reason)
        assertFalse(stale.live)
        assertFalse(still(151L,StepState.UNKNOWN).live)
        val recovered=f.read(p,point(12.0,156),156000,4.0,5,StepState.STEPPING,1.0,.15)
        assertTrue(recovered.live)
        assertNull(recovered.reason)
        f.reset()
        assertTrue(still(165L,StepState.STILL).live)
    }
    @Test fun delayedFixCannotConsumeFutureStepsOrReviveOldOnes() {
        val steps=StepMotionTracker()
        steps.onStepDetected(3,30_000)
        assertFalse(steps.isRecentlyStepping(20_000))
        assertEquals(StepState.UNKNOWN,steps.consumeState(20_000))
        assertTrue(steps.isRecentlyStepping(31_000))
        assertEquals(StepState.STEPPING,steps.consumeState(31_000))
        steps.onStepDetected(5,40_000)
        assertFalse(steps.isRecentlyStepping(90_000))
        assertEquals(StepState.STILL,steps.consumeState(90_000))
    }
    @Test fun estimatesOnlyTheReadoutWhenSpeedIsNotReported() {
        val f=TrailPrecision()
        val p=point(0.0,1,first=true)
        f.read(null,p,1000L,3.0,6,StepState.UNKNOWN,null,null)
        val next=f.read(p,point(6.0,7),7000,3.0,6,StepState.STEPPING,null,null)
        assertTrue(next.derived)
        assertEquals(1.0,next.pace,.01)
        val gap=f.read(p,point(45.0,92),92000,4.0,6,StepState.UNKNOWN,null,null)
        assertFalse(gap.derived)
    }
    @Test fun gapsBetweenActualReadingsAndSavedPointsAreDifferent() {
        val seq=listOf(1,2,8,14,20,26,221,227)
        val sample=seq.mapIndexed { i,t->
            val p=point(when(i){0->0.0;1,2,3,4->9.0;5->24.0;else->52.0},t.toLong())
            Sample(hike="synthetic",lat=p.lat,lon=p.lon,time=p.time,altitude=null,accuracy=if(i==0) 8.0 else 4.0,
                reason=if(i in 2..4)"Diam" else "",start=i==0 || i==6)
        }
        val result=observationTiming(sample)
        assertEquals(6000L,result.rawGap)
        assertEquals(24000L,result.savedGap)
        assertEquals(4,result.repeated)
        assertEquals(18000L,result.held)
        assertEquals(32.4,result.initialSpeed!!,.1)
        val kept=sample.filter{it.reason.isEmpty()}.map{it.geo()}
        assertEquals(32.4,chartSpeed(kept,true)[1]!!,.1)
        val filtered=chartSpeed(kept)
        assertNull(filtered[1])
        assertEquals(2.25,filtered[2]!!,.1)
        assertNull(filtered[3])
        assertFalse(separateAfterGap(point(0.0,1),point(65.0,131),130000L,6,4.0))
        assertFalse(separateAfterGap(point(0.0,1),point(3.0,381),380000L,6,4.0))
        assertTrue(separateAfterGap(point(0.0,1),point(95.0,381),380000L,6,4.0))
    }
    @Test fun heightRejectsAnIsolatedSpikeAndDoesNotJoinSegments() {
        val f=TrailHeight()
        val out=(0..80).map{i->
            val z=1260.0+i*1.5
            f.read(point(5.0*i,1+6L*i,z+if(i==40) 24.0 else sin(i*1.8)*2.0,i==0),null,z-8,8.0)
        }
        assertTrue(out.stats().up in 110.0..130.0)
        assertTrue(out.stats().down<5)
        assertTrue(abs(out[40].ele!!-1320.0)<8)
        val missing=f.read(point(405.0,487L,null),null,1375.0,60.0)
        assertTrue(missing.estimated)
        val resumed=f.read(point(800.0,530L,1700.0,true),null,1680.0,3.0)
        assertEquals(1700.0,resumed.ele!!,.01)
        assertNull(f.read(point(810.0,536L),null,null,null).ele)
        assertEquals(1697.0,f.read(point(815.0,542L),1697.0,1680.0,12.0).ele!!,.01)
    }
    @Test fun sameNameElsewhereIsNotRelabelledOrRescaled() {
        val a=Peak("Gunung Andong","Jawa Tengah",Geo(-7.388670,110.371554))
        val b=Peak("Gunung Andong","Jawa Tengah",Geo(-7.316945,109.548611))
        val enriched=a.withSummitContext()
        assertEquals(a.at,enriched.at)
        assertEquals(a.key,enriched.key)
        assertTrue(enriched.matches("Andong Magelang"))
        assertTrue(enriched.matches("Pendem"))
        assertEquals(1726.0,enriched.referenceHeight!!,0.0)
        assertEquals(b,b.withSummitContext())
        assertNull(b.referenceHeight)
    }
}
