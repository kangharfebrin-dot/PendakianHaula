package id.haula.trail

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class Orbit43Test {
    @Test fun tiltedPinchKeepsAnchorAndRoundTrips() {
        val p=OrbitCamera(-7.4,110.5,11.0,26.0,52.0)
        for(x in listOf(.0,.23,-.4)) for(y in listOf(.0,-.45,.74)) {
            val ground=OrbitProjection(p,1.0).hit(x,y)!!
            val moved=p.move(x,y,-.07,.03,1.24,27.0)
            val q=DoubleArray(2)
            assertTrue(OrbitProjection(moved,1.0).locate(ground,q))
            assertEquals(x-.07,q[0],1e-7)
            assertEquals(y+.03,q[1],1e-7)
            assertTrue(distance(ground,OrbitProjection(moved,1.0).hit(q[0],q[1])!!)<.01)
        }
        assertEquals(0.0,p.copy(level=1.0).lean,0.0)
        assertTrue(p.heightKm<p.copy(pitch=0.0).heightKm)
    }

    @Test fun closeFlightsDoNotTakeAsLongAsCrossCountry() {
        val p=OrbitCamera(-7.45,110.5,11.0,32.0)
        val across=p.copy(lon=130.0,pitch=44.0)
        assertTrue(p.durationTo(p.copy(lat=-7.46),1200)<p.durationTo(across,1200))
        assertEquals(across,p.between(across,1.0))
        assertEquals(22.0,p.between(across,.5).pitch,.01)
        assertEquals(2,orbitStep(3.3,760,false))
        assertTrue(orbitStep(3.3,400,true)>=orbitStep(3.3,1000,true))
    }

    @Test fun favouriteRecoversExactlyAndCannotParseInvalidValues() {
        val f=EarthFavorite("Merbabu | timur",OrbitCamera(-7.445,110.4,10.8,-34.0,20.0))
        assertEquals(f,EarthFavorite.parse(f.line()))
        assertNull(EarthFavorite.parse("NaN|120|8|0|22|Rusak"))
        assertNull(EarthFavorite.parse("-8|120|100|0|22|Rusak"))
        assertNull(EarthFavorite.parse("0|0|0|0|0|"))
    }

    @Test fun occludedNeedsTwoRealRidgeSamples() {
        val p=OrbitCamera(-7.45,110.5,10.0,30.0,56.0)
        assertFalse(occludedPeak(p,p.center) { null })
        assertFalse(occludedPeak(p,p.center) { 1500.0 })
        assertTrue(occludedPeak(p,p.center) { if(it==p.center) 1500.0 else 1900.0 })
        assertFalse(occludedPeak(p.copy(pitch=0.0),p.center) { if(it==p.center) 1500.0 else 1900.0 })
    }

    @Test fun lightRotatesWithGeographyAndLocalTime() {
        val c=OrbitCamera(0.0,0.0)
        val day=java.time.Instant.parse("2026-03-21T12:00:00Z").epochSecond/60
        val a=orbitLight(c,day)
        val b=orbitLight(c,day-720)
        assertTrue(a.z>.9 && b.z<-.9)
        val morning=orbitLight(c,day-300)
        val turned=orbitLight(c.copy(roll=90.0),day-300)
        assertEquals(morning.x,turned.y,.001f)
    }
}
