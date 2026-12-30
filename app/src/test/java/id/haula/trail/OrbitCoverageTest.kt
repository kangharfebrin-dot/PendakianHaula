package id.haula.trail

import org.junit.Test
import org.junit.Assert.*

class OrbitCoverageTest {
    private fun tile(id:Int,left:Double,right:Double)=EarthTile(id,"T",left,-1.0,right,1.0,3,0,200)
    private val regions=listOf(tile(1,100.0,102.0),tile(2,101.0,103.0),tile(3,100.0,101.0))
    private fun at(x:Double)=Geo(0.0,x)
    @Test fun clipsSparseGpxAndUnionsAllCoincidentTiles() {
        val points=listOf(at(99.0),at(104.0))
        for(direction in listOf(points,points.reversed())) for(tiles in listOf(regions,regions.reversed())){
            val total=orbitCoverage(direction,tiles)
            assertEquals(.60,total.ratio,1e-6)
            assertEquals("60%",total.percent)
            assertEquals(3,total.areas.size)
            assertTrue(regions.any {it.contains(total.sample!!)})
        }
        val northSouth=orbitCoverage(listOf(Geo(-2.0,102.0),Geo(2.0,102.0)),regions)
        assertEquals(.5,northSouth.ratio,1e-6)
    }
    @Test fun gapsAndDuplicatePointsDoNotAddFalseCoverage() {
        val line=listOf(at(98.0),at(99.0),at(99.0),at(101.0).copy(start=true),at(102.0))
        val c=orbitCoverage(line,regions)
        assertEquals(.5,c.ratio,1e-6)
        assertEquals(distance(line[0],line[1])*2,c.length,.001)
        val skipped=orbitCoverage(listOf(at(99.0),at(105.0).copy(start=true)),regions)
        assertEquals(0.0,skipped.length,.0)
        assertTrue(skipped.areas.isEmpty())
        assertNull(skipped.sample)
        assertEquals("100%",orbitCoverage(listOf(at(101.0),at(102.0)),regions).percent)
        assertEquals("0%",orbitCoverage(listOf(at(179.0),at(-179.0)),regions).percent)
    }
    @Test fun crossingAntimeridianClipsOnBothSidesOfIt() {
        val tiles=listOf(tile(1,-180.0,-179.5),tile(2,179.5,180.0))
        val p=listOf(at(179.0),at(-179.0))
        for(q in listOf(p,p.reversed()))assertEquals(.5,orbitCoverage(q,tiles).ratio,1e-6)
    }
    @Test fun nearCompleteIsNotReportedAsComplete() {
        val p=listOf(at(99.993),at(102.7))
        assertEquals(">99%",orbitCoverage(p,regions).percent)
        assertEquals("<1%",orbitCoverage(listOf(at(98.0),at(100.002)),regions).percent)
        val line=List(40000) {at(98.0+it/10000.0)}
        var n=0
        val result=orbitCoverage(line,regions){n++}
        assertTrue(n>100)
        assertEquals(.5,result.ratio,.0001)
        assertTrue(runCatching { orbitCoverage(line,regions){error("stop")} }.isFailure)
    }
}
