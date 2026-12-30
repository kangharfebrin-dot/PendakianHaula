package id.haula.trail

import org.junit.Test
import org.junit.Assert.*

class NavigationFourTest {
    private fun p(x:Double=0.0,y:Double=0.0) = Geo(-7+y/111000,110+x/110000)
    private val fork=p()
    private val north=p(y=100.0)
    private val south=p(y=-100.0)
    private val east=p(100.0)
    private val graph=FootNetwork().apply {
        link(south,fork);link(fork,north);link(fork,east)
        link(east,fork)
    }

    @Test fun splitsRequireSharedVerticesAndTwoUnambiguousArms() {
        val way=listOf(south,fork,east)
        val cue=graph.junctions(RouteIndex(way)).single()
        assertEquals("GPX ke kanan",cue.label)
        assertTrue(cue.ahead(Course(way).locate(south)!!))
        assertFalse(cue.ahead(Course(way).locate(east)!!))
        assertEquals(3,cue.arms.size)
        assertTrue(graph.junctions(RouteIndex(listOf(south,east))).isEmpty())
        assertTrue(graph.junctions(RouteIndex(listOf(south,fork,east.copy(start=true)))).isEmpty())
        val cross=FootNetwork().apply { link(south,north);link(p(-100.0),east) }
        assertTrue(cross.junctions(RouteIndex(way)).isEmpty())
        assertNull(cross.trace(listOf(south,east)))
        val visits=graph.junctions(RouteIndex(way+listOf(east.copy(start=true),fork,south)))
        assertEquals(listOf(0,1),visits.map { it.leg })
        assertEquals("GPX ke kiri",visits.last().label)
    }

    @Test fun attachedPathKeepsIntermediateNodesAndDoesNotFillInMissingWays() {
        val result=graph.trace(listOf(p(1.0,-50.0),p(60.0,1.0)))!!
        assertEquals(3,result.size)
        assertEquals(fork,result[1])
        assertTrue(result.first().start)
        assertEquals(110.0,result.stats().distance,1.5)
        assertNull(graph.trace(listOf(north,east.copy(start=true))))
        assertNull(graph.trace(listOf(p(-60.0),east)))
        assertEquals(2,graph.trace(listOf(p(20.0,1.0),p(60.0,1.0)))!!.size)
        assertNull(graph.trace(listOf(north,north)))
        assertTrue(graph.trace(listOf(north,east,south))!!.size==5)
    }

    @Test fun auditKeepsGapsSeparateAndLeavesSourceAlone() {
        val original=listOf(south.copy(time=2000,ele=1.0),fork.copy(time=1000,ele=350.0),
            north.copy(start=true,time=3500),p(1000.0).copy(time=3900,ele=32.0,estimated=true))
        val audit=inspectTrack(original)
        assertEquals(1,audit.breaks)
        assertEquals(1,audit.unknown)
        assertEquals(1,audit.estimated)
        assertEquals(5,audit.count)
        assertEquals(1,audit.flags.count { it.index==2 })
        assertEquals(350.0,original[1].ele!!,.01)
        assertEquals(160,inspectTrack(List(1000) { south.copy(start=true) }).flags.size)
    }

    @Test fun cameraLeadNeverMovesMarkerOutOfBoundsOrChangesRotation() {
        for (angle in listOf(0.0,30.0,90.0,128.0,-130.0)) for (zoom in listOf(14.0,18.0,20.0)) {
            val initial=MapPlane(fork,zoom,angle,512)
            val target=initial.copy(center=initial.lead(fork,north,1024,480))
            assertTrue(target.fits(fork,1024,480))
            assertTrue(distance(target.center,north)<distance(fork,north))
            assertEquals(fork,initial.lead(fork,null,480,500))
        }
    }

    @Test fun motionFallsBackWhenNoSensorAndDropsQuietConfidenceWhenPhoneTurns() {
        val motion=HandMotion()
        assertFalse(motion.stationary(11000))
        repeat(60) { motion.update(false,0f,0f,9.81f,it*200L) }
        assertTrue(motion.stationary(12000))
        motion.update(true,0f,.9f,0f,12001L)
        assertFalse(motion.stationary(12002L))
        motion.clear()
        assertFalse(motion.stationary(22000))
    }

    @Test fun archiveRejectsSingleBadFixAndSingleVisit() {
        val atlas=SignalAtlas()
        val row=Sample(hike="a",lat=1.0,lon=110.0,altitude=null,time=5,accuracy=40.0)
        atlas.add(listOf(row))
        atlas.add(listOf(row,row))
        assertTrue(atlas.result().isEmpty())
        atlas.add(listOf(row.copy(hike="b"),row.copy(hike="b")))
        assertEquals(2,atlas.result().single().bad)
        assertEquals(3,atlas.result().single().visits)
    }

    @Test fun recoveryNeedsConsistentEvidenceAndHasDifferentAlertPatterns() {
        val window=FixWindow()
        fun step(ms: Long,x: Double=0.0,accuracy:Double=5.0,quiet:Boolean=false)=
            window.read(p(x),accuracy,ms,6,true,quiet,"",7,15)
        assertFalse(step(1000L).strong)
        assertTrue(step(3000L).strong)
        val drift=step(6000L,10.0,quiet=true)
        assertTrue(drift.drift)
        assertEquals("Kemungkinan posisi bergeser",drift.label(true))
        assertFalse(drift.usable)
        assertEquals("Posisi belum segar",drift.label(false))
        assertTrue(step(8000L).recovering)
        assertTrue(step(10000L).strong)
        assertFalse(step(11000L,accuracy=31.0).usable)
        assertFalse(step(13000L).usable)
        assertTrue(step(15000L).usable)
        assertFalse(step(100000L).usable)
        assertTrue(step(110000L).usable)
        assertFalse(step(111000L,accuracy=Double.NaN).usable)
        assertFalse(step(112000L).usable)
        assertEquals(3,listOf(78,85,89).map { vibrationForAlert(it).toList() }.distinct().size)
    }
}
