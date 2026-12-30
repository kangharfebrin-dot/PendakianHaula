package id.haula.trail

import org.junit.Test
import org.junit.Assert.*
import kotlin.math.*

class OrbitTest {
    @Test fun hiddenHemisphereSpaceAndPolesNeverMasqueradeAsAHit() {
        val p=OrbitProjection(OrbitCamera(0.0,180.0),640.0)
        assertNull(p.hit(297.0,0.0))
        assertNull(p.hit(Double.NaN,0.0))
        val tmp=DoubleArray(2)
        assertFalse(p.locate(Geo(0.0,0.0),tmp))
        assertTrue(p.locate(Geo(0.0,-179.5),tmp))
        assertEquals(-179.5,p.hit(tmp[0],tmp[1])!!.lon,1e-9)
        assertEquals(90.0,p.hit(0.0,-p.radius)!!.lat,1e-6)
    }

    @Test fun pickingRoundTripsAfterZoomRotationAndDatelineCrossing() {
        val out=DoubleArray(2)
        for (p in listOf(Geo(-7.45,110.44),Geo(55.0,179.98),Geo(-64.0,-179.9))) {
            for(z in listOf(0.0,4.0,10.0,14.0)) for(angle in listOf(-170.0,0.0,88.0)) {
                val eye=OrbitProjection(OrbitCamera(p.lat,p.lon,z,angle),1080.0)
                for(x in -3..3)for(y in -3..3) {
                    val q=eye.hit(x*102.0,y*102.0)!!
                    assertTrue(eye.locate(q,out))
                    assertEquals(x*102.0,out[0],.000001)
                    assertEquals(y*102.0,out[1],.000001)
                }
            }
        }
    }

    @Test fun movingPinchKeepsTheGeographicAnchorUnderTheFingers() {
        for(level in listOf(.0,1.4,9.0,13.0)) {
            val eye=OrbitCamera(-7.45,110.4,level,51.0)
            val start=OrbitProjection(eye,1.0).hit(.185,-.085)!!
            val p=eye.move(.185,-.085,.046,.038,1.32,23.0)
            val end=OrbitProjection(p,1.0).hit(.231,-.047)!!
            assertTrue(distance(start,end)<.0001)
            assertEquals(eye,eye.move(.1,.2,.2,.3,Double.NaN,1.0))
        }
    }

    @Test fun flightsUseShortArcAndSettleAtTheExactDestination() {
        val a=OrbitCamera(1.0,179.5,12.0,170.0)
        val b=OrbitCamera(2.0,-179.5,12.0,-170.0)
        assertEquals(a,a.between(b,0.0))
        assertEquals(b,a.between(b,1.0))
        val mid=a.between(b,.5)
        assertTrue(abs(mid.lon)>179)
        assertTrue(abs(mid.roll)>179)
        assertTrue(mid.level<8)
        val p=a.between(a.copy(lat=-1.0,lon=-.5),.5)
        assertTrue(p.lat.isFinite()&&p.lon.isFinite()&&p.level in 0.0..14.0)
        val flat=orbitRouteCamera(listOf(Geo(-2.0,179.995),Geo(-2.0,-179.995)))
        assertTrue(abs(flat.lon)>179)
        assertTrue(flat.level>10)
    }

    @Test fun drapeMatchesGroundMetresAtAllFourEdgesAndDoesNotRepeat() {
        val dy=5760/(EARTH*RAD)
        val dx=dy/cos(-7.4*RAD)
        val tile=EarthTile(3,"Puncak",110.0-dx,-7.4-dy,110.0+dx,-7.4+dy,3,0,300)
        val p=EarthPixels(tile,2,2,intArrayOf(0xff214f22.toInt(),0xff0ac423.toInt(),0xffcefe67.toInt(),0xff0ee444.toInt()))
        val wrapper=GroundImage(tile.center,p)
        assertEquals(.5f,wrapper.u(0f),.0001f)
        assertEquals(.5f,wrapper.v(0f),.0001f)
        assertEquals(-.5f,wrapper.u(-5760f),.0001f)
        assertEquals(1.5f,wrapper.v(5760f),.0001f)
        assertEquals(p.data[0],p.at(tile.west,tile.north))
        assertEquals(p.data[3],p.at(tile.east,tile.south))
        assertEquals(p.data[0],mixEarth(p.data[0],p.data[1],0))
        assertEquals(p.data[1],mixEarth(p.data[0],p.data[1],256))
        assertNull(EarthDrape(listOf(wrapper)).best(6000f,100f))
        assertEquals("2023, 2024",tile.yearsLabel)
    }

    @Test fun memoryBudgetLimitsPixelsInPortraitLandscapeAndSmallPreviews() {
        assertEquals(OrbitSize(360,640),orbitSize(360,640,false,false))
        for (w in listOf(320,1080,2560,6000))for (h in listOf(306,790,2400)) {
            val quick=orbitSize(w,h,true,false)
            val crisp=orbitSize(w,h,false,false)
            val low=orbitSize(w,h,false,true)
            assertTrue(quick.width*quick.height<=170001)
            assertTrue(crisp.width*crisp.height<=1720001)
            assertTrue(low.width*low.height<=720001)
            assertTrue(quick.width<=crisp.width && quick.height<=crisp.height)
        }
    }
}
