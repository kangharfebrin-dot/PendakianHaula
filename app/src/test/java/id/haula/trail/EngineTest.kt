package id.haula.trail

import java.io.ByteArrayOutputStream
import org.junit.Assert.*
import org.junit.Test

class EngineTest {
    private fun read(text: String) = Gpx.read(text.byteInputStream())

    private val a = Geo(-7.0, 110.0, 900.0, 10000, true)
    private val b = Geo(-7.001, 110.0, 950.0, 101000)
    private val c = Geo(-7.01, 110.0, 600.0, 110000, true)
    private val d = Geo(-7.011, 110.0, 580.0, 190000)
    private val pts = listOf(a, b, c, d)

    @Test
    fun respectsSegmentBreaks() {
        val s = pts.stats()
        assertEquals(222.4, s.distance, .2)
        assertEquals(50.0, s.up, 0.1)
        assertEquals(20.0, s.down, 0.1)
        assertEquals(2, s.segments)
        assertEquals(171000L, s.duration)
        assertEquals(222.4, reversePath(pts).stats().distance, .2)
        assertEquals(20.0, reversePath(pts).stats().up, .1)
        assertTrue(Course(pts).locate(Geo(-7.005, 110.0))!!.offset > 400)
        assertEquals(25.0, Course(pts).locate(Geo(-7.0005, 110.0))!!.percent, .01)
    }

    @Test
    fun rejectsJumpsAndStaleFixes() {
        assertNull(filterFix(a, b, 5.0, 6))
        assertNotNull(filterFix(a, b.copy(time = 13000), 5.0, 6))
        assertNotNull(filterFix(a, b, 100.0, 6))
        assertNotNull(filterFix(a, b.copy(time = 9000), 5.0, 6))
        assertNotNull(filterFix(a, a.copy(start = false, time = 12000), 5.0, 6))
    }

    @Test
    fun stationaryGpsDoesNotResumeRecordingAfterTwoMinutes() {
        val still = a.copy(start = false, time = a.time + 150000L)
        assertEquals("Diam", filterFix(a, still, 5.0, 6))
        assertNull(filterFix(a, still.copy(start = true), 5.0, 6))
    }

    @Test
    fun handlesNamespacesWaypointAndMissingAltitude() {
        val t =
            Gpx.read(
                """<g:gpx xmlns:g="urn:test"><g:wpt lat="1" lon="3"><g:name>Pos 1</g:name></g:wpt>
            <g:rte><g:name>Jalur A</g:name><g:rtept lat="1" lon="2"/><g:rtept lat="2" lon="3"><g:ele>88</g:ele></g:rtept></g:rte></g:gpx>"""
                    .byteInputStream()
            ) {
                75.0
            }
        assertEquals("Jalur A", t.name)
        assertEquals("Pos 1", t.pins.first().name)
        assertEquals(75.0, t.points.first().ele!!, 0.0)
        assertTrue(t.points.first().estimated)
        assertFalse(t.points.last().estimated)
    }

    @Test
    fun gpxRoundTrip() {
        val bytes = ByteArrayOutputStream()
        val trail = Trail("Gede & <Jalur>", pts, listOf(Pin("Air & pos", c, note = "a < b")))
        Gpx.write(trail, bytes)
        val t = read(bytes.toString("UTF-8"))
        assertEquals(trail.name, t.name)
        assertEquals(pts, t.points)
        assertEquals("a < b", t.pins.first().note)
    }

    @Test
    fun terrainOnlyFillsMissingGpxHeightsAndNeverResamplesTheTrack() {
        val data = """<gpx><trk><trkseg>
            <trkpt lat="-7.45401234" lon="110.44005678"><ele>2720.125</ele></trkpt>
            <trkpt lat="-7.45401235" lon="110.44005679"/>
            </trkseg><trkseg>
            <trkpt lat="-7.45409999" lon="110.44007891"><ele>0</ele></trkpt>
            <trkpt lat="-7.45408765" lon="110.44006543"><ele>15.5</ele></trkpt>
            </trkseg></trk></gpx>"""
        var requests = 0
        val points = Gpx.read(data.byteInputStream()) { requests++; 2710.0 }.points
        assertEquals(1, requests)
        assertEquals(listOf(
            Geo(-7.45401234, 110.44005678, 2720.125, start = true),
            Geo(-7.45401235, 110.44005679, 2710.0, estimated = true),
            Geo(-7.45409999, 110.44007891, 0.0, start = true),
            Geo(-7.45408765, 110.44006543, 15.5)
        ), points)
    }

    @Test
    fun mixedGpxUsesTrackWithItsOwnName() {
        val data = read("""<gpx><rte><name>Jalur satu</name><rtept lat="-7" lon="111"><name>Pos A</name></rtept></rte>
            <trk><name>Jalur dua</name><trkseg><trkpt lat="-6" lon="111"/><trkpt lat="-6.12" lon="111"/></trkseg></trk></gpx>""")
        assertEquals("Jalur dua", data.name)
        assertTrue(data.pins.isEmpty())
        assertEquals(2, data.points.size)
    }

    @Test
    fun alternateSummitNamesMatch() {
        val p = Peak("Gunung Ciremai", "Jawa Barat", a, "Apuy", "Gunung Cereme (Ceremai)")
        for (name in listOf("Ciremai", "Ceremai", "Cereme")) {
            assertTrue(p.matches(name))
            assertEquals("Ciremai", Plan("Gunung $name").reference()?.label)
        }
        assertTrue(p.matches("apuy"))
    }

    @Test
    fun invalidGpx() {
        for (s in
            listOf(
                "<gpx/>",
                "<notgpx/>",
                "<gpx><wpt lat='NaN' lon='180'/></gpx>",
                "<gpx><wpt lat='0' lon='210'/></gpx>",
                "<!DOCTYPE gpx [<!ENTITY t 'wow'>]><gpx><wpt lat='1' lon='2'><name>&t;</name></wpt></gpx>",
            )) {
            assertTrue(s, runCatching { read(s) }.isFailure)
        }
    }

    @Test
    fun availableIsNotPacked() {
        val broken = Gear("Mati", "Lampu kepala", battery = 0)
        val good = Gear("Aktif", "Lampu kepala", weight = 120.0)
        val plan = Plan("Uji")
        val r = packing(plan, listOf(broken, good)).rows.first { it.key == good.kind }
        assertEquals(good, r.item)
        assertTrue(r.ready)
        assertFalse(r.packed)
        val p =
            plan.copy(
                choices =
                    mapOf(good.kind to r.choice.copy(packed = true, packedState = r.fingerprint()))
            )
        assertEquals(1, packing(p, listOf(good)).packed)
        assertEquals(0, packing(p, listOf(good.copy(condition = "Rusak"))).packed)
        assertEquals(0, packing(p, listOf(good.copy(id = uid()))).packed)
    }

    @Test
    fun choosesBackpackAndCountsAssignedGear() {
        val gear =
            listOf(
                Gear("A", "Carrier", capacity = 8.0, weight = 900.0),
                Gear("B", "Carrier", capacity = 45.0, weight = 1250.0),
                Gear("Tenda", "Tenda", volume = 12.0, weight = 1700.0),
            )
        val p = Plan("Camp", camp = true)
        val pack = packing(p, gear)
        assertEquals(45.0, pack.capacity, 0.0)
        assertEquals(2950.0, pack.weight, 0.0)
        val share =
            packing(
                p.copy(choices = mapOf("Tenda" to Choice(owner = "Budi", confirmed = true))),
                gear,
            )
        assertEquals(900.0, share.weight, 0.0)
        assertEquals(1, share.packed)
    }

    @Test
    fun localOverridesAndSafety() {
        val p =
            Plan(
                "Bersama teman",
                manager = "Ciremai",
                localRule = LocalRule(items = listOf("Pengukur suhu")),
            )
        val water = Gear("Air", "Air", stock = 5000.0, unit = "ml", consumable = true)
        val broken = Gear("Termometer", "Pengukur suhu", condition = "Dirawat")
        val k = packing(p, listOf(water, broken))
        assertEquals(5000.0, k.rows.first { it.key == "Air" }.choice.quantity, 0.0)
        assertFalse(k.rows.first { it.key == "Pengukur suhu" }.ready)
        assertTrue(k.rows.any { it.key == "Jas hujan" })
        assertTrue(k.rows.any { it.key == "P3K" })
        assertEquals(k.rows.size, k.rows.distinctBy { it.key }.size)
    }

    @Test
    fun conditionsAndDuration() {
        val p = Plan("Uji", camp = true, rain = true, days = 3)
        val rows = packing(p, emptyList(), Stats(up = 900.0, high = 3000.0)).rows
        for (k in
            listOf(
                "Kupluk",
                "Tenda",
                "Jas hujan",
                "Rain cover",
                "Powerbank",
                "Trekking pole",
                "Filter air",
            )) assertTrue(k, rows.any { it.key == k })
        assertEquals(0, rows.count { it.ready })
    }

    @Test
    fun inferredCategoriesAndTemplateReset() {
        assertEquals("Lampu kepala", inferKind("Headlamp ABC"))
        assertEquals("Kantong tidur", inferKind("Sleeping bag X"))
        val item = Choice(packed = true, gear = "item", confirmed = true)
        val p =
            Plan(
                "Test",
                choices = mapOf("Tenda" to item),
                prep = setOf("Reminder"),
                costs = listOf(Cost("Test", 40000, "Tiket", true)),
                people = 2,
            )
        assertEquals(20000L, p.totalCost)
        val copy = p.duplicate(true)
        assertFalse(copy.choices["Tenda"]!!.packed)
        assertTrue(copy.costs.isEmpty())
        assertFalse(copy.choices["Tenda"]!!.confirmed)
        assertNotEquals(copy.id, p.id)
    }

    @Test
    fun stockAndExpiry() {
        val p = Plan("Ciremai")
        val water =
            Gear(
                "Air galon",
                "Air",
                stock = 4.0,
                unit = "liter",
                weight = 1000.0,
                consumable = true,
            )
        fun status(g: Gear) = packing(p, listOf(g)).rows.first { it.key == "Air" }
        assertFalse(status(water).ready)
        assertEquals(5.0, status(water).choice.quantity, .01)
        assertTrue(status(water.copy(stock = 6.0)).ready)
        assertFalse(status(water.copy(stock = 6.0, expires = "2020-05-10")).ready)
    }

    @Test
    fun mslGeoidBarometerAndStepFusion() {
        // WGS84 ellipsoid to MDPL (MSL) across Indonesian archipelago
        assertEquals(3676.0, wgs84ToMsl(3708.0, -8.1, 112.9), 2.5)
        assertEquals(4884.0, wgs84ToMsl(4958.0, -4.08, 137.18), 2.5)
        assertEquals(2.0, wgs84ToMsl(-25.0, 5.5, 95.3), 2.5)

        // Barometer smooths +/-25 m GPS vertical noise while tracking true climb
        val baro = BarometerAltimeter()
        baro.onPressure(795.0, 1_000L)
        val (initEle, active0) = baro.fuse(2000.0, highConfidence = true, elapsedMs = 1_000L)
        assertTrue(active0)
        assertEquals(2000.0, initEle!!, 0.2)
        baro.onPressure(795.0, 7_000L)
        val (noisyGpsEle, active1) = baro.fuse(2025.0, highConfidence = false, elapsedMs = 7_000L)
        assertTrue(active1)
        assertTrue(noisyGpsEle!! in 1999.5..2001.0)
        repeat(8) { i -> baro.onPressure(790.0, 10_000L + i * 1_000L) }
        val (climbedEle, active2) = baro.fuse(2030.0, highConfidence = false, elapsedMs = 18_000L)
        assertTrue(active2)
        assertTrue(climbedEle!! in 2042.0..2060.0)

        // Step sensor blocks stationary multipath drift and captures slow uphill switchbacks
        val steps = StepMotionTracker()
        steps.onStepDetected(1, 1_000L)
        assertEquals(StepState.STILL, steps.consumeState(20_000L, speedMps = 0.1))
        val origin = Geo(-7.5, 110.5, 2000.0, 10_000L, start = true)
        val drift15m = Geo(-7.500135, 110.5, 2000.0, 20_000L)
        assertEquals("Diam", filterFix(origin, drift15m, 18.0, 6, StepState.STILL))

        steps.onStepDetected(4, 24_000L)
        assertTrue(steps.isRecentlyStepping(25_000L))
        assertEquals(StepState.STEPPING, steps.consumeState(25_000L, speedMps = 0.8))
        val step4m = Geo(-7.500036, 110.5, 2001.0, 25_000L)
        assertEquals("Diam", filterFix(origin, step4m, 9.0, 6, StepState.UNKNOWN))
        assertNull(filterFix(origin, step4m, 9.0, 6, StepState.STEPPING))
    }
}
