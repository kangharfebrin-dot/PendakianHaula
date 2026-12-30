package id.haula.trail

import org.junit.Test
import org.junit.Assert.*

class TripReviewTest {
    private val day="2031-01-01"
    private val water=Gear("Air minum","Air",unit="ml",consumable=true,stock=5000.0)
    private fun row(g:Gear,quantity:Double=1.0):PackingRow {
        val choice=Choice(gear=g.id,quantity=quantity,unit=g.unit)
        val r=PackingRow(g.kind,"Pribadi",false,g,choice,"Siap")
        return r.copy(choice=choice.copy(packed=true,packedState=r.fingerprint()))
    }
    @Test fun checksConfirmedRationsAgainstDayTotalsWithoutChangingTheBag() {
        val plan=Plan("Pribadi",date=day,days=3,daily=mapOf(1 to DailyNeed(1.5),2 to DailyNeed(1.0),7 to DailyNeed(50.0)))
        val bag=Packing(listOf(row(water,2000.0)))
        assertEquals(1,bag.packed)
        val review=Library().tripReview(plan,bag,null,day)
        assertEquals(2,review.size)
        assertEquals("Air",review.last().title)
        assertTrue("500" in review.last().details && "ml" in review.last().details)
        assertEquals(Screen.KIT,review.last().screen)
        assertEquals(1,bag.packed)
        assertEquals(2000.0,bag.rows.single().choice.quantity,0.0)
        assertTrue(plan.choices.isEmpty())
        val full=Packing(listOf(row(water,2500.0)))
        assertTrue(Library().tripReview(plan.copy(days=2),full,null,day).isEmpty())
        val wrong=Packing(listOf(row(water.copy(unit="botol"),3.0)))
        assertTrue("satuan" in Library().tripReview(plan,wrong,null,day).last().details)
    }
    @Test fun handlesVisitDatesDistanceAndBothRoutesWithoutStitchingBreaks() {
        val a=Geo(-7.0,110.0)
        val t=Trail("Utama",listOf(a,a.copy(lon=110.01),a.copy(lon=110.1,start=true)))
        val other=Trail("Lain",listOf(a.copy(lat=-7.05),a.copy(lat=-7.05,lon=110.01)))
        val closed=Pin("Pintu",a.copy(lon=110.005),visits=listOf(SiteVisit(day,"Akses tertutup"), SiteVisit("2031-02-01","Akses terbuka")))
        val water=Pin("Air",closed.at.copy(lat=-7.05),visits=listOf(SiteVisit(day,"Kering")))
        val missed=water.copy(name="Jeda",id="j",at=a.copy(lon=110.05))
        val p=Plan("P",date=day,trail=t.id,escapeTrail=other.id)
        val db=Library(pins=listOf(closed,water,missed),trails=listOf(t,other))
        val notes=db.tripReview(p,Packing(emptyList()),t,day)
        assertEquals(2,notes.size)
        assertEquals(listOf(closed.at,water.at),notes.map {it.spot})
        assertEquals(listOf(t.id,other.id),notes.map {it.id})
        assertTrue(notes.all {it.screen==Screen.MAP})
        assertEquals(1,db.tripReview(p,Packing(emptyList()),t,"2031-03-01").size)
        assertEquals(0,db.tripReview(p,Packing(emptyList()),t,"2030-03-01").size)
    }
    @Test fun detectsServiceDueDuringTripTeamLoadVolumeAndStaleFingerprint() {
        val bag=Gear("Tas A","Carrier",capacity=2.0,checked="2030-12-03",serviceDays=30)
        val r=row(water.copy(volume=.001),2500.0)
        val other=PackingRow("Tenda","Regu",true,null,Choice(owner="Rekan",confirmed=true,externalGrams=700.0),"Siap")
        val items=Packing(listOf(row(bag),r.copy(choice=r.choice.copy(packedState="lama")),other))
        val p=Plan("P",date=day,days=2,people=2,team=listOf(PartnerLoad("Rekan",500.0)))
        val checks=Library().tripReview(p,items,null,day)
        assertEquals(4,checks.size)
        for(s in listOf("Perawatan","Periksa ulang","Kapasitas","Pembagian"))assertTrue(checks.any {s in it.title})
        assertFalse(Library().tripReview(p.copy(days=1),items,null,day).any {"Perawatan" in it.title})
    }
    @Test fun staysCompatibleWithEarlierBehaviorWhenFollowingIsDisabled() {
        val t=Trail("Asli",listOf(Geo(-7.0,110.0),Geo(-7.0,110.08)))
        val p=Plan("P",date=day,trail=t.id)
        val list=Library(trails=listOf(t)).tripReview(p,Packing(emptyList()),null,day)
        assertTrue(list.isEmpty())
    }
}
