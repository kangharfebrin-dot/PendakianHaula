package id.haula.trail

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class Gps43Test {
    private val a=Geo(-7.3,111.3)
    private fun east(m:Double)=projectPoint(a,90.0,m)!!

    @Test fun dualFrequencyKeepsOnePointAndTheStrongestCarrier() {
        val s=skyReport(listOf(Satellite(1,5,true,19f,80f,34f),Satellite(1,5,false,34f,80f,34f),
            Satellite(3,5,false,22f),Satellite(1,6,true)))
        assertEquals(2,s.used)
        assertEquals(3,s.total)
        assertEquals(28f,s.median)
        assertTrue(s.satellites.single { it.cn==34f }.used)
        assertEquals(1,s.strong)
        assertNull(skyReport(emptyList()).median)
    }

    @Test fun historyHandlesGapsAndDoesNotStoreCoordinates() {
        val h=SignalTimeline()
        for(i in 0L..90L) h.add(SignalSample(i,21f,null,3))
        val items=h.add(SignalSample(90,null,12f,0))
        assertEquals(60,items.size)
        assertEquals(31L,items.first().second)
        assertEquals(1,h.add(SignalSample(160L,null,null,0)).size)
    }

    @Test fun noPredictionAcrossSilenceOrNewSegment() {
        val d=GpsDisplay()
        var dot=d.observe(a,0,12.0,null,35f)
        for (i in 1L..8L) dot=d.observe(east(if(i%2L==0L) 1.0 else 3.0),i*1000,12.0,0.0,35f)
        assertTrue(dot.quiet)
        assertTrue(distance(a,dot.at)<2.6)
        val moving=east(9.0)
        val walking=d.observe(moving,9000,8.0,1.1,34f)
        assertTrue(distance(walking.at,moving)<=8)
        assertEquals(east(100.0),d.observe(east(100.0),33000,5.0,1.0,35f).at)
        val b=east(350.0).copy(start=true)
        assertEquals(b,d.observe(b,34000,5.0,null,null).at)
    }

    @Test fun movementOutlierOnlyAffectsDisplayUntilCorroborated() {
        val d=GpsDisplay()
        val raw=east(100.0)
        d.observe(a,100L,5.0,null,35f)
        val b=d.observe(raw,1100L,6.0,1.0,22f)
        assertTrue(b.jump && b.reflection)
        assertEquals(a,b.at)
        assertEquals(raw,d.observe(raw,2100L,5.0,null,null).at)
        assertEquals("Lonjakan GPS",filterFix(a.copy(time=100L),raw.copy(time=1100L),6.0,1))
        assertEquals(100.0,distance(a,raw),.001)
    }

    @Test fun duplicateSamplesAndDisagreeingSpikesDoNotMoveTheCamera() {
        val d=GpsDisplay()
        d.observe(a,0,4.0,0.0,35f)
        for(i in 1L..9L) {
            val at=east(i*110.0)
            val held=d.observe(at,i*1000,5.0,null,20f)
            assertTrue(held.jump)
            assertEquals(a,held.at)
            assertEquals(held,d.observe(at,i*1000,5.0,null,20f))
        }
        val back=d.observe(a,10_000L,4.0,0.0,35f)
        assertFalse(back.jump)
        assertEquals(back,d.observe(east(600.0),9000,5.0,0.0,18f))
    }

    @Test fun stepHintNeedsFreshMotionAndNeverBecomesGps() {
        val d=WalkSketch()
        d.anchor(a,1000L,6.0,1.4)
        d.move(2000L,90f,2010L)
        assertNull(d.hint(2050L))
        d.move(2700L,90f,2700L)
        val hint=requireNotNull(d.hint(4200L))
        assertTrue(hint.at.estimated && hint.at.lon>a.lon && hint.error>6 && hint.count==2)
        d.move(4500L,null,4600L)
        assertNull(d.hint(4700L))
        d.anchor(a,5200L,40.0,1.2)
        assertTrue(d.expired(5400L))
        d.anchor(a,6100L,5.0,.6)
        assertTrue(d.expired(32_000L))
        assertNull(d.hint(32_000L))
    }

    @Test fun slowWalkDoesNotSpinAcrossNorth() {
        val compass=WalkingBearing()
        assertEquals(359f,compass.read(359f,.1,10L))
        val angle=compass.read(2f,.1,60L)!!
        assertTrue(angle>359 || angle<2)
        assertNull(compass.read(null,null,80L))
        assertEquals(180f,compass.read(180f,1.0,100L))
    }

    @Test fun overlappingLegsOfferDirectionWithoutJumpingProgress() {
        val c=Course(listOf(a,east(250.0),a))
        val p=east(70.0)
        val m=c.locate(p,68.0)!!
        assertNotNull(m.alternative)
        assertEquals(1,c.legEvidence(p,east(45.0),m,5.0))
        assertEquals(-1,c.legEvidence(p,east(95.0),m,5.0))
        assertEquals(0,c.legEvidence(p,east(95.0),m,27.0))
        assertEquals(70.0,m.covered,.01)
    }

    @Test fun weakBorderRequiresOneMoreSampleThanClearDeviation() {
        fun count(i:Int,d:Double=56.0)=railEvidence(i,d,30.0,25.0)
        assertEquals(-1,count(0))
        assertEquals(1,count(-1))
        assertEquals(2,count(1))
        assertEquals(2,count(2,49.0))
        assertEquals(0,count(2,33.0))
        assertEquals(1,count(0,90.0))
        assertEquals(0,railEvidence(2,120.0,40.0,50.0))
    }

    @Test fun signalCanExtendOrShortenSearchWithoutOverridingPowerSaving() {
        val a=Acquisition()
        a.reset(0L)
        assertEquals(6,a.seconds(70000,6,false,15f,0))
        assertEquals(1,a.seconds(95000,6,false,30f,3))
        assertEquals(6,a.seconds(95000,6,true,30f,3))
        assertEquals(6,a.seconds(106000,6,false,30f,3))
        assertEquals(3,testSurroundings.size)
    }
}
