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

    @Test fun codeCellCornersRetainPreciseExtensionsAndRotateWithTheMap() {
        val code=plusCode(origin)
        val cell=codeCell(code)!!
        assertEquals(parsePlusCode(code),cell.center)
        assertEquals(.000125,cell.corners[1].lon-cell.corners[0].lon,1e-9)
        assertEquals(.000125,cell.corners[3].lat-cell.corners[0].lat,1e-9)
        val next=codeCell(code+"M")!!
        assertEquals(.000125/4,next.corners[1].lon-next.corners[0].lon,1e-9)
        assertEquals(.000125/5,next.corners[3].lat-next.corners[0].lat,1e-9)
        assertNull(codeCell(code+"U"))
        assertTrue(Scene().sameLayers(Scene(codeBox=cell.corners)))
    }

    @Test fun middleZoneHidesChordsAndCannotRecoverOriginalTextOrMetadata() {
        val path=listOf(0,230,420,880,980,1260,1600,1920).map { point(it) }
        val z=point(650)
        val result=trimmedTrail(path,100,listOf(z))!!
        assertEquals(2,result.points.count { it.start })
        assertEquals(6,result.points.size)
        assertEquals("Jalur",result.name)
        val bytes=java.io.ByteArrayOutputStream()
        Gpx.write(result,bytes)
        val again=Gpx.read(bytes.toByteArray().inputStream(),"Copy") { null }
        assertEquals(2,again.points.count { it.start })
        assertTrue(again.pins.isEmpty())
        assertTrue(again.points.all { it.time==0L && distance(it,z)>100 })
        assertNull(trimmedTrail(path,100,listOf(z.copy(lat=Double.NaN))))
        assertNull(trimmedTrail(path,100,List(5){z}))
        assertNull(trimmedTrail(path,500,listOf(point(880),point(1450))))
        assertEquals(8,path.count { it.time!=0L })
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

    @Test fun overnightStagesResetRestsAndPreserveDistanceAndReturnPasses() {
        val route=RouteIndex(trail.points + trail.points.reversed().drop(1).map { it.copy(start=false) })
        val pace=WalkPace(1.0,0,10)
        val days=WalkDays(route,doubleArrayOf(28.0,10.0,10.0,-2.0,Double.NaN,0.0),360,pace)
        assertEquals(3,days.stages.size)
        assertEquals(3L,days.days)
        assertEquals(route.distance,days.stages.sumOf { it.distance },.01)
        assertEquals(route.totals.up,days.stages.sumOf { it.ascent },.01)
        assertEquals(420L,days.eta(route.point(10.0)))
        assertEquals(360+1440L,days.stages[1].departure)
        assertTrue(days.eta(route.point(11.0))>1440)
        assertTrue(days.eta(route.point(29.0))>2880)
        assertEquals(10L,days.pauses)
        assertEquals(days.finish,days.eta(route.point(route.last)))
        assertEquals(360L+pace.total(route.distance,route.totals.up),
            WalkDays(route,doubleArrayOf(),360,pace).finish)
        val long=RouteIndex(listOf(point(0),point(15000),point(16000)))
        val overnight=WalkDays(long,doubleArrayOf(1.0),360,WalkPace(.5,0,0))
        assertTrue(overnight.stages[1].departure>overnight.stages[0].end)
        assertEquals(3L,overnight.days)
    }

    @Test fun waterAndUpcomingMarkersDoNotInventConnectionsOrUnknownSources() {
        val path=trail.points.mapIndexed { i,p -> if (i==10) p.copy(start=true) else p }
        val route=RouteIndex(path)
        val stops=listOf(2,4,6,7,11,14).map { i ->
            Milestone(Pin("P"+i,path[i],if (i==6) "Sumber air" else "Pos"),
                route.point(i.toDouble()).along,i,if (i<10) 0 else 1)
        }
        val gaps=waterGaps(route,stops)
        assertEquals(3,gaps.size)
        assertTrue(gaps.all { it.start.segment==it.end.segment })
        assertEquals(900.0,gaps.first().meters,.01)
        assertEquals(route.distance,gaps.sumOf { it.meters },.01)
        assertEquals(2,waterGaps(route,stops.map{it.copy(offset=60.0)}).size)
        fun start(i:Int)=Match(0.0,i*100.0,route.distance,path[i],i,path[i])
        assertEquals(stops.take(3),upcomingStops(stops,path,start(0)))
        assertEquals(listOf(stops[3]),upcomingStops(stops,path,start(6)))
        assertTrue(upcomingStops(stops,path,start(8)).isEmpty())
    }
}
