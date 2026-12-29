package id.haula.trail

import org.junit.Assert.*
import org.junit.Test

class PackGuideTest {
    private val plan = Plan("Uji pendakian", camp = true, choices = mapOf(
        "Kompor" to Choice(owner = "Anggota lain"),
        "Tenda" to Choice(owner = "Anggota lain", confirmed = true),
        "Air" to Choice(quantity = 3.0, unit = "liter"),
    ))
    private val gear = listOf(
        Gear("Tas 55 L","Carrier",capacity = 55.0,weight = 1200.0),
        Gear("Peluit biru","Peluit",weight = 8.0,brand = "Contoh"),
        Gear("Matras gulung","Matras",weight = 420.0),
        Gear("Jaket rusak","Jas hujan",condition = "Rusak"),
        Gear("Air minum","Air",unit = "liter",stock = 1.0,consumable = true),
        Gear("Pangan","Makanan",consumable = true),
    )

    @Test fun orderAndSkipNeverConfirmMissingOrSharedGoods() {
        val kit = packing(plan, gear)
        val expected = listOf("Carrier","Matras","Peluit")
        assertEquals(expected, kit.queue(emptyList()).map { it.key })
        assertEquals(listOf("Matras","Peluit","Carrier"),kit.queue(listOf("Carrier")).map { it.key })
        assertEquals(1,kit.packed)
        assertEquals("Tenda",kit.rows.single { it.packed }.key)
        assertNull(plan.packChange(kit.rows.first { it.key == "Air" },true))
        assertNull(plan.packChange(kit.rows.first { it.key == "Jas hujan" },true))
        assertFalse(kit.rows.first { it.key == "Kompor" }.packable)
    }

    @Test fun confirmingOneItemIsReversibleWithoutOverwritingOtherEdits() {
        val kit = packing(plan, gear)
        val mark = requireNotNull(plan.packChange(kit.rows.single { it.key == "Peluit" },true))
        val updated = mark.apply(plan)
        assertEquals(2,packing(updated,gear).packed)
        assertEquals(1,packing(plan,gear).packed)
        assertEquals(plan,mark.undo(updated))
        val concurrent = updated.copy(notes = "Catatan baru")
        assertEquals(plan.copy(notes = "Catatan baru"),mark.undo(concurrent))
        val manual = updated.copy(choices = updated.choices + ("Peluit" to Choice(quantity = 2.0)))
        assertEquals(manual,mark.undo(manual))
        assertEquals(manual,mark.apply(manual))
        assertFalse(mark.canUndo(manual))
        val otherPlan = plan.copy(id = "lain")
        assertEquals(otherPlan,mark.apply(otherPlan))
        assertEquals(1,packing(updated,gear.filterNot { it.kind == "Peluit" }).packed)
    }

    @Test fun sortingAndSearchAreViewsOnly() {
        val original = packing(plan,gear)
        val names = original.rows.sortedFor(PackOrder.NAME).map { it.key.lowercase() }
        assertEquals(names.sorted(), names)
        assertEquals("Carrier", original.rows.sortedFor(PackOrder.WEIGHT).first().key)
        assertEquals("Peluit", original.rows.single { it.matches(" cOntoh ") }.key)
        assertTrue(original.rows.any { it.matches("saku luar") && it.key == "Peluit" })
        assertEquals(2, original.rows.count { it.matches("anggota lain") })
        assertEquals(original,packing(plan,gear))
    }

    @Test fun stalePlansDontHideTheUpcomingTripOrDropMultiDayPlans() {
        val old = Plan("Lalu",date = "2026-01-21")
        val current = Plan("Kini",date = "2026-01-22",days = 3)
        val future = Plan("Nanti",date = "2026-01-25")
        val lib = Library(plans = listOf(old,future,current,plan.copy(template = true)))
        assertEquals(current,lib.nextPlan("2026-01-24"))
        assertEquals(future,lib.nextPlan("2026-01-25"))
        assertNull(lib.nextPlan("2026-01-26"))
        assertEquals(old,lib.plan(old.id))
    }
}
