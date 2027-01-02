package id.haula.trail

import org.junit.Assert.*
import org.junit.Test

class Performance43Test {
    @Test fun terrainDoesNotAddWorkersDuringRecordingOrOnSmallDevices() {
        assertEquals(1,terrainBands(430,420000,false,12,11))
        assertEquals(1,terrainBands(430,420000,true,3,3))
        assertEquals(1,terrainBands(430,420000,true,8,1))
        assertEquals(1,terrainBands(155,420000,true,8,7))
        assertEquals(2,terrainBands(215,103200,true,8,7))
        assertEquals(2,terrainBands(430,420000,true,4,3))
        assertEquals(2,terrainBands(430,420000,true,8,2))
        assertEquals(3,terrainBands(431,413760,true,8,7))
    }
    @Test fun lateTimeGpuAndCollectorNumbersAreOptionalAndIndependent() {
        val b=FrameWindow(16)
        b.runtime(RuntimeSample(1000,4,5),true)
        repeat(150) { b.record(22_000_000,16_000_000,0,0,1024,9_000_000) }
        b.runtime(RuntimeSample(2048,6,8))
        val s=b.summary()!!
        assertTrue("GPU P95" in s.images && "Terlambat" in s.images)
        assertTrue("GC 2 kali" in s.images && "jeda GC 3 ms" in s.images)
        assertEquals(2,s.tier())
        val clean=FrameWindow()
        repeat(90) { clean.record(10,15,0,0,20) }
        assertNull(clean.summary()?.tier())
        repeat(30) { clean.record(10,15,0,0,20) }
        assertEquals(0,clean.summary()?.tier())
        assertFalse("GPU P95" in clean.summary()!!.images)
    }

    @Test fun thermalRecoveryIsSlowerThanProtection() {
        assertEquals(listOf(16L,16L,33L,50L),(0..3).map { Graphics().intervalAt(it) })
        assertEquals(listOf(33L,33L,33L,50L),(0..3).map { Graphics(fps=1).intervalAt(it) })
        val h=HeatSteps()
        assertEquals(3,h.read(5))
        repeat(2) { assertEquals(3,h.read(0)) }
        assertEquals(2,h.read(0))
        assertEquals(3,h.read(3))
        repeat(9) { h.read(0) }
        assertEquals(0,h.step)
    }

    @Test fun budgetsRespectFrameTargetAndCanScaleUpOnlyAfterSustainedHeadroom() {
        val a=RenderBudget(16)
        val b=RenderBudget(33)
        repeat(3) { a.observe(23_000_000L);b.observe(23_000_000L) }
        assertEquals(1,a.level)
        assertEquals(0,b.level)
        fun edge(free:Long,fast:Boolean=true)=b.choose(1220,2712,fast,3.2f,384,free,false,false,4).height
        assertTrue(edge(200)<=960)
        repeat(12) { b.observe(9_000_000) }
        assertTrue(edge(200) in 1079..1080)
        repeat(12) { b.observe(10_000_000) }
        assertTrue(edge(200) in 1439..1440)
        assertTrue(edge(190,false) in 3071..3072)
        assertTrue(edge(35)<=480)
        assertTrue(edge(90,false)<=2560)
    }
}
