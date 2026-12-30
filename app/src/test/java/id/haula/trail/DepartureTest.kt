package id.haula.trail

import org.junit.Test
import org.junit.Assert.*
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString

class DepartureTest {
    private val a=Geo(-7.0,110.0)
    private val b=Geo(-7.01,110.0)
    @Test fun personalDatedWaterWinsAndExcludesClosed() {
        fun mark(status:String,date:String,point:Geo=a)=
            Pin(status,point,"Sumber air",visits=listOf(SiteVisit(date,status)))
        val raw=Pin("Mata air",a,"Sumber air")
        val dry=mark("Kering","2026-01-05",a.copy(lat=-7.00008))
        val previous=mark("Air mengalir","2026-01-04")
        val later=mark("Air mengalir","2026-01-06")
        val other=raw.copy(id=uid(),at=b)
        val list=listOf(raw,dry,previous,later,other)
        val water=waterMarks(list,"2026-01-05")
        assertEquals(listOf(dry),water.omitted)
        assertEquals(listOf(other),water.available)
        assertEquals(listOf(later,other),waterMarks(list,"2026-01-06").available)
        assertFalse(SiteVisit("2025-02-29","Kering").validOn("2026-01-05"))
    }

    @Test fun routeChangesResetGuidanceWithoutChangingTheLogOrPlan() {
        val main=Trail("Utama",listOf(a,b))
        val secondary=Trail("Lain",listOf(b,a))
        val plan=Plan("Tes",trail=main.id,escapeTrail=secondary.id)
        val data=Library(plans=listOf(plan),trails=listOf(main,secondary))
        val old=Hike("Tes",trail=main.id,plan=plan.id,length=700.0,returnCount=20,
            targetPin="goal",onCourse=a,progressHint=233.0,reliable=b)
        val next=old.switchTrail(true,data)!!
        assertEquals(secondary.id,next.navigationId)
        assertEquals(main.id,next.trail)
        assertEquals(old.length,next.length,0.0)
        assertEquals(b,next.reliable)
        assertEquals(0,next.returnCount)
        assertEquals("",next.targetPin)
        assertNull(next.progressHint)
        assertNull(next.onCourse)
        assertEquals(main.id,next.switchTrail(false,data)?.navigationId)
        assertNull(old.switchTrail(true,Library()))
        assertEquals("",plan.primary(secondary.id).escapeTrail)
        assertEquals(secondary.id,plan.escapeTrail)
    }

    @Test fun defaultFieldsSurviveOldArchivesAndRoundTrip() {
        val legacy=codec.decodeFromString<Library>("""{"hikes":[{"name":"lama","trail":"gpx"}],"plans":[{"name":"rencana"}],"pins":[{"name":"air","at":{"lat":-7.0,"lon":110.0}}]}""")
        assertEquals("gpx",legacy.current?.navigationId)
        assertTrue(legacy.pins.single().visits.isEmpty())
        assertEquals(0L,legacy.plans.first().contactAt)
        val data=legacy.copy(pins=listOf(legacy.pins.first().copy(visits=listOf(SiteVisit("2026-01-01","Kering")))))
        assertEquals(data,codec.decodeFromString<Library>(codec.encodeToString(data)))
    }
}
