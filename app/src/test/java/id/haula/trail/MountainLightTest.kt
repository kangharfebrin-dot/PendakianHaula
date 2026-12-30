package id.haula.trail

import org.junit.Test
import org.junit.Assert.*
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

class MountainLightTest {
    val start=Geo(-7.0,110.0)
    val top=Geo(-6.99,110.0,1300.0)
    @Test fun sunSeasonTimeZonesAndShading() {
        val day=LocalDate.parse("2028-03-20")
        val eq=Geo(0.0,105.0)
        val noon=sunAt(eq,day,720,timeZoneAt(1))
        val next=sunAt(eq,day,780,timeZoneAt(2))
        assertTrue(noon.elevation>86)
        assertEquals(noon.elevation,next.elevation,.1)
        val morning=sunAt(eq,day,420,timeZoneAt(1))
        assertTrue(morning.bearing in 87.0..93.0)
        assertTrue(sunAt(eq,day,1020,timeZoneAt(1)).bearing in 267.0..273.0)
        assertEquals(Sight.DARK,terrainSun(eq,sunAt(eq,day,0,timeZoneAt(1))){ 15.0 }.status)
        assertEquals(Sight.OPEN,terrainSun(eq,morning){ 15.0 }.status)
        assertEquals(Sight.RIDGE,terrainSun(eq,morning){ if(distance(it,eq)>100) 400.0 else 15.0 }.status)
        assertEquals(Sight.MISSING,terrainSun(eq,morning){ null }.status)
    }
    @Test fun ridgeRequiresActualHeights() {
        assertEquals(Sight.OPEN,sightCheck(start,top){ 900.0 }.status)
        assertEquals(Sight.RIDGE,sightCheck(start,top){ if(distance(start,it) in 400.0..750.0) 1700.0 else 900.0 }.status)
        assertEquals(Sight.MISSING,sightCheck(start,top){ if(distance(start,it) in 400.0..750.0) null else 900.0 }.status)
        val line=crossProfile(start,0.0,500){ if (it.lon<110.0) null else it.lon*10 }
        assertNull(line.first())
        assertEquals(1100.0,line[20]!!.ele!!,.001)
        assertEquals(250.0,distance(line.last()!!,start),.01)
    }
    @Test fun walkingStaysOnOneLegAndCinematicTurnsTakeShortestArc() {
        val t=RouteIndex(listOf(start,top,Geo(-8.0,109.0,start=true),Geo(-8.0,108.999)))
        val walking=t.tour(t.segment(0).end,2,1f)!!
        assertEquals(0f,walking.angle,.01f)
        assertTrue(walking.walking)
        val flight=t.tour(t.segment(1).start,1,1f)!!
        assertTrue(flight.zoom>1)
        val smoother=TourSmoother()
        smoother.advance(flight.copy(angle=178f),0,1L,true)
        val next=smoother.advance(flight.copy(angle=-178f),0,50000001L,true)!!
        assertTrue(next.angle in 178f..180f)
        assertEquals(flight,smoother.advance(flight,1,50000002L,true))
    }
}
