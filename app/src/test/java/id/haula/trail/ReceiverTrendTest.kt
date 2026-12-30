package id.haula.trail

import org.junit.Test
import org.junit.Assert.*

class ReceiverTrendTest {
    private val at=Geo(-7.0,111.0)
    @Test fun consecutiveReadingsNeedIndependentAndConsistentSamples() {
        val w=FixWindow()
        fun sample(t:Long,used:Int=7,visible:Int=10,accepted:Boolean=true)=
            w.read(at,5.0,t,4,accepted,false,"",used,visible)
        sample(1000)
        assertTrue(sample(2000).strong)
        assertFalse(sample(2000).usable)
        assertFalse(sample(1500).usable)
        assertFalse(sample(3000).usable)
        assertTrue(sample(4000).strong)
        assertFalse(sample(5000,3).strong)
        assertFalse(sample(6000,9,7).strong)
        assertFalse(sample(7000,accepted=false).usable)
        assertFalse(sample(8000).usable)
        assertTrue(sample(9000).strong)
        val after=sample(80000)
        assertTrue(after.recovering)
        assertFalse(after.strong)
        assertEquals(1,after.readings.summary()!!.gaps)
        assertTrue(sample(82000).strong)
        w.reset()
        assertEquals(1,sample(100).readings.size)
    }

    @Test fun trendsUseMediansAndCannotCrossAGapOrRejectedReading() {
        val points=listOf(13,11,12,6,17,4).map { FixReading(it.toDouble(),true,false) }
        val summary=points.summary()!!
        assertEquals(11.5,summary.median,.001)
        assertEquals("Ketelitian membaik",summary.trend)
        assertEquals("Ketelitian menurun",points.reversed().summary()!!.trend)
        assertEquals("",points.take(5).summary()!!.trend)
        for(s in listOf(FixReading(6.0,true,true),FixReading(6.0,false,false))) {
            assertEquals("",(points.take(5)+s).summary()!!.trend)
        }
        val w=FixWindow()
        var result=FixInsight()
        repeat(54){i -> result=w.read(at,5.0,i*1000L,4,true,false,"") }
        assertEquals(24,result.readings.size)
        assertEquals(24,result.readings.summary()!!.used)
        assertNull(emptyList<FixReading>().summary())
    }
    @Test fun lossRetainsTheLastRealPositionAndRemovesObsoleteNavigation() {
        val line=listOf(at,at.copy(lat=-7.01))
        val live=Live(points=line,fix=at,progress=Course(line).locate(at),acceptedAt=20L,
            offRoute=true,speed=3.0,accuracy=7.0,insight=FixInsight(strong=true,usable=true))
        val next=live.withoutGuidance("GPS nonaktif")
        assertSame(live.fix,next.fix)
        assertSame(line,next.points)
        assertNull(next.progress)
        assertFalse(next.offRoute)
        assertFalse(next.insight.strong)
        assertEquals(0L,next.fixRemainingMs(50L))
    }
    @Test fun historySwitchesWhenNavigationChangesToAnExitTrail() {
        val h=Hike("Aktif",trail="in",escapeTrail="out")
        val first=h.copy(id="1",end=16)
        val second=h.copy(id="2",end=18,usingExit=true)
        val history=listOf(first,second,h,Hike("Bebas",end=30))
        assertEquals(listOf(first),history.signalHistoryFor(h))
        assertEquals(listOf(second),history.signalHistoryFor(h.copy(usingExit=true)))
        assertEquals(3,history.signalHistoryFor(h.copy(trail="")).size)
    }
}
