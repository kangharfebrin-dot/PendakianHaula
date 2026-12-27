package id.haula.trail

import java.time.LocalDate
import java.time.ZoneId
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class VersionTwoTest {
    private val city = Geo(-6.2,106.8)
    private val today = LocalDate.of(2026,12,23)
    @Test fun oldJsonRestoresWithSafeDefaults() {
        val old = """{"profile":{"name":"Haula","emergency":"A"},"gear":[{"name":"A","kind":"Jaket hangat"}],"hikes":[{"name":"Test","length":321.0}]}"""
        val lib = Json.decodeFromString<Library>(old)
        assertEquals("A",lib.profile.emergency)
        assertFalse(lib.profile.voice)
        assertTrue(lib.current!!.alerts.isEmpty())
        assertEquals(321.0,lib.current!!.length,0.0)
        assertEquals(0,lib.gear.single().serviceEvery)
        assertEquals(0,lib.profile.restMinutes)
    }
    @Test fun sunriseRespectsLocalZone() {
        val sun = daylight(city,today,ZoneId.of("Asia/Jakarta"))!!
        assertTrue(sun.first in "05:20".."05:50")
        assertTrue(sun.second in "17:55".."18:25")
        val central = daylight(city,today,ZoneId.of("Asia/Makassar"))!!
        assertEquals("06"+sun.first.drop(2),central.first)
        assertNull(daylight(Geo(82.0,0.0),today))
    }
    @Test fun deadlinesSurvivePauseAndNeverRepeat() {
        val p = Profile(waterMinutes=30, foodMinutes=60,restMinutes=20)
        val h = Hike("Uji",turnAt=5000,activeTime=1800000)
        val alerts = reminders(h,p,5000)
        assertEquals(listOf("turn","water","rest"),alerts.map { it.key })
        assertEquals(listOf("turn"),reminders(h.copy(paused=true),p,5000).map { it.key })
        val saved = h.copy(alerts=alerts.associate { it.key to it.stamp })
        assertTrue(reminders(saved,p,10000).isEmpty())
        assertEquals(3,reminders(saved.copy(activeTime=3600000),p,10001).size)
        assertEquals(listOf(1,1,1,3,3,3,1,1,1),sosUnits)
    }
    @Test fun gpsDetectsStationaryLowBatteryAndDeviation() {
        val h = Hike("Uji", mode=2)
        val p = Profile()
        assertEquals(20,gpsInterval(h,p,false,false,50))
        assertEquals(40,gpsInterval(h,p,true,false,80))
        assertEquals(40,gpsInterval(h,p,false,false,10))
        assertEquals(6,gpsInterval(h,p,true,true,10))
        assertEquals(20,gpsInterval(h,p.copy(adaptive=false),true,true,10))
        assertEquals("Lonjakan GPS",filterFix(city,city.copy(lat=-6.207,time=100000),5.0,6))
        assertTrue(remainingBattery(h.copy(startBattery=100,activeTime=3600000),90).contains("9 jam"))
    }
    @Test fun pinsSortedWithoutCrossingGpxGaps() {
        val points = listOf(city,city.copy(lat=-6.21),city.copy(lat=-6.3,start=true),city.copy(lat=-6.31))
        val t = Trail("Rute",points,listOf(Pin("B",points[3]),Pin("X",city.copy(lat=-6.26)),Pin("A",city.copy(lat=-6.205))))
        val stops = itinerary(t)
        assertEquals(listOf("A","B"),stops.map { it.pin.name })
        assertEquals(556.0,stops[0].along,2.0)
        val course = Course(points)
        assertEquals("A",nextStop(stops,points,course.locate(city)!!)!!.pin.name)
        assertNull(nextStop(stops,points,course.locate(points[1])!!))
        assertEquals("B",nextStop(stops,points,course.locate(points[2])!!)!!.pin.name)
    }
    @Test fun bagSelectedByMassAndVolume() {
        val tent = Gear("A","Tenda",weight=2500.0,volume=6.0)
        val small = Gear("B","Carrier",capacity=20.0,maxLoad=2.0,weight=100.0)
        val big = Gear("C","Carrier",capacity=20.0,maxLoad=3.0,weight=350.0)
        val p = Plan("Uji",camp=true,days=2)
        val gear = listOf(tent,small,big)
        val kit = packing(p,gear)
        assertEquals(big,kit.rows.first{ it.key=="Carrier" }.item)
        assertFalse(packing(p,listOf(small,tent)).rows.first{it.key=="Carrier"}.ready)
        val alt = tent.copy(name="Ringan",id=uid(),weight=1500.0)
        val plan = p.copy(choices=mapOf("Tenda" to Choice(gear=tent.id)))
        val items = gear+alt
        val lighter = lighterPlan(plan,items,packing(plan,items),null)!!
        assertEquals(alt.id,lighter.choices.getValue("Tenda").gear)
        assertEquals(small,packing(lighter,items).rows.first{it.key=="Carrier"}.item)
        val locked = plan.copy(choices=mapOf("Tenda" to Choice(gear=tent.id,packed=true)))
        assertNull(lighterPlan(locked,items,packing(locked,items),null))
        assertEquals("Beli",kit.rows.first{it.key=="Air"}.need())
    }
    @Test fun serviceDueIsResetByCheckingGear() {
        val g = Gear("A","Tenda",serviceEvery=2,serviceDays=90,purchased="2026-12-01")
        val stamp = today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val h = Hike("Uji",used=setOf(g.id),end=stamp)
        assertNull(care(g,listOf(h),today))
        assertNotNull(care(g,listOf(h,h),today))
        assertNull(care(g.copy(checked=today.toString()),listOf(h,h),today))
        assertNotNull(care(g,emptyList(),today.plusDays(100)))
        assertEquals(9,guides.size)
    }
}
