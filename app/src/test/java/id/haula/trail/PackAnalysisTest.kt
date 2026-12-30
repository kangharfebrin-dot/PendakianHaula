package id.haula.trail

import org.junit.Test
import org.junit.Assert.*
import java.time.LocalDate
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString

class PackAnalysisTest {
    private val tent=Gear("Tenda A","Tenda",weight=2200.0,volume=6.0)
    private val stove=Gear("Kompor A","Kompor",weight=500.0,volume=1.0)
    private val water=Gear("Minum","Air",weight=1.0,stock=3200.0,unit="ml",consumable=true)
    private val snack=Gear("Menu","Makanan",weight=100.0,stock=6.0,unit="porsi",consumable=true)
    private val gear=listOf(tent,stove,water,snack)
    private val trip=Plan("Rencana",days=2,camp=true,people=3,
        team=listOf(PartnerLoad("A",2400.0),PartnerLoad("B",600.0)),
        daily=mapOf(1 to DailyNeed(2.0,2.0,60.0),2 to DailyNeed(1.2,1.0,40.0),3 to DailyNeed(5.0)))
    private fun row(p:Plan,k:String)=packing(p,gear).rows.first {it.key==k}
    @Test fun proposalsRespectCapacityAndNeedIndependentApproval() {
        val kit=packing(trip,gear)
        val proposal=trip.suggestTeam(kit)
        assertEquals("A",row(proposal,"Tenda").choice.owner)
        assertEquals("B",row(proposal,"Kompor").choice.owner)
        assertFalse(row(proposal,"Kompor").packed)
        assertFalse(row(proposal,"Tenda").ready)
        assertEquals(2200.0,row(proposal,"Tenda").choice.externalGrams,0.0)
        assertTrue(proposal.allocate(packing(proposal,gear)).isEmpty())
        assertTrue(trip.choices.isEmpty())
        val protected=trip.copy(choices=mapOf("Kompor" to Choice(gear=stove.id,packed=true)))
        assertTrue(protected.allocate(packing(protected,gear)).none { it.key=="Kompor" })
        assertEquals(trip,codec.decodeFromString<Plan>(codec.encodeToString(trip)))
    }
    @Test fun translateUnitsPreserveManualQuantitiesAndSkipPacked() {
        val target=trip.matchRations(packing(trip,gear))
        assertEquals(3200.0,row(target,"Air").choice.quantity,.001)
        assertEquals(3.0,row(target,"Makanan").choice.quantity,.001)
        assertEquals(100.0,trip.needTotal.fuel,.001)
        assertNull(trip.needTotal.quantity("Bahan bakar","buah"))
        val manual=trip.copy(choices=mapOf("Air" to Choice(water.id,4000.0,unit="ml"),"Makanan" to Choice(snack.id,1.0,true)))
        assertEquals(manual,manual.matchRations(packing(manual,gear)))
        assertEquals(target,target.matchRations(packing(target,gear)))
    }
    @Test fun recordedConsumptionDoesNotEditStockAndRejectsInvalidValues() {
        val start=Hike("Uji",packed=listOf(PackedGear(water.id,"Minum",2500.0,2500.0,false,true,"Air","ml")))
        val updated=start.withConsumption(water.id,1000.0)
        assertEquals(1500.0,updated.leftGrams,.01)
        assertEquals(2500.0,updated.load,.01)
        assertEquals(3200.0,water.stock,.01)
        assertEquals(1000.0,updated.stockDebit(water)!!,.01)
        assertEquals(updated,updated.withConsumption(water.id,2600.0))
        assertEquals(updated,updated.withConsumption(water.id,Double.NaN))
        assertEquals(start,updated.withConsumption(water.id,0.0))
        val done=updated.copy(stockApplied=true)
        assertEquals(done,done.withConsumption(water.id,0.0))
    }
    @Test fun reservationsRespectDatesAndDoNotCountTemplatesOrOtherOwners() {
        val date=LocalDate.now().plusDays(5)
        val main=trip.copy(date=date.toString(),choices=mapOf("Tenda" to Choice(tent.id),"Air" to Choice(water.id,2000.0,unit="ml")))
        val before=main.copy(id=uid(),date=date.minusDays(2).toString())
        val overlapping=main.copy(id=uid(),date=date.plusDays(1).toString())
        val external=overlapping.copy(id=uid(),choices=mapOf("Tenda" to Choice(tent.id,owner="A")))
        val lib=Library(gear=gear,plans=listOf(main,before,external,overlapping.copy(id=uid(),template=true)))
        val kit=packing(main,gear)
        assertEquals(water,lib.reservations(main,kit).single().gear)
        val conflicts=lib.copy(plans=lib.plans+overlapping).reservations(main,kit)
        assertTrue(conflicts.any {it.gear==tent && it.need==2.0})
    }
    @Test fun comparingToolsPreservesPackedItemsAndExistingPlan() {
        val light=tent.copy(id=uid(),weight=1900.0)
        val broken=tent.copy(id=uid(),condition="Rusak",weight=900.0)
        val all=gear+listOf(light,broken)
        val main=trip.copy(choices=mapOf("Tenda" to Choice(tent.id)))
        val kit=packing(main,all)
        val choice=main.compareGear(row(main,"Tenda"),kit,all,null).single()
        assertEquals(light,choice.item)
        assertEquals(300.0,kit.weight-choice.grams,.01)
        val packed=main.copy(choices=mapOf("Tenda" to Choice(tent.id,packed=true)))
        assertTrue(packed.compareGear(row(packed,"Tenda"),packing(packed,all),all,null).isEmpty())
    }
    @Test fun balanceAndReviewNeverDropEssentials() {
        val items=listOf(Gear("p","Peluit",weight=50.0),Gear("k","Kompas",weight=120.0))
        val kit=packing(trip,items)
        val result=trip.balance(kit)
        assertEquals(1,result.choices["Kompas"]?.side)
        assertEquals(2,result.choices["Peluit"]?.side)
        assertEquals(kit.rows.size,packing(result,items).rows.size)
        val h=Hike("Uji",end=now(),length=3600.0,used=setOf(tent.id),
            packed=listOf(PackedGear(tent.id,tent.name,1.0,2200.0,false,false,"Tenda")),
            forgotten=listOf("P3K","p3k"),feedback=mapOf(tent.id to "Rusak"))
        val history=listOf(h,h.copy(id=uid(),forgotten=listOf("P3K")))
        assertEquals(2,gearLessons(history).first {it.name=="P3K"}.times)
        val wear=tent.copy(serviceEvery=3).wear(history)
        assertEquals(1,wear.remaining)
        assertEquals(7.2,wear.km,.01)
        assertEquals(2,wear.issues.size)
    }
}
