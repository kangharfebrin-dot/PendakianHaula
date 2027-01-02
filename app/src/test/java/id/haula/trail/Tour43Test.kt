package id.haula.trail

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class Tour43Test {
    private val r = RouteIndex(listOf(
        Geo(-7.0,110.0,300.0), Geo(-7.0,110.001,360.0), Geo(-7.001,110.001,290.0),
        Geo(-7.1,110.2,120.0,start=true), Geo(-7.1,110.204,190.0), Geo(-7.1,110.208,80.0)))

    @Test fun absoluteFrameDeadlinesSurvive60to144Hz() {
        for(hz in listOf(60,90,120,144)) for(rate in listOf(30,60)) {
            val p=FrameGate()
            val count=(0 until hz*20).count { p.allow((it*1e9/hz).roundToLong(),if(rate==60)16 else 33) }
            assertTrue("hz=$hz count=$count target=$rate",abs(count-20*rate)<=1)
        }
        val gate=FrameGate()
        repeat(30){ assertTrue(gate.allow(it*16_000_000L,16)) }
        assertTrue(gate.allow(60_000_000_000,33))
        assertFalse(gate.allow(60_000_000_000,33))
    }

    @Test fun reverseStatisticsUseDownhillToSelectedStartAndRespectBothLegs() {
        val p=r.point(4.0)
        val raw=r.segment(1)
        val forward=r.progress(p,false,raw)
        val back=r.progress(p,true,raw)
        assertEquals(raw.end.along-p.along,forward.remaining,.0001)
        assertEquals(p.along-raw.start.along,back.remaining,.0001)
        assertEquals(p.down-raw.start.down,back.gainLeft!!,.01)
        assertEquals(raw.end.down-p.down,back.climbed!!,.01)
        assertEquals(-forward.slope!!,back.slope!!,.01)
        assertEquals(180.0,abs(signedAngle(forward.direction!!-back.direction!!)),.001)
        val reverseEnd=r.progress(raw.start,true,raw)
        assertEquals(0.0,reverseEnd.remaining,.01)
        assertEquals(0.0,reverseEnd.gainLeft!!,.01)
        assertEquals(1f,reverseEnd.fraction,.001f)
    }

    @Test fun adaptiveModeLooksAheadAndBrakesForBendsPostsAndJunctions() {
        val a=r.at(r.point(1.0).along-15.0,0)
        val b=r.point(3.5)
        val base=r.cue(b,false,15.0,320.0,null,null)
        val corner=r.cue(a,false,15.0,320.0,null,null)
        assertTrue(corner.bend>.25 && corner.factor<base.factor && corner.zoom>0)
        assertTrue(base.lead > r.cue(b,false,3.0,100.0,null,null).lead)
        val j=TrailFork(b.at,1,b.along+3,3,4,listOf(45.0,135.0,210.0),0,1)
        assertNull(closestFork(listOf(j),a))
        assertTrue(r.cue(b,false,5.0,220.0,null,closestFork(listOf(j),b)).factor<.6)
        assertTrue(r.cue(b,true,5.0,220.0,b.along-1,null).nearPost)
    }

    @Test fun rewindUsesActualPlaybackTimeAndNeverInterpolatesAcrossGaps() {
        val h=TourHistory()
        for(i in 0..2400) {
            if(i==1200) h.pause()
            h.add(i*16_666_667L+if(i<1200)0 else 6_000_000_000L,if(i<1200)1.0 else 4.0)
        }
        assertEquals(1.0,h.ago(30)!!,0.0)
        assertEquals(4.0,h.ago(10)!!,0.0)
        h.reset()
        assertNull(h.ago(10))
    }

    @Test fun repeatedRewindsRetainOnlyEarlierHistoryAfterTheBufferWraps() {
        val h=TourHistory()
        for(i in 0..4200) h.add(i*20_000_000L,i.toDouble())
        assertEquals(3700.0,h.ago(10,rewind=true)!!,0.0)
        assertTrue(h.canRewind)
        assertEquals(3200.0,h.ago(10,rewind=true)!!,0.0)
        // Jump the wall clock and go the other way after a long pause.
        for(i in 0..600) h.add(125_000_000_000L+i*20_000_000L,3200.0-i)
        assertEquals(3100.0,h.ago(10,rewind=true)!!,0.0)
        assertEquals(2800.0,h.ago(10,rewind=true)!!,0.0)
        assertEquals(1701.0,h.ago(30,rewind=true)!!,0.0)
        assertFalse(h.canRewind)
    }

    @Test fun exactLoopAndFavoritesPreserveDirectionAndOriginalTrack() {
        val player=RoutePlayer(r.point(4.8),0)
        player.route=r
        player.reverse=true
        player.startLoop()
        player.seek(r.point(2.0))
        assertFalse(player.endLoop())
        player.seek(r.point(3.2))
        assertTrue(player.endLoop())
        assertTrue(player.playing)
        assertEquals(4.8,player.atFraction(0f).index,1e-6)
        assertEquals(3.2,player.atFraction(1f).index,1e-6)
        assertEquals(4.0,player.atFraction(.5f).index,.00001)
        var stored:List<Double> = emptyList()
        player.storeStars={ stored=it }
        player.favorite(4.23)
        assertEquals(listOf(4.23),stored)
        player.jumpStar(stored.first())
        assertEquals(4.23,player.readout.index,1e-6)
        assertNull(player.range())
        player.favorite(4.23)
        assertTrue(stored.isEmpty())
        assertEquals(6,r.points.size)
        assertEquals(listOf(.1,.25,.5,.75,1.0,1.5,2.0,3.0,4.0,8.0,12.0),speedOrder.map { playRates[it] })
    }

    @Test fun cameraLimitsAngularAccelerationAcrossNorth() {
        val d=BearingDamper()
        assertEquals(359.0,d.step(359.0,.02)!!,0.0)
        val second=d.step(46.0,.02)!!
        assertTrue(second in 359.01..359.12)
        val third=d.step(46.0,.02)!!
        assertTrue(third-second<=.22)
        d.reset()
        assertEquals(170.0,d.step(170.0,.05)!!,0.0)
    }
}
