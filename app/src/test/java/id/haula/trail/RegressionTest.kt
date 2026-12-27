package id.haula.trail

import org.junit.Assert.*
import org.junit.Test

class RegressionTest {
    @Test fun offlineCoordinates() {
        val p = Geo(-7.62738, 111.19432)
        assertEquals(p, parseCoordinates(coords(p)))
        assertEquals(p, parseCoordinates("(-7.62738 111.19432)"))
        listOf("-91.0, 100", "91, 123", "NaN, 1", "1,2,3", "3, 200", "").forEach {
            assertNull(parseCoordinates(it))
        }
    }

    @Test fun returnKeepsTheTurnaroundAndGaps() {
        val points = listOf(
            Geo(-7.0, 110.0, start = true), Geo(-7.001, 110.0),
            Geo(-7.012, 110.0, start = true), Geo(-7.013, 110.0),
            Geo(-7.0125, 110.0)
        )
        val back = returnPath(points, 4)
        assertEquals(4, back.size)
        assertEquals(points[3].lat, back.first().lat, 0.0)
        assertEquals(2, back.stats().segments)
        assertTrue(Course(back).locate(Geo(-7.006,110.0))!!.offset > 500)
        assertEquals(222.4, back.stats().distance, 0.5)
        assertTrue(returnPath(points, 0).isEmpty())
        assertTrue(returnPath(listOf(points.first(), points[2]), 2).isEmpty())
    }

    @Test fun nearestPointIsOnTheLineNotOnlyAVertex() {
        val path = Course(listOf(Geo(-7.0,110.0), Geo(-7.0,110.01)))
        val result = path.locate(Geo(-7.001,110.004))!!
        assertEquals(-7.0,result.closestPoint.lat,0.00001)
        assertEquals(110.004,result.closestPoint.lon,0.00001)
        assertEquals(40.0,result.percent,0.1)
    }

    @Test fun automaticSelectionConvertsWaterAndRequiresRepack() {
        val g = Gear("Galon","Air",weight=1000.0,stock=5.0,unit="liter",consumable=true)
        val selected = Choice(quantity = 3.0, unit = "liter")
        val plan = Plan("Prau", choices = mapOf("Air" to selected))
        val original = packing(plan,listOf(g)).rows.first { it.key == "Air" }
        val packed = selected.copy(packed=true,packedState=original.fingerprint())
        val updated = plan.copy(choices=mapOf("Air" to packed))
        val bag = packing(updated, listOf(g))
        assertEquals(3000.0,bag.packedWeight,0.0)
        assertFalse(bag.outstanding("Prau").contains("Galon"))
        val changed = g.copy(unit="ml",weight=1.0,stock=5000.0)
        val converted = packing(updated,listOf(changed)).rows.first { it.key == "Air" }
        assertEquals(3000.0,converted.choice.quantity,0.0)
        assertEquals(3000.0,converted.grams,0.0)
        assertFalse(converted.packed)
        assertTrue(converted.ready)
        val history = Hike("Prau", packed = listOf(bag.rows.first { it.key == "Air" }.snapshot()!!),
            consumed = mapOf(g.id to 2.5))
        assertEquals(2500.0,history.stockDebit(changed)!!,0.0)
        assertNull(history.stockDebit(changed.copy(stock=2000.0)))
        assertNull(history.stockDebit(changed.copy(unit="porsi")))
        assertNull(history.copy(consumed=mapOf(g.id to 4.0)).stockDebit(changed))
    }

    @Test fun disconnectedPointsCannotBecomeAPath() {
        val broken = """<gpx><trk><trkseg><trkpt lat="0" lon="0"/></trkseg>
            <trkseg><trkpt lat="1" lon="1"/></trkseg></trk></gpx>"""
        assertTrue(runCatching { Gpx.read(broken.byteInputStream()) }.isFailure)
        val withPin = broken.replace("<gpx>", """<gpx><wpt lat="0" lon="0"/>""")
        assertTrue(Gpx.read(withPin.byteInputStream()).points.isEmpty())
        val same = """<gpx><trk><trkseg><trkpt lat="1" lon="1"/><trkpt lat="1" lon="1"/></trkseg></trk></gpx>"""
        assertTrue(runCatching { Gpx.read(same.byteInputStream()) }.isFailure)
    }
}
