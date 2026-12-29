package id.haula.trail

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class FieldMathTest {
    private val start = Geo(-7.4,110.4)
    @Test fun destinationUsesDegreesAndWrapsAtDateline() {
        for (deg in listOf(0.0,90.0,180.0,253.5,360.0)) {
            val point = projectPoint(start,deg,13500.0)!!
            assertEquals(13500.0,distance(start,point),1e-5)
            assertEquals(deg%360,bearing(start,point),1e-6)
        }
        val end = projectPoint(Geo(0.0,179.999),90.0,2000.0)!!
        assertTrue(end.lon < -179.9)
        assertNull(projectPoint(start,360.1,500.0))
        assertNull(projectPoint(start,0.0,Double.NaN))
        assertNull(projectPoint(start,Double.NaN,10.0))
        assertNull(projectPoint(start,210.0,200001.0))
        assertEquals("0° U",headingText(359.8))
        assertEquals("315° BL",headingText(-45.0))
        assertEquals("8°00′00.0″ LS   111°00′00.0″ BT",dms(Geo(-7.99999999,110.99999999)))
    }

    @Test fun tiltAndOffDeviceMotionAreSeparated() {
        assertEquals(0.0,deviceTilt(0f,0f,-9.81f)!!,1e-4)
        assertEquals(90.0,deviceTilt(0f,9.81f,0f)!!,1e-4)
        assertEquals(45.0,deviceTilt(6.93f,0f,6.93f)!!,1e-4)
        assertNull(deviceTilt(0f,0f,0f))
        assertNull(deviceTilt(12f,5f,7f))
        assertNull(deviceTilt(Float.NaN,3f,4f))
    }

    @Test fun peakFilterAndTwilightAreOffline() {
        val peaks = listOf(4500.0,0.0,3000.0,200.0,5100.0).map {
            Peak("Hill $it","",if (it == 0.0) start else projectPoint(start,90.0,it)!!)
        }
        val list = surroundingPeaks(start,peaks,5000.0)
        assertEquals(3,list.size)
        assertEquals(peaks[3],list.first().peak)
        assertEquals(90.0,list.first().bearing,1e-5)
        assertEquals(4500.0,list.last().range,.001)
        val date = LocalDate.of(2026,6,21)
        val light = daylight(start,date,timeZoneAt(1))!!
        val civil = daylight(start,date,timeZoneAt(1),96.0)!!
        assertTrue(civil.first < light.first && civil.second > light.second)
    }

    @Test fun climbPreviewStopsAtBreaksAndRejectsOutdatedMatches() {
        val points = listOf(start,Geo(-7.401,110.4,1234.0),Geo(-7.403,110.4,1350.0),
            Geo(-7.408,110.4,1000.0,start=true), Geo(-7.409,110.4,1100.0))
        val route = RouteIndex(points)
        val match = route.course.locate(points[1])!!
        val here = route.locateMatch(match)!!
        assertEquals(0,route.climbAhead(here)!!.end.segment)
        assertNull(route.climbAhead(route.point(2.0)))
        assertEquals(1,route.climbAhead(route.point(3.0))!!.end.segment)
        assertNull(route.locateMatch(match.copy(total = 0.0)))
        assertNull(route.locateMatch(match.copy(closestPoint = points[3])))
        assertNull(route.locateMatch(match.copy(index = 9999)))
    }
}
