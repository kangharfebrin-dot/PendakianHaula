package id.haula.trail

import org.junit.Assert.*
import org.junit.Test

class FinderTest {
    @Test fun allReleaseToolsAreSearchableAndTargetAScreen() {
        val codes=(1..66).map { "H"+it.toString().padStart(2,'0') }+(1..7).map {"S0$it"}
        assertEquals(codes,releaseFeatures().map {it.id})
        for (key in codes) {
            val feature=searchFeatures(key).single()
            assertEquals(key,feature.destination("contoh").tool)
            assertTrue(feature.title.isNotBlank() && feature.hint.isNotBlank())
        }
    }

    @Test fun everyRequestHasAReachableDestinationAndSourceIsPreserved() {
        val all = trailFeatures
        val ids = all.map { it.id }.toSet()
        assertEquals(all.size,ids.size)
        for (i in 1..10) assertTrue("P"+i.toString().padStart(2,'0') in ids)
        for (i in 1..25) assertTrue("B"+i.toString().padStart(2,'0') in ids)
        assertTrue(all.all { it.group in featureGroups.indices && it.page!=Screen.FINDER })
        assertEquals("N03",searchFeatures("kartu KONTAK").single().id)
        assertEquals("B17",searchFeatures("gpx privasi").single().id)
        assertTrue(searchFeatures("vegetasi GPS",3).isNotEmpty())
        assertTrue(searchFeatures("vegetasi GPS",4).isEmpty())
        assertEquals("rekaman",searchFeatures("P02").single().destination("id").extra)
        assertEquals(Screen.REPORT,searchFeatures("B17").single().destination("h",asReport=true).page)
    }

    @Test fun aliasesAndFavoritesKeepEveryTargetAndTheOriginalDefaults() {
        for(i in 1..7)assertEquals("E0$i",searchFeatures("e-$i").single().id)
        assertTrue(searchFeatures("maps satelit").any {it.id=="E03"})
        assertTrue(searchFeatures("citra 3 d").any {it.id=="E04"})
        assertTrue(searchFeatures("globe gpx").any {it.id=="E06"})
        assertTrue(searchFeatures("tracking GPS").isNotEmpty())
        val old=Profile()
        val picked=old.withShortcut("E06",true).withShortcut("bad",true).withShortcut("E06",true)
        assertEquals(listOf("E06"),picked.shortcuts)
        assertEquals("jalur",searchFeatures("E06").single().destination("test").extra)
        assertEquals(old,picked.withShortcut("E06",false))
    }

    @Test fun contactSummaryUsesOnlyReviewedFields() {
        val plan=Plan("Lawu",people=3,date="2026-12-30",days=2,schedule="Jadwal pribadi",
            weather="Cuaca X",emergency="12345678",notes="Rumah",trail="g")
        val t=Trail("Cemoro",emptyList(),id="g",note="Privat")
        fun card(date:String="2026-12-31",minute:Int=913,body:String="Hubungi pendamping",withSchedule:Boolean=false)=
            contactCard(plan,t,date,minute,1,body,withSchedule)
        val text=card()!!
        assertTrue(text.contains("2026-12-31 15:13 WIB"))
        assertTrue(text.contains("3 orang"))
        assertTrue(text.contains("Cemoro"))
        listOf(plan.schedule,plan.emergency,plan.weather,plan.notes,t.note).forEach { assertFalse(it in text) }
        assertTrue(plan.schedule in card(withSchedule=true)!!)
        assertNull(card("2026-11-01"))
        assertNull(card(minute=-1))
        assertNull(card(minute=1440))
        assertNull(card(body="   "))
    }

    @Test fun shoeSwapConservesDistanceAndLeavesHistoricalHikesAlone() {
        val h=Hike("Selesai",end=2,shoeId="a",length=14000.0)
        val swap=h.copy(nextShoe="b",swapMeters=3500.0)
        val db=Library(hikes=listOf(h,swap,swap.copy(end=0)))
        assertEquals(17500.0,db.mileage("a"),.001)
        assertEquals(10500.0,db.mileage("b"),.001)
        assertFalse(swap.copy(swapMeters=16000.0).shoeSwap)
        assertFalse(swap.copy(nextShoe="a").shoeSwap)
        assertEquals(0.0,db.mileage(""),.001)
    }
}
