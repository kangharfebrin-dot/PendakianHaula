package id.haula.trail

import android.graphics.BitmapFactory
import android.util.Log
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

/** Exercise every destination with QA-only data on a private display. */
@RunWith(AndroidJUnit4::class)
class OfflineFlowTest {
    @get:Rule val ui = createEmptyComposeRule()
    private val test = InstrumentationRegistry.getInstrumentation()
    private lateinit var panel: PrivatePanel
    private val vm get() = panel.vm
    private val db get() = panel.ctx.store

    @Before fun show() {
        test.runOnMainSync {
            panel = PrivatePanel(test.targetContext.applicationContext as HaulaApp)
            panel.show()
        }
        ui.waitUntil(20000) { db.ready.value && db.peaks.value.isNotEmpty() }
        ui.waitForIdle()
    }

    @After fun close() {
        test.runOnMainSync { if (::panel.isInitialized) panel.close() }
    }

    private fun text(s: String) = ui.onNodeWithText(s)
    private fun await(s: String) {
        ui.waitUntil(12000) { ui.onAllNodesWithText(s).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun open(s: Screen, id: String = "", extra: String = "") {
        ui.runOnIdle { vm.root(Screen.HOME); if (s != Screen.HOME) vm.push(s, id, extra) }
        ui.waitForIdle()
        ui.mainClock.advanceTimeBy(450L)
        ui.waitForIdle()
        assertEquals(s, vm.dest.page)
        ui.onRoot().assertIsDisplayed()
        assertNull(db.error.value)
        Log.i("HaulaQA", "screen=" + s.name)
    }

    @Test fun allDestinationsAndRealExportWriters() {
        val peak = db.peaks.value.first { it.name.contains("Lawu", true) }
        val base = now() - 120000L
        val points = List(18) { i ->
            Geo(-7.62738-i*.00016,111.19432+i*.00005, 3100.0+i, base+i*4000, i == 0 || i == 9)
        }
        val trail = Trail("Jalur QA", points, listOf(Pin("Pos satu", points[4])))
        val pack = Gear("Carrier QA","Carrier",weight=820.0, capacity=42.0)
        val gear = Gear("Peluit QA","Peluit",weight=22.0,volume=.05)
        val plan = Plan("Gunung QA", trail=trail.id, peakKey=peak.key)
        val hike = Hike("Jalur QA", plan=plan.id, trail=trail.id, started=base, end=base+80000,
            activeTime=80000, peakKey=peak.key, reached=true, journal="Catatan uji")
        val pin = Pin("Titik QA",points[5],hike=hike.id)
        ui.runOnIdle {
            db.save(trail)
            db.save(pack)
            db.save(gear)
            db.save(plan)
            db.save(hike)
            db.save(pin)
            for (p in points) db.updateHike(hike.id, Sample(hike=hike.id,lat=p.lat,lon=p.lon,
                altitude=p.ele,time=p.time,accuracy=5.0,start=p.start)) { it }
            vm.draft = Sketch(points)
            vm.makeFile = { /* capture the writer in memory instead of opening a system picker */ }
        }
        runBlocking { db.flush() }
        assertEquals(points, runBlocking { db.path(hike.id) })
        val visited = mutableSetOf<Screen>()
        for (s in Screen.entries) {
            val id = when (s) {
                Screen.GEAR_ITEM, Screen.GEAR_FORM -> gear.id
                Screen.LOADOUT, Screen.PLAN, Screen.EDIT_PLAN, Screen.PACK, Screen.KIT,
                Screen.COSTS, Screen.FOOD, Screen.PREP -> plan.id
                Screen.REPORT, Screen.JOURNAL, Screen.REPLAY -> hike.id
                Screen.PEAK -> peak.key
                Screen.ROUTE, Screen.TERRAIN -> trail.id
                Screen.PIN -> pin.id
                else -> ""
            }
            val extra = when (s) {
                Screen.KIT -> "Lampu kepala"
                Screen.TERRAIN -> trail.name
                else -> ""
            }
            open(s,id,extra)
            when (s) {
                Screen.SAFETY -> {
                    await("Cari posisi sekarang")
                    text("Kedipkan SOS").performScrollTo().assertIsDisplayed()
                }
                Screen.LOADOUT -> { await(pack.name); await("Salin daftar") }
                Screen.REPORT -> {
                    await("Putar ulang jejak")
                    fun export(label: String): ByteArray {
                        ui.runOnIdle { vm.exportWriter = null }
                        text(label).performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
                        ui.waitUntil(6000) { vm.exportWriter != null }
                        val out = ByteArrayOutputStream()
                        requireNotNull(vm.exportWriter)(out)
                        assertTrue(out.size() > 100)
                        return out.toByteArray()
                    }
                    val track = Gpx.read(export("Simpan GPX").inputStream())
                    assertEquals(points,track.points)
                    assertEquals(pin.name,track.pins.single().name)
                    val png = export("Simpan kartu perjalanan PNG")
                    val image = requireNotNull(BitmapFactory.decodeByteArray(png,0,png.size))
                    assertTrue(image.width > 500 && image.height > 500)
                    image.recycle()
                    val csv = export("Ekspor data GPS mentah CSV").decodeToString()
                    assertEquals(19,csv.lineSequence().count { it.isNotBlank() })
                    assertTrue(csv.startsWith("UTC,Latitude,Longitude"))
                }
                else -> Unit
            }
            visited.add(s)
        }
        assertEquals(Screen.entries.toSet(), visited)
        Log.i("HaulaQA","Checked destinations=${visited.size} GPX/PNG/CSV exports=3")
    }

    @Test fun layersHeadingTouchLockAndOfflineReminders() {
        fun button(label: String) {
            ui.waitUntil(8000) { ui.onAllNodesWithContentDescription(label).fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithContentDescription(label).performSemanticsAction(SemanticsActions.OnClick)
            ui.waitForIdle()
        }
        ui.runOnIdle { vm.root(Screen.MAP) }
        button("Layar penuh")
        text("Rekam").assertDoesNotExist()
        button("Ikuti arah HP")
        button("Utara di atas")
        button("Keluar layar penuh")
        await("Rekam")
        for (turn in 1..2) {
            button("Lapisan peta")
            for (s in listOf("Garis kontur","Lokasi pendakian","Kemiringan GPX","Peta malam","Selesai")) {
                await(s)
                text(s).performSemanticsAction(SemanticsActions.OnClick)
                ui.waitForIdle()
            }
            assertEquals(turn == 1, db.data.profile.nightMap)
            assertEquals(turn == 1, db.data.profile.gradient)
        }
        open(Screen.ALERTS)
        val voice = ui.onAllNodes(isToggleable())[1]
        voice.performScrollTo().assertIsOff().performSemanticsAction(SemanticsActions.OnClick)
        ui.waitForIdle()
        assertTrue(db.data.profile.voice)
        voice.performSemanticsAction(SemanticsActions.OnClick)
        ui.waitForIdle()
        assertFalse(db.data.profile.voice)
        try {
            ui.runOnIdle {
                db.save(Hike("Kunci uji"))
                db.recording.value = true
                vm.root(Screen.TRACK)
            }
            button("Kunci layar sentuh")
            await("Layar terkunci • Tahan 1 detik untuk buka")
            text("Beranda").assertDoesNotExist()
            ui.onNodeWithContentDescription("Buka kunci layar").performSemanticsAction(SemanticsActions.OnLongClick)
            await("Beranda")
        } finally {
            test.runOnMainSync {
                panel.ctx.finishSession()
                vm.root(Screen.HOME)
            }
            runBlocking { db.flush() }
        }
    }
}
