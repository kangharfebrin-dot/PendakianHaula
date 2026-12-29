package id.haula.trail

import org.junit.Test
import org.junit.Assert.*
import kotlin.math.*

class HikingDetailTest {
    private val origin = Geo(-7.45,110.44)
    private fun point(m:Int,z:Double=100.0) = if (m==0) origin.copy(ele=z,time=100L,start=true) else
        projectPoint(origin,if (m<0) 270.0 else 90.0,abs(m.toDouble()))!!.copy(ele=z,time=100+m*1000L)
    private val trail = Trail("Awal",List(20){ point(it*100,100.0+it) },listOf(Pin("Pos",point(300))))
    @Test fun slopeRespectsCardinalAxesAndNoData() {
        assertEquals(45.0,groundSlope(0.0,1.0,38.0)!!.degrees,1e-9)
        assertEquals(270.0,groundSlope(1.0,0.0,38.0)!!.downhill!!,1e-9)
        assertEquals(0.0,groundSlope(0.0,1.0,38.0)!!.downhill!!,1e-9)
        assertNull(groundSlope(0.0,0.0,38.0)!!.downhill)
        assertNull(groundSlope(Double.NaN,0.0,38.0))
        assertEquals(11.5,objectHeight(10.0,1.5,45.0)!!,.0001)
        assertNull(objectHeight(5.0,1.0,90.0))
    }

    @Test fun completeCodesRoundTripToTheCentreOfTheirCells() {
        assertEquals("8FVC9G8F+6X",plusCode(Geo(47.36559,8.524997)))
        assertEquals("6FG22222+22",plusCode(Geo(0.0,0.0)))
        val random = java.util.Random(9283L)
        repeat(500) {
            val p = Geo(random.nextDouble()*24-12,random.nextDouble()*40+98)
            val decoded = parseCoordinates(plusCode(p).lowercase())!!
            assertTrue(distance(p,decoded) < 10.0)
            assertEquals(plusCode(p),plusCode(decoded))
        }
        assertTrue(distance(parsePlusCode("8FVC9G8F+6XQ")!!,Geo(47.36559,8.524997)) < 4.0)
        for (s in listOf("9G8F+6X","8FVC9G8F+","8FVC9G8F+6U","WWWWWWWW+WW","8FVC9G8F+6+"))
            assertNull(parsePlusCode(s))
    }

    @Test fun editMiddleAnchorsUndoAndBranch() {
        val s = Sketch().add(point(0)).add(point(100)).add(point(200))
        val m = s.move(1,point(150)).insert(1,point(120))
        assertEquals(4,m.points.size)
        assertEquals(120.0,distance(origin,m.points[1]),.001)
        assertEquals(m,m.undo().redo())
        assertEquals(s.points,m.undo().undo().points)
        assertEquals(m,m.undo().undo().redo().redo())
        assertEquals(s.points,s.remove(0).undo().points)
        assertEquals(s.remove(0),s.remove(0).undo().redo())
        assertEquals(s,s.insert(1,point(0)))
        assertEquals(s,s.move(1,point(200)))
        assertEquals(s,s.insert(-1,point(100)))
        assertTrue(m.remove(0).points.first().start)
        assertTrue(m.undo().remove(1).undone.isEmpty())
    }

    @Test fun joinedGpxPreservesGeometryAndAllSegmentBreaks() {
        val second = trail.copy(name="Kembali",points=reversePath(trail.points))
        val joined = joinTrails(listOf(trail,second),"Gabung")
        assertEquals(2,joined.points.count { it.start })
        assertEquals(2,joined.pins.map { it.id }.distinct().size)
        assertTrue(trail.sameGeometry(trail.copy(points=trail.points.map { it.copy(time=1234L) })))
        assertFalse(trail.sameGeometry(second))
        val bytes = java.io.ByteArrayOutputStream()
        Gpx.write(joined,bytes)
        val again = Gpx.read(bytes.toByteArray().inputStream(),"GPX") { null }
        assertEquals(2,again.points.count { it.start })
        assertEquals(joined.points.size,again.points.size)
        assertEquals(2,again.pins.size)
        assertEquals(trail.points.stats().distance*2,again.points.stats().distance,.1)
    }

    @Test fun privacyHidesRevisitsChordsAndMetadataWithoutWritingTheOriginal() {
        val path = listOf(0,250,330,-350,-420,0,510,610,920).mapIndexed { i,m -> point(m).copy(start=i==0) }
        val copy = trimmedTrail(path,100)!!
        assertEquals(3,copy.points.count { it.start })
        assertTrue(copy.points.all { it.time==0L && distance(it,path.first())>100 && distance(it,path.last())>100 })
        assertTrue(copy.points.stats().distance<300)
        assertTrue(copy.pins.isEmpty())
        assertTrue(path.any { it.time!=0L })
        val bytes = java.io.ByteArrayOutputStream()
        Gpx.write(copy,bytes)
        assertFalse("<time>" in bytes.toString("UTF-8"))
        assertEquals(3,Gpx.read(bytes.toByteArray().inputStream(),"Copy") { null }.points.count { it.start })
        assertNull(trimmedTrail(path,2000))
    }

    @Test fun automaticSectionsConserveDistanceAndNeverBridgeSegments() {
        val pts = List(31) { n -> point(n*40,if (n<10) 100.0 else 100.0+(n-10)*10).copy(start=n==0 || n==20) }
        val index=RouteIndex(pts)
        val stops=listOf(Milestone(Pin("A",pts[5]),200.0,5,0))
        for (slopes in listOf(true,false)) {
            val parts=index.automaticParts(stops,slopes)
            assertTrue(parts.size>=3)
            assertTrue(parts.all { it.start.segment==it.end.segment })
            assertEquals(index.distance,parts.sumOf { it.length },.001)
        }
    }

    @Test fun accuracyUsesBothEndsAndMarksBreaks() {
        val points = listOf(8.0,10.0,12.0,26.0,Double.NaN,11.0,9.0).mapIndexed { i,acc ->
            val p=point(i*10)
            Sample(hike="x",lat=p.lat,lon=p.lon,altitude=null,time=if(i==6) 700000 else p.time,accuracy=acc,start=i==5)
        }
        val quality = QualityTrace(points)
        assertArrayEquals(byteArrayOf(-1,0,1,2,3,-1,-1),quality.bands)
        assertEquals(2,quality.gaps)
        assertEquals(40.0,quality.lengths.sum(),.01)
    }
}
