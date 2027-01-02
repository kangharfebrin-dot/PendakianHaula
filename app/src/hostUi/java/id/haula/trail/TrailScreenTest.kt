package id.haula.trail

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.lifecycle.ViewModelProvider
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Standalone host UI with synthetic app data and no device or network. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w390dp-h820dp-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TrailScreenTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private fun text(value: String) = ui.onNodeWithText(value)
    private fun icon(value: String) = ui.onNodeWithContentDescription(value)
    private fun press(node: SemanticsNodeInteraction) {
        node.assertIsDisplayed().assertIsEnabled().performSemanticsAction(SemanticsActions.OnClick)
        ui.waitForIdle()
    }

    private fun start(): Hub {
        val vm = ui.runOnIdle { ViewModelProvider(ui.activity)[Hub::class.java] }
        ui.waitUntil(20000) { vm.db.ready.value }
        // Clear only this runner’s synthetic data, not a connected device.
        runBlocking { vm.db.replace(Library(profile = Profile(showPlaces = true)), emptyList()) }
        ui.waitForIdle()
        return vm
    }

    // Mapsforge fills an RGB_565 buffer. A nominal #e8eadf pixel can be
    // quantized to #e7ebde. A scale ruler and playhead can otherwise make
    // the initial empty buffer look varied enough to pass the colour test.
    private fun placeholder(c: Int) = ((c ushr 16) and 255) in 225..239 &&
        ((c ushr 8) and 255) in 230..238 && (c and 255) in 216..230

    private fun screen(name: String) {
        val dir = System.getProperty("haula.screens")?.let(::File) ?: return
        ui.waitForIdle()
        ui.runOnIdle {
            val view = if (name in setOf("medan-titik","tur-kendali","tur-ulangi","dasbor-urutan"))
                requireNotNull(org.robolectric.shadows.ShadowDialog.getLatestDialog().window).decorView
                else ui.activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            if (name == "explorer-land" || name == "peta-putar" || name == "play-profil" || name == "replay") {
                val map = requireNotNull(findMap(view))
                val at = IntArray(2)
                map.getLocationInWindow(at)
                val cx = at[0] + map.width/2
                val cy = at[1] + map.height/2
                var blank = 0
                for (x in cx-60 until cx+60) for (y in cy-55 until cy+55) {
                    if (placeholder(bitmap.getPixel(x,y))) blank++
                }
                println("Basemap $name blank centre pixels $blank of 13200")
                assertTrue("Empty basemap shown on $name", blank < 9000)
            }
            if (name == "play-penuh" || name == "replay") {
                val map = requireNotNull(findMap(view))
                val at = IntArray(2)
                map.getLocationInWindow(at)
                val x = at[0]+(map.width-map.viewportWidth)/2
                val y = at[1]+(map.height-map.viewportHeight)/2
                val w = map.viewportWidth
                val h = map.viewportHeight
                // A complete centre alone misses a placeholder band after a pan.
                val rows = (y+90 until y+h-80)
                val cols = (x+95 until x+w-95)
                for (i in listOf(x+6,x+w-7)) {
                    val blank = rows.count { placeholder(bitmap.getPixel(i,it)) }
                    println("Edge $name x=$i blank $blank of ${rows.count()}")
                    assertTrue("Blank vertical strip in $name",blank < rows.count()*.80)
                }
                val blank = cols.count { placeholder(bitmap.getPixel(it,y+h-7)) }
                assertTrue("Blank lower edge in $name",blank < cols.count()*.80)
            }
            dir.mkdirs()
            File(dir, "$name.png").outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,it)) }
            bitmap.recycle()
        }
    }

    private fun waitForMap(night: Boolean? = false, requireTrail:Boolean=false, requireDetail:Boolean=false): Int {
        val map = ui.runOnIdle { requireNotNull(findMap(ui.activity.window.decorView)) }
        assertNull(map.failure)
        val frame = Bitmap.createBitmap(map.width, map.height, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(map.width * map.height)
        val surface = Canvas(frame)
        var lastFrame = 0
        var stable = 0
        val pathColor = if (night == true) 0xffffbb83.toInt() else 0xff8b321f.toInt()
        // RGB_565 backing buffers quantize red/blue by up to 7 and green by up to 3.
        fun hiking(c:Int)=kotlin.math.abs((c shr 16 and 255) - (pathColor shr 16 and 255)) <= 7 &&
            kotlin.math.abs((c shr 8 and 255) - (pathColor shr 8 and 255)) <= 3 &&
            kotlin.math.abs((c and 255) - (pathColor and 255)) <= 7
        ui.waitUntil(15000) {
            ui.runOnUiThread { map.draw(surface) }
            frame.getPixels(pixels, 0, frame.width, 0, 0, frame.width, frame.height)
            val next = pixels.contentHashCode()
            stable = if (next == lastFrame) stable + 1 else 0
            lastFrame = next
            val dark = pixels.count { (it shr 8 and 255) < 120 } > pixels.size / 2
            (night==null || night == dark) && stable >= 15 && pixels.count { !placeholder(it) } > pixels.size / 3 &&
                pixels.asSequence().distinct().take(121).count() > 120 &&
                (!requireDetail || map.detailReady) &&
                (!requireTrail || (map.detailReady &&
                    pixels.count(::hiking)>=20))
        }
        val ink = pixels.count(::hiking)
        println("Rendered tile colors: highlighted path pixels = $ink")
        frame.recycle()
        // A direct draw consumes a completed Mapsforge frame. Give the host window its own draw pass.
        ui.runOnUiThread { map.invalidate() }
        ui.mainClock.advanceTimeByFrame()
        ui.waitForIdle()
        return ink
    }

    private fun findMap(v: View): HaulaMap? {
        if (v is HaulaMap) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) {
            findMap(v.getChildAt(i))?.let { return it }
        }
        return null
    }

    @Test
    @Config(sdk = [34], qualifiers = "w740dp-h360dp-land-mdpi")
    fun landscapeKeepsMapAndRulerActionsReachable() {
        val vm = start()
        ui.runOnIdle {
            vm.mapCenter = Geo(-7.454,110.44)
            vm.mapZoom = 14
            vm.root(Screen.MAP)
        }
        ui.waitForIdle()
        waitForMap()
        screen("landscape")
        press(icon("Alat peta"))
        press(text("Perbesar").performScrollTo())
        press(icon("Ukur jarak"))
        press(text("Tambah titik").performScrollTo())
        waitForMap()
        screen("landscape-measure")
        press(icon("Kembali"))
        press(text("Keluar"))
        icon("Lokasi saya").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h600dp-port-mdpi")
    fun narrowScreenUsesReadableActionsAndSupportsGoingBack() {
        val vm = start()
        ui.runOnIdle {
            vm.mapCenter = Geo(-7.454,110.44)
            vm.mapZoom = 14
            vm.root(Screen.MAP)
        }
        ui.waitForIdle()
        waitForMap()
        screen("narrow")
        press(icon("Ukur jarak"))
        press(text("Tambah titik"))
        waitForMap()
        screen("narrow-measure")
        press(icon("Batalkan titik terakhir"))
        press(icon("Kembali"))
        press(text("Keluar"))
        icon("Lokasi saya").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h520dp-port-mdpi")
    fun routeMapSeparatesZoomFromLocationTools() {
        val vm = start()
        val center = Geo(-7.454,110.44)
        val route = Trail("GPX layar pendek", listOf(center.copy(start = true), Geo(-7.449,110.446)))
        ui.runOnIdle {
            vm.db.save(route)
            vm.push(Screen.MAP, route.id, at = center)
        }
        ui.waitForIdle()
        fun checkControls() {
            val names = listOf("Perbesar","Perkecil","Seluruh jalur","Medan 3D","Tandai pusat peta","Lokasi saya")
            val areas = names.map { icon(it).assertIsDisplayed().fetchSemanticsNode().boundsInRoot }
            for (i in 1 until areas.size) {
                assertTrue("Controls overlap: ${names[i-1]} and ${names[i]} ($areas)",
                    areas[i].top >= areas[i-1].bottom && areas[i].center.y - areas[i-1].center.y >= 48f)
            }
        }
        waitForMap()
        checkControls()
        screen("short-route")
        press(icon("Layar penuh"))
        checkControls()
        press(icon("Keluar layar penuh"))
        checkControls()
    }

    private fun mapCenterInWindow(): androidx.compose.ui.geometry.Offset = ui.runOnIdle {
        val map = requireNotNull(findMap(ui.activity.window.decorView))
        val bounds = IntArray(2)
        map.getLocationInWindow(bounds)
        androidx.compose.ui.geometry.Offset(bounds[0] + map.width / 2f, bounds[1] + map.height / 2f)
    }

    private fun dragMap(dx: Float, dy: Float, release: Boolean = false) {
        val a = mapCenterInWindow()
        ui.onRoot().performTouchInput {
            down(a)
            for (i in 1..10) moveTo(a + androidx.compose.ui.geometry.Offset(dx*i/10f,dy*i/10f), 24)
            if (release) {
                up()
                // Stop a possible fling with a fresh finger before the paused test looper runs.
                down(a)
            }
            cancel()
        }
        ui.waitForIdle()
    }

    @Test fun dragInRoutePreviewMovesMapAndLeavesPageAtRest() {
        val vm = start()
        val route = Trail("Geser bebas", listOf(
            Geo(-7.456, 110.435, 2700.0, start = true), Geo(-7.451, 110.443, 3060.0)
        ))
        ui.runOnIdle { vm.db.save(route); vm.push(Screen.ROUTE, route.id) }
        ui.waitForIdle()
        waitForMap()
        val map = ui.runOnIdle { requireNotNull(findMap(ui.activity.window.decorView)) }
        val p = map.centerPoint
        val before = mapCenterInWindow()
        dragMap(0f,-82f)
        val after = mapCenterInWindow()
        println("Vertical drag from $before to $after • map delta ${distance(p,map.centerPoint)}")
        assertEquals("Preview must keep the drag",before.y,after.y,1f)
        assertTrue("Map did not pan vertically",map.centerPoint.lat < p.lat - .00001)
        val q = map.centerPoint
        dragMap(-80f,0f,release = true)
        assertTrue("Map did not pan horizontally",map.centerPoint.lon > q.lon + .00001)
        text("Lokasi dekat jalur").performScrollTo().assertIsDisplayed()
        assertTrue(mapCenterInWindow().y < before.y)
    }

    private fun hillTrail(): Trail =
        checkNotNull(javaClass.getResourceAsStream("/Simulasi-Penjelajah.gpx")).use { Gpx.read(it) }

    private fun awaitLabel(label: String) {
        ui.waitUntil(20000) { ui.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
        ui.waitForIdle()
    }

    @Test fun compareThreeRoutesByProgressAndZoomTheSameWindow() {
        val vm=start()
        val t=hillTrail()
        val b=t.copy(id="g2",name="Rute selatan",points=t.points.take(100))
        val c=t.copy(id="g3",name="Rute barat",points=t.points.takeLast(110))
        ui.runOnIdle { vm.db.save(t);vm.db.save(b);vm.db.save(c);vm.push(Screen.ROUTE,t.id) }
        awaitLabel("Jelajahi jalur")
        press(text("Pilih pembanding").performScrollTo())
        press(text("Rute selatan"))
        press(text("Tanpa jalur ketiga").performScrollTo())
        press(text("Rute barat"))
        awaitLabel("Bandingkan ruas")
        // Bring the vertical page to the chart before targeting its horizontal tabs.
        text("Bandingkan ruas").performScrollTo()
        ui.waitForIdle()
        repeat(3) { trial ->
            if (trial > 0) {
                press(ui.onNode(hasText("Jarak") and hasClickAction()))
                text("Bandingkan ruas").assertExists()
                ui.onNodeWithText("Persentase sama",substring=true).assertDoesNotExist()
            }
            press(text("Progres"))
            text("Bandingkan ruas").assertExists()
            ui.onNodeWithText("Persentase sama",substring=true).assertExists()
        }
        press(text("Bandingkan ruas").performScrollTo())
        ui.onNodeWithText("Persentase sama",substring=true).assertExists()
        icon("Sembunyikan Rute barat").performScrollTo()
        ui.waitForIdle()
        screen("banding-ruas")
        press(icon("Sembunyikan Rute barat"))
        icon("Tampilkan Rute barat").assertExists()
        assertEquals(t,vm.db.data.trail(t.id))
        assertEquals(c,vm.db.data.trail(c.id))
    }

    @Test fun summaryIntervalIsExplicitAndCanBeDisabled() {
        val vm=start()
        ui.runOnIdle { vm.push(Screen.ALERTS) }
        awaitLabel("Ringkasan otomatis")
        text("Ringkasan otomatis").performScrollTo()
        press(text("Waktu aktif"))
        ui.waitUntil(5000) { vm.db.data.profile.reportMinutes==15 }
        text("Getar singkat").performScrollTo()
        press(text("30 mnt"))
        ui.waitUntil(5000) { vm.db.data.profile.reportMinutes==30 }
        screen("ringkasan-otomatis")
        text("Ringkasan otomatis").performScrollTo()
        press(text("Mati"))
        ui.waitUntil(5000) { vm.db.data.profile.reportMinutes==0 }
        assertEquals(0,vm.db.data.profile.reportMeters)
    }

    @Test fun nightOverviewCoalescesTouchesWithoutLosingTheCamera() {
        val vm = start()
        val trail = hillTrail()
        ui.runOnIdle {
            vm.db.editProfile { it.copy(theme=3, gradient=true) }
            vm.db.save(trail)
            vm.push(Screen.ROUTE,trail.id)
        }
        awaitLabel("Jelajahi jalur")
        waitForMap(night=true)
        screen("overview-malam")
        val map = ui.runOnIdle { requireNotNull(findMap(ui.activity.window.decorView)) }
        ui.runOnIdle {
            val start = map.plane
            val before = map.model.mapViewPosition.center
            repeat(80) { map.applyPlane(map.plane.pan(1.0,-.5),touch=true) }
            assertEquals(before,map.model.mapViewPosition.center)
            assertTrue(distance(start.pan(80.0,-40.0).center,map.centerPoint) < .02)
        }
        advanceAndroid(200)
        ui.runOnIdle {
            assertTrue(distance(map.model.mapViewPosition.center.geo(),map.centerPoint) < .02)
        }
        assertEquals(trail,vm.db.data.trail(trail.id))
    }

    @Test fun overviewAndExplorerAreLinkedAndKeepTheFreeCamera() {
        val vm = start()
        val trail = hillTrail()
        ui.runOnIdle { vm.db.save(trail); vm.push(Screen.ROUTE, trail.id) }
        awaitLabel("Jelajahi jalur")
        waitForMap()
        screen("overview")
        val chart = icon("Profil elevasi jalur")
        chart.performTouchInput { swipe(centerLeft + androidx.compose.ui.geometry.Offset(4f,0f),center,400L) }
        ui.waitForIdle()
        val route = RouteIndex(trail.points)
        val marker = ui.runOnIdle { findMap(ui.activity.window.decorView)!!.centerPoint }
        assertTrue(distance(marker,route.at(route.distance*.5).at) < 120)
        dragMap(-56f,31f)
        val camera = ui.runOnIdle { findMap(ui.activity.window.decorView)!!.centerPoint }
        assertTrue(distance(camera,marker) > 20.0)
        press(text("Jelajahi jalur").performScrollTo())
        awaitLabel("Profil")
        waitForMap()
        screen("explorer")
        press(icon("Titik tertinggi"))
        val map = ui.runOnIdle { findMap(ui.activity.window.decorView)!! }
        assertTrue(distance(map.centerPoint,trail.points[route.highest]) < 1.0)
        val beforeSize = map.frameBuffer.dimension
        press(icon("Layar penuh"))
        icon("Keluar layar penuh").assertIsDisplayed()
        assertEquals(beforeSize,map.frameBuffer.dimension)
        assertEquals(map.height,map.viewportHeight)
        text("Profil").assertDoesNotExist()
        dragMap(59f,35f)
        val free = map.centerPoint
        press(icon("Keluar layar penuh"))
        assertTrue(distance(free,map.centerPoint) < .5)
        assertEquals(beforeSize,map.frameBuffer.dimension)
        assertTrue(map.viewportHeight < map.height*.6)
        waitForMap()
        press(text("Tanjakan"))
        text("Rincian lereng").assertIsDisplayed()
        press(text("Rincian lereng"))
        waitForMap()
        screen("climbs")
        press(text("Pos"))
        awaitLabel("Pos Cemara")
        press(text("Pos Cemara"))
        assertTrue(distance(map.centerPoint,trail.pins[0].at) < .5)
        press(text("Waktu"))
        waitForMap()
        screen("timing")
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Akhiri hari di ",substring=true))
        press(ui.onNodeWithText("Akhiri hari di ",substring=true))
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Tahap 2 • ",substring=true))
        screen("jadwal-harian")
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Buat draf rencana"))
        press(text("Buat draf rencana"))
        text("Rencana baru").assertIsDisplayed()
        assertEquals(trail.id,vm.dest.proposal?.trail)
        assertEquals(2,vm.dest.proposal?.days)
        assertTrue(vm.dest.proposal!!.schedule.contains("Tahap 2"))
        assertTrue(vm.dest.proposal!!.schedule.contains("Pos Cemara"))
        assertTrue(vm.db.data.plans.isEmpty())
        press(icon("Kembali"))
        awaitLabel("Waktu")
        press(icon("Kembali"))
        awaitLabel("Jelajahi jalur")
        val back = ui.runOnIdle { findMap(ui.activity.window.decorView)!! }
        assertTrue("Detail map reset on return",distance(camera,back.centerPoint) < .5)
        assertEquals(trail,vm.db.data.trail(trail.id))
    }

    @Test fun firstSaveOfACompleteSegmentIncludesOnlyItsMatchingWaypoint() {
        val vm = start()
        val trail = hillTrail()
        ui.runOnIdle { vm.db.save(trail); vm.push(Screen.EXPLORE, trail.id) }
        awaitLabel("Profil")
        press(text("Ruas"))
        press(text("Segmen"))
        press(text("S2   3,12 km – 5,14 km"))
        press(text("Simpan ruas").performScrollTo())
        text("Buat jalur baru sepanjang 2,02 km dengan 1 penanda. Jalur asal tetap utuh.").assertIsDisplayed()
        press(text("Simpan"))
        awaitLabel("Jelajahi jalur")
        val saved = vm.db.data.trail(vm.dest.id)!!
        assertNotEquals(trail.id, saved.id)
        assertEquals(trail.points.drop(112), saved.points)
        assertEquals(listOf(trail.pins.last()), saved.pins)
        assertEquals(trail, vm.db.data.trail(trail.id))
    }

    @Test fun splitCopiesOnlyTheSelectedSectionAndPreservesTheSource() {
        val vm = start()
        val trail = hillTrail()
        ui.runOnIdle { vm.db.save(trail); vm.push(Screen.EXPLORE,trail.id) }
        awaitLabel("Profil")
        press(text("Ruas"))
        press(text("500 m"))
        press(text("S1   0 km – 0,5 km"))
        waitForMap()
        screen("splits")
        press(text("Simpan ruas"))
        press(text("Simpan"))
        awaitLabel("Jelajahi jalur")
        val saved = vm.db.data.trail(vm.dest.id)!!
        assertNotEquals(trail.id,saved.id)
        assertEquals(500.0,saved.points.stats().distance,.1)
        assertEquals(trail,vm.db.data.trail(trail.id))
        assertTrue(saved.pins.isEmpty())
    }

    @Test
    @Config(sdk = [34], qualifiers = "w740dp-h360dp-land-mdpi")
    fun landscapeExplorerKeepsMapSeparateFromProfile() {
        val vm = start()
        val trail = hillTrail()
        ui.runOnIdle { vm.db.save(trail); vm.push(Screen.EXPLORE,trail.id) }
        awaitLabel("Profil")
        waitForMap()
        val map = ui.runOnIdle { findMap(ui.activity.window.decorView)!! }
        assertTrue(map.viewportWidth < ui.activity.window.decorView.width * .65)
        icon("Profil elevasi jalur").assertIsDisplayed()
        assertSame(map,ui.runOnIdle { findMap(ui.activity.window.decorView) })
        ui.runOnUiThread { map.postInvalidateOnAnimation() }
        advanceAndroid(100)
        screen("explorer-land")
        press(text("Ruas"))
        press(text("Segmen"))
        screen("segments-land")
        press(text("Profil"))
        press(icon("Awal jalur").performScrollTo())
        press(text("Awali ruas").performScrollTo())
        press(icon("Akhir jalur").performScrollTo())
        press(text("Akhiri ruas").performScrollTo())
        text("Simpan ruas").assertDoesNotExist()
        assertEquals(1,vm.db.data.trails.size)
    }

    @Test fun fieldKitWorksWithoutGpsAndKeepsManualMarkersPrivate() {
        val vm = start()
        ui.runOnIdle {
            vm.mapCenter = Geo(-7.454,110.44)
            vm.mapZoom = 14
            vm.root(Screen.MAP)
        }
        ui.waitForIdle()
        press(icon("Alat lapangan"))
        text("Alat lapangan").assertIsDisplayed()
        text("Arah").assertIsDisplayed()
        screen("compass")
        press(text("Puncak"))
        ui.waitUntil(20000) { ui.onAllNodesWithContentDescription("Arah puncak dari titik acuan").fetchSemanticsNodes().isNotEmpty() }
        screen("radar")
        press(text("Cahaya"))
        press(text("WIT"))
        text("Fajar sipil").assertIsDisplayed()
        text("Senja berakhir").assertIsDisplayed()
        screen("daylight")
        press(text("Sensor"))
        text("KLINOMETER • SUDUT LAYAR").assertIsDisplayed()
        screen("sensors")
        press(text("Arah"))
        text("Azimut • °").performScrollTo().performTextInput("90")
        text("Jarak • m").performScrollTo().performTextInput("500")
        press(text("Tandai proyeksi").performScrollTo())
        text("Tandai lokasi").assertIsDisplayed()
        val to = requireNotNull(vm.dest.at)
        assertEquals(500.0,distance(Geo(-7.454,110.44),to),.5)
        assertTrue(vm.db.data.pins.isEmpty())
        press(icon("Kembali"))
        assertEquals(Screen.FIELD,vm.dest.page)
        press(icon("Kembali"))
        assertEquals(Screen.MAP,vm.dest.page)
        assertTrue(vm.db.data.pins.isEmpty())
    }

    @Test fun freePanSurvivesNewGpsAndInspectorDoesNotInventProgress() {
        val vm = start()
        val trail = hillTrail()
        val partial = trail.points.take(9).stats()
        val hike = Hike("Uji rekaman", trail = trail.id, length = partial.distance, up = partial.up, down = partial.down,
            moving = partial.duration, activeTime = partial.duration, last = now(), started = now()-partial.duration)
        val route = RouteIndex(trail.points)
        fun position(i: Int) = Live(points = trail.points.take(i+1),fix = trail.points[i],
            status = "GPS stabil", accuracy = 4.0, acceptedAt = android.os.SystemClock.elapsedRealtime(),
            progress = route.course.locate(trail.points[i]), battery = 90)
        ui.runOnIdle {
            vm.db.save(trail)
            vm.db.save(hike)
            vm.db.recording.value = true
            vm.db.live.value = position(6)
            vm.push(Screen.TRACK)
        }
        try {
            ui.waitForIdle()
            waitForMap()
            val map = ui.runOnIdle { findMap(ui.activity.window.decorView)!! }
            assertTrue(distance(map.centerPoint,trail.points[6]) < 1)
            dragMap(-82f,44f)
            val panned = map.centerPoint
            assertTrue(distance(panned,trail.points[6]) > 10.0)
            ui.runOnIdle { vm.db.live.value = position(8) }
            ui.waitForIdle()
            assertTrue(distance(map.centerPoint,panned) < 1)
            press(icon("Ikuti posisi"))
            assertTrue(distance(map.centerPoint,trail.points[8]) < 1)
            press(text("Elevasi"))
            awaitLabel("Jelajahi jalur")
            text("Naik lagi").performScrollTo().assertIsDisplayed()
            screen("tracking-elevation")
            ui.runOnIdle { vm.db.live.value = position(8).copy(offRoute = true) }
            ui.waitForIdle()
            text("Naik lagi").assertDoesNotExist()
            ui.runOnIdle { vm.db.live.value = position(8).copy(acceptedAt = null) }
            ui.waitForIdle()
            text("Naik lagi").assertDoesNotExist()
        } finally {
            // Close our own simulated session even on assertion failure. The restore
            // safety check must stay active in the following test.
            ui.runOnUiThread {
                vm.db.recording.value = false
                vm.db.updateHike(hike.id) { it.copy(end = now()) }
                vm.db.live.value = Live()
                vm.root(Screen.HOME)
            }
            runBlocking { vm.db.flush() }
        }
    }

    @Test fun routeLayersNearbyPinsAndZoomedProfile() {
        val vm = start()
        val trail = hillTrail()
        val privatePin = Pin("Tanda latihan",trail.points[52])
        ui.runOnIdle {
            vm.db.save(trail)
            vm.db.save(privatePin)
            vm.push(Screen.EXPLORE,trail.id)
        }
        awaitLabel("Profil")
        press(icon("Lapisan peta"))
        press(text("Arah dan patok jarak"))
        press(text("Selesai"))
        press(text("Pos"))
        press(text("Pribadi"))
        awaitLabel(privatePin.name)
        press(text(privatePin.name))
        val map = ui.runOnIdle { findMap(ui.activity.window.decorView)!! }
        assertTrue(distance(map.centerPoint,privatePin.at) < .5)
        press(text("Peta"))
        ui.waitUntil(20000) { ui.onAllNodesWithText("Akses dan ketersediaan air",substring = true).fetchSemanticsNodes().isNotEmpty() }
        ui.waitUntil(20000) { ui.onAllNodesWithText("0 titik dalam",substring = true).fetchSemanticsNodes().isEmpty() }
        press(text("Belokan"))
        ui.onNodeWithText("Perubahan arah",substring = true).assertIsDisplayed()
        press(text("Ruas"))
        press(text("500 m"))
        press(text("S1   0 km – 0,5 km"))
        press(text("Lihat profil"))
        awaitLabel("Profil ruas • 0 km – 0,5 km dari awal")
        val chart = icon("Profil elevasi jalur")
        chart.performTouchInput { click(center) }
        ui.waitForIdle()
        val route = RouteIndex(trail.points)
        assertTrue(distance(map.centerPoint,route.at(250.0).at) < 6.0)
        waitForMap()
        screen("split-profile")
        press(icon("Periksa pusat peta"))
        dragMap(60f,48f)
        press(text("Baca titik"))
        awaitLabel("Lihat titik jalur")
        text("Ke jalur").assertIsDisplayed()
        press(text("Lihat titik jalur"))
        awaitLabel("Awali ruas")
        assertTrue(vm.db.data.pins.size == 1)
        text("Awali ruas").performScrollTo().assertIsDisplayed()
        assertEquals(listOf(privatePin),vm.db.data.pins)
        assertEquals(listOf(trail),vm.db.data.trails)
    }

    @Test fun explorerUsesAcceptedRecordingSamplesAndRetainsOriginalHistory() {
        val vm = start()
        val trail = hillTrail()
        val h = Hike("Jejak latihan",end = now())
        val rows = trail.points.mapIndexed { i,p ->
            Sample(hike = h.id,lat = p.lat,lon = p.lon,altitude = if (i == 7) 9999.0 else p.ele,
                time = p.time,accuracy = 3.0,reason = if (i == 7) "loncatan" else "",start = p.start)
        }
        runBlocking { vm.db.replace(Library(hikes = listOf(h)),rows) }
        ui.runOnIdle { vm.push(Screen.REPORT,h.id) }
        awaitLabel("Jelajahi rekaman")
        press(text("Jelajahi rekaman").performScrollTo())
        awaitLabel("Profil")
        press(icon("Titik tertinggi"))
        val map = ui.runOnIdle { findMap(ui.activity.window.decorView)!! }
        assertTrue(distance(map.centerPoint,trail.points.last()) < 1)
        press(icon("Kembali"))
        assertEquals(Screen.REPORT,vm.dest.page)
        assertEquals(rows.size,runBlocking { vm.db.points(h.id,true).size })
        assertTrue(vm.db.data.trails.isEmpty())
    }

    @Test fun tapOnRouteMovesProfileAndTwoFingersZoomInsidePreview() {
        val vm = start()
        val trail = hillTrail()
        ui.runOnIdle { vm.db.save(trail); vm.push(Screen.ROUTE,trail.id) }
        awaitLabel("Jelajahi jalur")
        waitForMap()
        val map = ui.runOnIdle { findMap(ui.activity.window.decorView)!! }
        val a = mapCenterInWindow()
        val origin = map.centerPoint
        val at = trail.points[72]
        val scale = map.model.displayModel.tileSize * (1 shl map.level).toDouble()
        val p = a + androidx.compose.ui.geometry.Offset(
            ((tileX(at.lon,0) - tileX(origin.lon,0))*scale).toFloat(),
            ((tileY(at.lat,0) - tileY(origin.lat,0))*scale).toFloat())
        ui.runOnIdle {
            val handler = map.onSelect
            map.onSelect = { tap,pin,peak ->
                println("Synthetic tap offset to planned vertex: " + distance(tap,at))
                handler(tap,pin,peak)
            }
        }
        ui.onRoot().performTouchInput { click(p) }
        // GestureDetector confirms a tap on the Android looper after waiting for double taps.
        ui.runOnUiThread {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
                .idleFor(java.time.Duration.ofMillis(550))
        }
        ui.mainClock.advanceTimeBy(600L)
        ui.waitForIdle()
        val progress = icon("Profil elevasi jalur").fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.ProgressBarRangeInfo].current
        val index = RouteIndex(trail.points)
        val fraction = index.point(72.0).along/index.distance
        assertEquals(fraction,progress.toDouble(),.035)
        assertTrue(distance(origin,map.centerPoint) < 1)
        val before = map.level
        fun delta(x: Int) = androidx.compose.ui.geometry.Offset(x.toFloat(),0f)
        ui.onRoot().performTouchInput {
            down(0,a-delta(28))
            down(1,a+delta(28))
            for (i in 1..11) {
                updatePointerTo(0,a-delta(28+i*8))
                updatePointerTo(1,a+delta(28+i*8))
                move(22)
            }
            up(1)
            cancel()
        }
        ui.waitUntil(5000) { map.level > before }
        ui.waitForIdle()
        assertEquals(a.y,mapCenterInWindow().y,1f)
        assertTrue("Pinch should zoom into the route",map.level > before)
        waitForMap()
        screen("overview-zoom")
        press(icon("Atur ulang tampilan"))
        assertEquals(before,map.level)
        assertTrue(distance(origin,map.centerPoint) < 1.0)
    }

    @Test fun guidedPackingStartsOnHomeAndUndoRestoresOriginalSelection() {
        val vm = start()
        val plan = Plan("Gunung Prau", days = 2, camp = true)
        ui.runOnIdle {
            vm.db.save(Gear("Tas 55 L", "Carrier", capacity = 55.0, weight = 1140.0))
            vm.db.save(Gear("Peluit merah", "Peluit", weight = 12.0))
            vm.db.save(Gear("Matras gulung", "Matras", weight = 410.0))
            vm.db.save(Gear("Jas lama", "Jas hujan", condition = "Rusak"))
            vm.db.save(plan)
            vm.root(Screen.HOME)
        }
        ui.waitForIdle()
        screen("plan-home")
        press(text("3 siap dikemas").performScrollTo())
        text("Tas 55 L").assertIsDisplayed()
        screen("guide")
        press(text("Periksa nanti"))
        text("Matras gulung").assertExists()
        press(text("Sudah dikemas").performScrollTo())
        assertTrue(requireNotNull(vm.db.data.plan(plan.id)).choices.getValue("Matras").packed)
        press(text("Batalkan centang").performScrollTo())
        assertEquals(plan,vm.db.data.plan(plan.id))
        press(text("Sudah dikemas").performScrollTo())
        press(text("Sudah dikemas").performScrollTo())
        press(text("Sudah dikemas").performScrollTo())
        text("Tidak ada barang siap dikemas").assertExists()
        press(text("Buka checklist").performScrollTo())
        text("Mode kemas").assertExists()
        press(text("Urutan awal").performScrollTo())
        press(text("Terberat"))
        text("Terberat").assertExists()
        screen("checklist")
        ui.runOnIdle { vm.root(Screen.HOME) }
        press(text("Sebelum berangkat").performScrollTo())
        text(preChecks.first()).performScrollTo().assertIsDisplayed()
        val current = requireNotNull(vm.db.data.plan(plan.id))
        assertEquals(3, current.choices.size)
        assertFalse(current.choices.containsKey("Jas hujan"))
        runBlocking { vm.db.flush() }
        assertNull(vm.db.error.value)
    }

    @Test fun measureFromMapUndoRedoProfileAndSaveACopy() {
        val vm = start()
        val a = Geo(-7.454, 110.44)
        val b = Geo(-7.449, 110.446)
        val original = Trail("GPX uji", listOf(a.copy(start = true), b))
        screen("home")
        ui.runOnIdle {
            vm.db.save(original)
            vm.mapCenter = a
            vm.mapZoom = 14
            vm.root(Screen.MAP)
        }
        ui.waitForIdle()
        val on = waitForMap(requireTrail=true)
        screen("map")
        ui.runOnIdle { vm.db.editProfile { it.copy(highlightPaths = false) } }
        ui.waitForIdle()
        val off = waitForMap(requireDetail=true)
        screen("map-plain")
        assertTrue("Map has no additional visible paths, on=$on off=$off", on >= off + 60)
        ui.runOnIdle { vm.db.editProfile { it.copy(highlightPaths = true) } }
        press(icon("Lapisan peta"))
        text("Garis kontur").assertIsDisplayed()
        press(text("Tampilkan legenda"))
        text("Sumber air").assertIsDisplayed()
        screen("legend")
        press(text("Sembunyikan legenda"))
        press(text("Peta malam").performScrollTo())
        press(text("Selesai"))
        assertTrue(vm.db.data.profile.nightMap)
        waitForMap(night = true)
        screen("night")
        ui.runOnIdle { vm.db.editProfile { it.copy(nightMap = false) } }
        press(icon("Ukur jarak"))
        waitForMap()
        screen("ruler-empty")
        text("Simpan").assertIsNotEnabled()
        press(text("Tambah titik"))
        text("Tambah titik").assertIsNotEnabled()
        ui.runOnIdle { requireNotNull(findMap(ui.activity.window.decorView)).move(b, 14) }
        ui.waitUntil(8000) {
            ui.onAllNodesWithText(coords(b)).fetchSemanticsNodes().isNotEmpty()
        }
        press(text("Tambah titik"))
        assertEquals(2,vm.draft.points.size)
        waitForMap()
        screen("ruler")
        press(icon("Sunting titik sketsa"))
        press(icon("Pembesar titik"))
        screen("sunting-titik")
        assertTrue(ui.runOnIdle { findMap(ui.activity.window.decorView)!!.magnify })
        press(icon("Matikan pembesar"))
        assertFalse(ui.runOnIdle { findMap(ui.activity.window.decorView)!!.magnify })
        press(icon("Batal menyunting"))
        assertEquals(2,vm.draft.points.size)
        press(icon("Batalkan titik terakhir"))
        text("Simpan").assertIsNotEnabled()
        press(icon("Kembalikan titik"))
        text("Simpan").assertIsEnabled()
        press(icon("Profil pengukuran"))
        text("Profil pengukuran").assertExists()
        press(text("Tutup"))
        press(icon("Kosongkan sketsa"))
        press(text("Batal"))
        press(icon("Kembali"))
        text("Tinggalkan sketsa?").assertExists()
        press(text("Batal"))
        press(text("Simpan"))
        ui.onNode(hasSetTextAction()).performTextInput("Sketsa uji")
        press(text("Simpan"))
        ui.waitUntil(12000) { vm.dest.page == Screen.ROUTE }
        ui.waitForIdle()
        assertFalse(vm.draft.dirty)
        val saved = requireNotNull(vm.db.data.trail(vm.dest.id))
        assertEquals(2, saved.points.size)
        assertEquals("Sketsa uji", saved.name)
        assertTrue(distance(a, saved.points.first()) < 1)
        assertTrue(distance(b, saved.points.last()) < 1)
        assertEquals(original,vm.db.data.trail(original.id))
        waitForMap()
        screen("route")
        press(text("Lokasi dekat jalur").performScrollTo())
        text("500 m").performScrollTo().assertIsDisplayed()
        press(text("500 m"))
        text("500 m").assertIsSelected()
        ui.waitUntil(5000) {
            ui.onAllNodesWithText("Semua (", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        ui.onNodeWithText("Urutan mengikuti", substring = true).performScrollTo()
        val close = nearRoute(saved.points,vm.db.places.all,500.0)
        val first = close.first().pin
        icon("Tandai ${close.last().pin.name}").performScrollTo()
        screen("nearby")
        press(text(first.name).performScrollTo())
        assertEquals(Screen.MAP, vm.dest.page)
        assertEquals(first.at, vm.dest.at)
        assertEquals(saved.id, vm.dest.id)
        waitForMap()
        screen("nearby-map")
        press(icon("Ukur jarak"))
        assertEquals(Screen.EDIT_ROUTE, vm.dest.page)
        assertEquals(saved.id, vm.dest.id)
        waitForMap()
        press(icon("Kembali"))
        assertEquals(Screen.MAP, vm.dest.page)
        assertEquals(saved,vm.db.data.trail(saved.id))
        assertEquals(original,vm.db.data.trail(original.id))
        runBlocking { vm.db.flush() }
        assertNull(vm.db.error.value)
    }

    @Test fun twistPinchPanAndTapStayRegisteredOnTheOfflineMap() {
        val vm = start()
        ui.runOnIdle {
            vm.mapCenter = Geo(-7.454,110.44)
            vm.mapZoom = 15
            vm.root(Screen.MAP)
        }
        waitForMap()
        val map = ui.runOnIdle { findMap(ui.activity.window.decorView)!! }
        val centre = mapCenterInWindow()
        fun point(x: Float, y: Float) = centre + androidx.compose.ui.geometry.Offset(x,y)
        val focus = map.plane.at(24.0,-30.0)
        val size = map.frameBuffer.dimension
        ui.onRoot().performTouchInput {
            down(0,point(-12f,-30f))
            down(1,point(60f,-30f))
            for (i in 1..16) {
                val f = i / 16f
                val c = 24f - 34f*f
                val d = -30f + 45f*f
                val r = 36f + 51f*f
                val x = r * kotlin.math.cos(f * 1.32f)
                val y = r * kotlin.math.sin(f * 1.32f)
                updatePointerTo(0,point(c-x,d-y))
                updatePointerTo(1,point(c+x,d+y))
                move(17)
            }
            up(0)
            moveTo(1, point(-10f+87f*kotlin.math.cos(1.32f)+18f,15f+87f*kotlin.math.sin(1.32f)+32f),25)
            cancel()
        }
        ui.waitForIdle()
        assertEquals(1.32 / RAD, map.plane.angle, .02)
        assertEquals(15 + kotlin.math.log2(87.0/36.0), map.plane.zoom, .001)
        assertEquals(8.0,map.plane.px(focus),.1)
        assertEquals(47.0,map.plane.py(focus),.1)
        val stable = map.frameBuffer.dimension
        val span = turnSpan(map.width,map.height)
        assertEquals(0,(stable.width-map.width)%2)
        assertEquals(0,(stable.height-map.height)%2)
        assertTrue(stable.width >= span && stable.height >= span)
        // The main map can already have this margin at first layout.
        if (size.width >= span && size.height >= span) assertEquals(size,stable)
        else assertTrue(stable.width > size.width || stable.height > size.height)
        icon("Kembalikan utara ke atas").assertIsDisplayed()
        waitForMap()
        screen("peta-putar")
        var tapped: Geo? = null
        ui.runOnIdle { map.onSelect = { p,_,_ -> tapped=p } }
        ui.onRoot().performTouchInput { click(point(8f,47f)) }
        advanceAndroid(550)
        assertTrue(distance(focus,requireNotNull(tapped)) < .9)
        ui.runOnIdle { assertTrue(map.performClick()) }
        assertTrue("The accessibility action must select the exact camera centre",
            distance(map.centerPoint,requireNotNull(tapped)) < .01)
        val pose = map.plane
        val state = MapCamera()
        ui.runOnIdle {
            state.attach(map)
            state.detach(map)
            map.restore(Geo(-6.8,112.0),11.0,0.0)
            assertTrue(state.attach(map))
        }
        assertEquals(pose,map.plane)
        press(icon("Kembalikan utara ke atas"))
        advanceAndroid(500)
        assertEquals(0.0,map.plane.angle,.001)
        assertEquals(stable,map.frameBuffer.dimension)
        assertEquals(pose.zoom,map.plane.zoom, .0001)
        assertTrue(distance(pose.center,map.centerPoint) < .01)
        waitForMap()
    }

    @Test fun oneHandZoomAndTwoFingerTapKeepAnOffCentreAnchor() {
        val vm = start()
        ui.runOnIdle {
            vm.mapCenter = Geo(-7.454,110.44)
            vm.mapZoom = 14
            vm.root(Screen.MAP)
        }
        waitForMap()
        val map = ui.runOnIdle { findMap(ui.activity.window.decorView)!! }
        val anchor = mapCenterInWindow() + androidx.compose.ui.geometry.Offset(23f,-70f)
        val before = map.plane
        val p = before.at(23.0,-70.0)
        ui.onRoot().performTouchInput { doubleClick(anchor) }
        advanceAndroid(650)
        assertEquals(15.0,map.plane.zoom,.01)
        assertEquals(23.0,map.plane.px(p),.05)
        assertEquals(-70.0,map.plane.py(p),.05)
        ui.onRoot().performTouchInput {
            val offset = androidx.compose.ui.geometry.Offset(37f,0f)
            down(0,anchor-offset)
            down(1,anchor+offset)
            advanceEventTime(72)
            up(1)
            up(0)
        }
        advanceAndroid(650)
        assertEquals(before.zoom,map.plane.zoom,.01)
        assertTrue(distance(before.center,map.centerPoint) < .1)
        ui.onRoot().performTouchInput {
            click(anchor)
            advanceEventTime(115)
            down(anchor)
            moveTo(anchor + androidx.compose.ui.geometry.Offset(0f,75f),106)
            up()
        }
        advanceAndroid(550)
        assertEquals(14.5,map.plane.zoom,.05)
        assertEquals(23.0,map.plane.px(p),.05)
        assertEquals(-70.0,map.plane.py(p),.05)
    }

    private fun advanceAndroid(ms: Long) {
        ui.runOnUiThread {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
                .idleFor(java.time.Duration.ofMillis(ms))
        }
        ui.mainClock.advanceTimeBy(ms)
        ui.waitForIdle()
    }

    @Test fun mapCreditCollapsesToInformationAndOpensExistingOfflineLicences() {
        val vm = start()
        ui.runOnIdle { vm.push(Screen.ROUTE,hillTrail().also { vm.db.save(it) }.id) }
        awaitLabel("Jelajahi jalur")
        ui.mainClock.advanceTimeBy(6100)
        ui.waitForIdle()
        ui.onAllNodesWithText("© OpenStreetMap",substring=true).assertCountEquals(0)
        press(icon("Sumber dan lisensi peta"))
        awaitLabel("Tentang Haula")
        ui.onNodeWithText("OpenStreetMap contributors",substring=true).assertExists()
        ui.onNodeWithText("Terrain Tiles",substring=true).assertExists()
    }

    @Test fun lateNarrowLayoutRestoresTheSameMapWithoutLosingTheTrail() {
        val vm=start()
        ui.runOnIdle {
            vm.mapCenter=Geo(-7.454,110.44)
            vm.mapZoom=14
            vm.root(Screen.MAP)
        }
        ui.waitForIdle()
        val map=ui.runOnIdle { requireNotNull(findMap(ui.activity.window.decorView)) }
        val pose=map.plane
        ui.runOnUiThread { map.applyPlane(pose.copy(angle=10.0)); map.applyPlane(pose) }
        val ink=waitForMap(requireTrail=true)
        val frame=Bitmap.createBitmap(map.width,map.height,Bitmap.Config.ARGB_8888)
        try {
            val initial=map.frameBuffer.dimension
            assertTrue(initial.width>=turnSpan(map.width,map.height))
            ui.runOnUiThread {
                // Simulate a renderer layout completing after the Android view
                // had already installed its diagonal margins.
                map.frameBuffer.setDimension(org.mapsforge.core.model.Dimension(map.width,map.height))
                map.draw(Canvas(frame))
                assertEquals(initial,map.frameBuffer.dimension)
            }
            val color=IntArray(frame.width*frame.height)
            frame.getPixels(color,0,frame.width,0,0,frame.width,frame.height)
            assertTrue(color.count { it ushr 24 != 0 && !placeholder(it) }>color.size/2)
            assertEquals(ink,waitForMap(requireTrail=true))
            assertSame(map,ui.runOnIdle { findMap(ui.activity.window.decorView) })
            assertEquals(pose,map.plane)
        } finally { frame.recycle() }
    }

    @Test fun rapidPansReversalsAndTwistsKeepARealMapInTheViewport() = motionFrames(false)

    @Test fun coldRotationRetainsTheMapWithPreloadingDisabled() = motionFrames(true)

    private fun motionFrames(saving: Boolean) {
        val vm=start()
        ui.runOnIdle {
            if (saving) vm.db.fieldEdit { it.copy(graphics=Graphics(quality=1)) }
            vm.mapCenter=Geo(-7.454,110.44)
            vm.mapZoom=14
            vm.root(Screen.MAP)
        }
        ui.waitForIdle()
        waitForMap()
        val map=ui.runOnIdle { requireNotNull(findMap(ui.activity.window.decorView)) }
        val initial=map.plane
        if (saving) assertFalse(map.prefetch)
        val size=requireNotNull(map.frameBuffer.dimension)
        val heap=Runtime.getRuntime()
        val ample=canReserveTurn(map.width,map.height,heap.maxMemory(),heap.maxMemory()-heap.totalMemory()+heap.freeMemory())
        if (ample) {
            val note="${map.width} × ${map.height} placed on $size • tools=${map.mapTools} • crop=${map.clipped}"
            assertTrue(note,size.width>=turnSpan(map.width,map.height))
            assertTrue(note,size.height>=turnSpan(map.width,map.height))
        }
        val mode=if (saving) "Eco" else "Auto"
        println("Turn $mode start ${map.frameBuffer.dimension} preload=${map.prefetch} image=${map.model.frameBufferModel.mapPosition?.zoomLevel}")
        val frame=Bitmap.createBitmap(map.width,map.height,Bitmap.Config.ARGB_8888)
        val pixels=IntArray(frame.width*frame.height)
        val canvas=Canvas(frame)
        var worst=0.0
        var bad=0
        var all=0
        var emptyBlocks=0
        val costs=LongArray(72)
        val worstPixels=IntArray(pixels.size)
        var exactPeak=0
        var worstStep=0
        var worstRisk=-1.0
        var longestRun=0
        var widestSquare=0
        val w=frame.width; val h=frame.height
        val previous=IntArray(w/5+2)
        try {
            // Always move in geographic coordinates, then sample the Android
            // view immediately. Do not wait for the layer manager to settle.
            repeat(3) { cycle ->
                for (step in 0 until 24) {
                    val t=step*kotlin.math.PI/12.0
                    val next=initial.copy(zoom=14.0+2.45*(1-kotlin.math.cos(t))*.5,
                        angle=62.0*kotlin.math.sin(t)).pan(117.0*kotlin.math.sin(t*2),95.0*kotlin.math.sin(t))
                    ui.runOnUiThread {
                        frame.eraseColor(0)
                        val begin=System.nanoTime()
                        map.applyPlane(next,touch=true)
                        map.draw(canvas)
                        costs[all]=System.nanoTime()-begin
                    }
                    frame.getPixels(pixels,0,w,0,0,w,h)
                    var wrong=0
                    var samples=0
                    var exact=0
                    var frameRun=0
                    var frameSquare=0
                    previous.fill(0)
                    for (y in 18 until h-32 step 5) {
                        var run=0
                        var index=0
                        var diagonal=0
                        for (x in 15 until w-15 step 5) {
                            val c=pixels[y*w+x]
                            if (c ushr 24 == 0 || c==0xffe8eadf.toInt() || c==0xffe7ebde.toInt()) exact++
                            val above=previous[++index]
                            if (c ushr 24 == 0 || placeholder(c)) {
                                wrong++
                                run++
                                frameRun=maxOf(frameRun,run)
                                previous[index]=1+minOf(above,previous[index-1],diagonal)
                                frameSquare=maxOf(frameSquare,previous[index])
                            } else {
                                run=0
                                previous[index]=0
                            }
                            diagonal=above
                            samples++
                        }
                    }
                    exactPeak=maxOf(exactPeak,exact)
                    val ratio=wrong.toDouble()/samples
                    longestRun=maxOf(longestRun,frameRun)
                    widestSquare=maxOf(widestSquare,frameSquare)
                    // Save the frame closest to the actual failing condition.
                    // A pale but fully shaded ridge can dominate the histogram.
                    val risk=maxOf(exact/30.0,frameRun/20.0,frameSquare/6.0,ratio/.8)
                    if (risk>worstRisk) {
                        worstRisk=risk
                        worstStep=all
                        pixels.copyInto(worstPixels)
                    }
                    worst=maxOf(worst,ratio)
                    if(ratio>.8)bad++
                    if (risk>=1.0) {
                        val m=map.model.frameBufferModel.mapPosition
                        val delta=m?.latLong?.geo()?.let { next.px(it).toInt() to next.py(it).toInt() }
                        println("Exposure $cycle.$step z=${next.level} image=${m?.zoomLevel} offset=$delta native=$exact run=$frameRun square=$frameSquare complete=${map.detailReady} dimensions=${map.frameBuffer.dimension}")
                    }
                    for (row in 0..3) for(col in 0..2) {
                        val l=w*col/3; val top=h*row/4
                        var filled=false
                        loop@for (y in top+9 until top+h/4-9 step 6) for(x in l+9 until l+w/3-9 step 6) {
                            val color=pixels[y*w+x]
                            if(color ushr 24 != 0 && !placeholder(color)) {filled=true;break@loop}
                        }
                        if (!filled) emptyBlocks++
                    }
                    all++
                    ui.mainClock.advanceTimeBy(16)
                }
                if (cycle!=2) {
                    ui.runOnUiThread { map.applyPlane(initial) }
                    waitForMap()
                }
            }
            val note="$mode Samples $all • blank $bad • empty regions $emptyBlocks • worst background ratio $worst"
            println(note)
            println("$mode Edge probe frame $worstStep exact background $exactPeak longest run $longestRun square $widestSquare")
            System.getProperty("haula.screens")?.let { dir ->
                frame.setPixels(worstPixels,0,w,0,0,w,h)
                File(dir).mkdirs()
                File(dir,if (saving) "peta-gerak-hemat.png" else "peta-gerak.png").outputStream().use { frame.compress(Bitmap.CompressFormat.PNG,100,it) }
            }
            costs.sort()
            println("$mode Map pose and draw CPU ${w}x${h} median ${costs[35]/1e6} ms P95 ${costs[68]/1e6} ms P99 ${costs[71]/1e6} ms")
            assertEquals(note,0,bad)
            assertEquals(note,0,emptyBlocks)
            // Pale ridges may have similar colours across the whole map.
            // Test actual background (including RGB_565) and contiguous
            // unpainted areas independently of the global colour histogram.
            assertTrue("$note • native $exactPeak • width $longestRun • square $widestSquare",
                exactPeak<30 && longestRun<20 && widestSquare<6)
            if (ample) assertEquals(size,map.frameBuffer.dimension)
            assertSame(map,ui.runOnIdle { findMap(ui.activity.window.decorView) })
            assertNull(map.failure)
        } finally { frame.recycle() }
    }

    @Suppress("DEPRECATION")
    @Test fun freshSatelliteWinsOverNewerPassiveEstimateWhenOpeningMap() {
        val vm=start()
        val provider=android.location.LocationManager.GPS_PROVIDER
        val passive=android.location.LocationManager.PASSIVE_PROVIDER
        val simulation=org.robolectric.Shadows.shadowOf(ui.activity.getSystemService(android.location.LocationManager::class.java))
        val good=Geo(-7.454243,110.439688)
        ui.mainClock.advanceTimeBy(1600)
        ui.runOnIdle {
            org.robolectric.Shadows.shadowOf(ui.activity.application).grantPermissions(
                android.Manifest.permission.ACCESS_COARSE_LOCATION,android.Manifest.permission.ACCESS_FINE_LOCATION)
            simulation.setProviderEnabled(provider,true)
            val tick=android.os.SystemClock.elapsedRealtimeNanos()
            simulation.setLastKnownLocation(provider,android.location.Location(provider).apply {
                latitude=good.lat
                longitude=good.lon
                accuracy=7f
                time=now()-1000
                elapsedRealtimeNanos=(tick-1_000_000_000L).coerceAtLeast(1L)
            })
            simulation.setLastKnownLocation(passive,android.location.Location(android.location.LocationManager.NETWORK_PROVIDER).apply {
                latitude=good.lat+.025
                longitude=good.lon+.025
                accuracy=105f
                time=now()
                elapsedRealtimeNanos=tick
            })
            vm.root(Screen.MAP)
        }
        ui.waitUntil(8000) { ui.onAllNodesWithText("GPS ±7",substring=true).fetchSemanticsNodes().isNotEmpty() }
        ui.mainClock.advanceTimeBy(800)
        val map=ui.runOnIdle { requireNotNull(findMap(ui.activity.window.decorView)) }
        assertFalse(map.preview)
        assertTrue(distance(good,requireNotNull(map.indicator))<.1)
        assertTrue(distance(good,map.centerPoint)<.1)
        assertTrue(vm.db.data.hikes.isEmpty())
    }

    @Suppress("DEPRECATION")
    @Test fun gpsOnMainMapCentersCachedFixKeepsReceiverOnPanAndRestoresAfterSignalLoss() {
        val vm = start()
        // Only the in-process Robolectric providers receive these synthetic samples.
        val app = ui.activity.application
        val manager = ui.activity.getSystemService(android.location.LocationManager::class.java)
        val provider = android.location.LocationManager.GPS_PROVIDER
        val simulated = org.robolectric.Shadows.shadowOf(manager)
        val here = Geo(-7.452,110.441)
        fun sample(at: Geo) = android.location.Location(provider).apply {
            latitude = at.lat
            longitude = at.lon
            accuracy = 6f
            time = now()
            elapsedRealtimeNanos = android.os.SystemClock.elapsedRealtimeNanos()
        }
        ui.runOnIdle {
            org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_COARSE_LOCATION,
                android.Manifest.permission.ACCESS_FINE_LOCATION)
            simulated.setProviderEnabled(provider,true)
            vm.root(Screen.MAP)
        }
        ui.waitForIdle()
        val map = ui.runOnIdle { requireNotNull(findMap(ui.activity.window.decorView)) }
        ui.runOnIdle {
            map.move(here,16)
            simulated.setLastKnownLocation(provider,sample(here.copy(lat=here.lat+.012)))
        }
        waitForMap()
        press(icon("Lokasi saya"))
        ui.mainClock.advanceTimeBy(600)
        ui.waitForIdle()
        assertTrue(distance(map.centerPoint,here.copy(lat=here.lat+.012)) < .02)
        val new = here.copy(lat=here.lat+.001)
        ui.runOnIdle { simulated.simulateLocation(sample(new)) }
        ui.waitUntil(6000) { ui.onAllNodesWithText("GPS ±6",substring=true).fetchSemanticsNodes().isNotEmpty() }
        ui.mainClock.advanceTimeBy(550)
        ui.waitForIdle()
        assertTrue(distance(map.centerPoint,new) < .02)
        assertTrue(vm.db.data.hikes.isEmpty())
        assertTrue(waitForMap(requireTrail=true)>=20)
        screen("gps-peta")
        dragMap(72f,58f)
        val manual=map.centerPoint
        val next=new.copy(lon=new.lon+.00025)
        fun receiverTick()=ui.runOnIdle {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(1200))
        }
        receiverTick()
        ui.mainClock.advanceTimeBy(1400)
        ui.runOnIdle { simulated.simulateLocation(sample(next)) }
        ui.mainClock.advanceTimeBy(600)
        ui.waitForIdle()
        assertEquals(manual,map.centerPoint)
        assertTrue(distance(next,requireNotNull(map.indicator))<.02)
        ui.runOnIdle { map.move(here.copy(lon=here.lon+.035),16) }
        waitForMap()
        receiverTick()
        ui.runOnIdle { simulated.simulateLocation(sample(next)) }
        ui.mainClock.advanceTimeBy(600)
        ui.waitForIdle()
        ui.onNodeWithText("Jelajah bebas",substring=true).assertIsDisplayed()
        screen("gps-bebas")
        press(icon("Lokasi saya"))
        ui.mainClock.advanceTimeBy(500)
        ui.waitForIdle()
        assertTrue(distance(next,map.centerPoint)<.02)
        ui.runOnIdle { simulated.setProviderEnabled(provider,false) }
        ui.mainClock.advanceTimeBy(1400)
        ui.waitForIdle()
        assertTrue(map.preview)
        assertTrue(distance(next,requireNotNull(map.indicator))<.02)
        ui.onNodeWithText("Posisi terakhir",substring=true).assertIsDisplayed()
        ui.runOnIdle { simulated.setProviderEnabled(provider,true) }
        receiverTick()
        ui.mainClock.advanceTimeBy(1200)
        ui.runOnIdle { simulated.simulateLocation(sample(new)) }
        ui.mainClock.advanceTimeBy(700)
        ui.waitForIdle()
        assertFalse(map.preview)
        assertTrue(distance(new,map.centerPoint)<.02)
        assertTrue(vm.db.data.hikes.isEmpty())
        press(ui.onNodeWithText("GPS ±6",substring=true))
        awaitLabel("Diagnostik")
    }

    @Suppress("DEPRECATION")
    @Test fun gps43PanDoesNotHideTheWarningOrCoverTheElevationChip() {
        val vm=start()
        val app=ui.activity.application
        val manager = ui.activity.getSystemService(android.location.LocationManager::class.java)
        val provider = android.location.LocationManager.GPS_PROVIDER
        val simulated = org.robolectric.Shadows.shadowOf(manager)
        val first=Geo(-7.453,110.439)
        val next=first.copy(lon=first.lon+.003)
        ui.runOnIdle {
            org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_COARSE_LOCATION,
                android.Manifest.permission.ACCESS_FINE_LOCATION)
            simulated.setProviderEnabled(provider,true)
            vm.db.editProfile { it.copy(densityProbe=true) }
            vm.mapCenter=first
            vm.mapZoom=16
            vm.root(Screen.MAP)
        }
        ui.waitForIdle()
        press(icon("Lokasi saya"))
        fun receiverPoint(at:Geo) {
            ui.runOnIdle {
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(1220))
                simulated.simulateLocation(android.location.Location(provider).apply {
                    latitude=at.lat
                    longitude=at.lon
                    accuracy=6f
                    time=now()
                    elapsedRealtimeNanos=android.os.SystemClock.elapsedRealtimeNanos()
                })
            }
            ui.mainClock.advanceTimeBy(480)
            ui.waitForIdle()
        }
        receiverPoint(first)
        ui.onNodeWithText("GPS ±6",substring=true).assertIsDisplayed()
        waitForMap()
        receiverPoint(next)
        val warning=ui.onNodeWithText("Lonjakan GPS",substring=true)
        warning.assertIsDisplayed()
        dragMap(64f,55f)
        warning.assertIsDisplayed()
        ui.onNodeWithText("GPS ±6",substring=true).assertDoesNotExist()
        icon("Pusat kisi elevasi").assertIsDisplayed()
        awaitLabel("Koridor · ≈31 m")
        val top=warning.fetchSemanticsNode().boundsInRoot
        val lower=text("Koridor · ≈31 m").fetchSemanticsNode().boundsInRoot
        assertTrue("Peringatan $top tertutup label $lower",top.bottom<=lower.top)
        screen("gps-peringatan")
        receiverPoint(next.copy(lat=next.lat+.00001))
        warning.assertDoesNotExist()
        ui.onNodeWithText("Jelajah bebas",substring=true).assertIsDisplayed()
        assertTrue(vm.db.data.hikes.isEmpty())
    }

    @Test fun gpsStaleFixNeverMovesCameraAndPanKeepsRecordingIndependent() {
        val vm = start()
        val db = vm.db
        val a = Geo(-7.454,110.44,time=now())
        val b = a.copy(lat = a.lat+.001)
        fun sample(at: Geo, metres: Double = 4.0) =
            Live(fix=at,accuracy=metres,status="Merekam",acceptedAt=android.os.SystemClock.elapsedRealtime())
        val hike = Hike("SIMULASI • Uji peta GPS")
        ui.runOnIdle {
            db.save(hike)
            db.recording.value = true
            db.live.value = sample(a)
            vm.root(Screen.TRACK)
        }
        try {
            ui.waitForIdle()
            waitForMap()
            val map = ui.runOnIdle { requireNotNull(findMap(ui.activity.window.decorView)) }
            assertTrue(distance(map.centerPoint,a) < .02)
            ui.runOnIdle { map.move(a,17) }
            waitForMap()
            val shaky = a.copy(lat=a.lat+.000035)
            ui.runOnIdle { db.live.value = sample(shaky,26.0) }
            ui.waitForIdle()
            assertTrue(distance(map.centerPoint,a) < .02)
            assertEquals(shaky,db.live.value.fix)
            val image = Bitmap.createBitmap(map.width,map.height,Bitmap.Config.ARGB_8888)
            ui.runOnIdle { map.draw(Canvas(image)) }
            val px = (map.width*.5+map.plane.px(shaky)).toInt()
            val py = (map.height*.5+map.plane.py(shaky)).toInt()
            assertEquals(0xff166be2.toInt(),image.getPixel(px,py))
            image.recycle()
            screen("gps-akurasi")
            ui.runOnIdle { db.live.value = sample(b).copy(acceptedAt=null) }
            ui.waitForIdle()
            ui.onNodeWithText("Posisi terakhir",substring = true).assertIsDisplayed()
            assertTrue(distance(map.centerPoint,a) < .02)
            screen("gps-lama")
            ui.runOnIdle { db.live.value = sample(b) }
            ui.mainClock.advanceTimeBy(550)
            ui.waitForIdle()
            assertTrue(distance(map.centerPoint,b) < .02)
            dragMap(85f,55f)
            val manual = map.centerPoint
            ui.runOnIdle { db.live.value = sample(a) }
            ui.mainClock.advanceTimeBy(550)
            ui.waitForIdle()
            assertEquals(manual,map.centerPoint)
            assertTrue(db.recording.value)
            press(icon("Ikuti posisi"))
            ui.mainClock.advanceTimeBy(550)
            ui.waitForIdle()
            assertTrue(distance(map.centerPoint,a) < .02)
            assertTrue(db.recording.value)
        } finally {
            ui.runOnUiThread {
                db.recording.value = false
                db.updateHike(hike.id) { it.copy(end = now()) }
                db.live.value = Live()
                vm.root(Screen.HOME)
            }
        }
    }

    @Test fun holdAndPanDelayAutomaticFollowUntilEightSecondsAfterRelease() {
        val vm=start()
        val trail=hillTrail()
        ui.runOnIdle {
            vm.db.save(trail)
            vm.db.fieldEdit { it.copy(graphics=Graphics(autoFollow=true,rate=6)) }
            vm.push(Screen.EXPLORE,trail.id)
        }
        awaitLabel("Profil")
        waitForMap()
        val map=ui.runOnIdle { requireNotNull(findMap(ui.activity.window.decorView)) }
        val center=mapCenterInWindow()
        ui.mainClock.autoAdvance=false
        fun advance(time:Long) { ui.mainClock.advanceTimeBy(time);ui.waitForIdle() }
        try {
            press(icon("Simulasikan jalur"))
            advance(700)
            assertTrue(map.playbackFollowing)
            ui.onRoot().performTouchInput {
                down(center)
                moveTo(center+androidx.compose.ui.geometry.Offset(66f,-32f),64)
            }
            advance(128)
            val free=map.centerPoint
            val progress=map.displayedSample!!.along
            advance(8250)
            assertFalse(map.playbackFollowing)
            assertEquals(free,map.centerPoint)
            ui.onRoot().performTouchInput { cancel() }
            advance(7200)
            assertFalse(map.playbackFollowing)
            assertTrue(map.displayedSample!!.along>progress)
            advance(1450)
            assertTrue(map.playbackFollowing)
            assertTrue(map.plane.fits(map.displayedSample!!.at,map.viewportWidth,map.viewportHeight))
            press(icon("Jeda simulasi"))
            advance(50)
        } finally { ui.mainClock.autoAdvance=true }
        assertEquals(trail,vm.db.data.trail(trail.id))
    }

    @Test fun playbackFollowsUntilPanAndRejoinsWithoutPausingInFullscreen() {
        val vm = start()
        val trail = hillTrail()
        ui.runOnIdle { vm.db.save(trail); vm.push(Screen.EXPLORE, trail.id) }
        awaitLabel("Profil")
        waitForMap()
        val map = ui.runOnIdle { findMap(ui.activity.window.decorView)!! }
        val route = RouteIndex(trail.points)
        val pace = previewPace(route.distance)
        val camera = map.centerPoint
        val view = mapCenterInWindow()
        ui.mainClock.autoAdvance = false
        fun advance(ms: Long) {
            ui.mainClock.advanceTimeBy(ms)
            ui.waitForIdle()
        }
        fun current() = ui.runOnIdle { requireNotNull(map.displayedSample) }
        fun clickIcon(label: String) {
            icon(label).assertIsDisplayed().performSemanticsAction(SemanticsActions.OnClick)
            advance(64L)
        }
        try {
            clickIcon("Simulasikan jalur")
            // The host may dispatch the click at the end of the first clock advance.
            // Allow a bounded number of frames for the LaunchedEffect and first timestamp.
            repeat(5) { if (current().along == 0.0) advance(16) }
            assertTrue("No motion within 144 ms of Play", current().along > 0.0)
            val values = List(15) { advance(16); current().along }
            assertTrue("Motion samples $values", values.zipWithNext().all { (a,b) -> b > a && b-a < 1.0 })
            // The 4.2 tour starts at half pace. Test both the rate and the geometric lead.
            assertEquals(pace*.112,values.last()-values.first(),.25)
            advance(800)
            assertTrue(current().along < 55)
            assertTrue(distance(camera,map.centerPoint) > 10.0)
            fun followsAhead() {
                val cursor=current()
                val lead=route.ahead(cursor,false,32.0).at
                val view=map.plane
                val target=view.tourTarget(cursor.at,lead,map.viewportWidth,map.viewportHeight)
                assertTrue(distance(target,view.center)<.1)
                assertTrue(view.fits(cursor.at,map.viewportWidth,map.viewportHeight))
                assertTrue(distance(lead,view.center) < distance(lead,cursor.at))
            }
            followsAhead()
            screen("play-profil")
            clickIcon("Kecepatan putar")
            text("1×").performSemanticsAction(SemanticsActions.OnClick)
            advance(400)
            val a = current().along
            advance(480)
            assertEquals(pace*.48,current().along-a,.5)
            ui.onRoot().performTouchInput {
                down(view)
                moveTo(view + androidx.compose.ui.geometry.Offset(26f,-23f),45)
                cancel()
            }
            advance(64)
            val free = current()
            val manual = map.centerPoint
            advance(128)
            assertTrue(current().along > free.along)
            assertEquals(manual,map.centerPoint)
            assertTrue(distance(current().at, manual) > .5)
            screen("play-bebas")
            clickIcon("Layar penuh")
            clickIcon("Ikuti indikator")
            advance(480)
            assertTrue(current().along > free.along)
            followsAhead()
            screen("play-penuh")
            clickIcon("Jeda simulasi")
            val end = current()
            advance(200)
            assertEquals(end,current())
            clickIcon("Keluar layar penuh")
            advance(256)
            clickIcon("Akhir jalur")
            assertEquals(route.last,current().index,0.0)
            clickIcon("Simulasikan jalur")
            assertTrue(current().along < 5)
            clickIcon("Jeda simulasi")
        } finally {
            ui.mainClock.autoAdvance = true
        }
        val stop = nearRoute(trail.points,trail.pins,100.0).first()
        val chip = ui.onNodeWithText(stop.pin.name + " · " + km(stop.along))
        press(chip.performScrollTo())
        assertEquals(stop.along,current().along,.01)
        assertTrue(distance(map.centerPoint,current().at) < .1)
        assertEquals(trail,vm.db.data.trail(trail.id))
    }

    @Test fun replayInterpolatesTimeWithoutChangingHistory() {
        val vm = start()
        val hike = Hike("Uji putar ulang",end=now())
        val rows = (0..3).map { i -> Sample(hike = hike.id, lat = -7.45 + i*.005, lon = 110.44,
            altitude = 100.0+i*120, accuracy = 4.0, time = 1000L + i*120000L, start = i==0) }
        runBlocking { vm.db.replace(Library(hikes = listOf(hike)),rows) }
        ui.runOnIdle { vm.push(Screen.REPLAY,hike.id) }
        awaitLabel("Putar")
        waitForMap()
        val map = ui.runOnIdle { findMap(ui.activity.window.decorView)!! }
        ui.mainClock.autoAdvance = false
        try {
            text("Putar").performSemanticsAction(SemanticsActions.OnClick)
            ui.waitForIdle()
            repeat(5) {
                ui.mainClock.advanceTimeByFrame()
                ui.waitForIdle()
            }
            ui.mainClock.advanceTimeBy(976)
            val first = ui.runOnIdle { requireNotNull(map.displayedSample) }
            assertTrue("Replay cursor $first", first.index > 0.0 && first.index < 1.0)
            assertTrue(first.at.time in 1001L..120999L)
            assertTrue(first.at.ele!! in 100.01..219.99)
            assertTrue(distance(first.at, map.centerPoint) < .01)
            screen("replay")
            dragMap(70f, 30f)
            ui.mainClock.advanceTimeBy(160)
            val free = map.centerPoint
            ui.mainClock.advanceTimeBy(160)
            assertEquals(free,map.centerPoint)
            assertTrue(map.displayedSample!!.along > first.along)
            icon("Ikuti indikator").performSemanticsAction(SemanticsActions.OnClick)
            ui.mainClock.advanceTimeBy(540)
            val resumed = requireNotNull(map.displayedSample)
            assertTrue(distance(resumed.at,map.centerPoint) < .01)
            text("Jeda").performSemanticsAction(SemanticsActions.OnClick)
            ui.mainClock.advanceTimeBy(400)
            assertEquals(resumed,map.displayedSample)
        } finally {
            ui.mainClock.autoAdvance = true
        }
        assertEquals(rows.size, runBlocking { vm.db.points(hike.id,true).size })
    }
    private fun waitForTerrain() {
        ui.waitUntil(25000) {
            ui.onAllNodesWithText("HD  •",substring=true).fetchSemanticsNodes().isNotEmpty()
        }
        ui.waitForIdle()
        icon("Relief 3D").assertIsDisplayed()
    }

    @Test fun terrainHdZoomControlsAndFullscreenRetainTheTrail() {
        val vm = start()
        val trail = hillTrail()
        ui.runOnIdle { vm.db.save(trail); vm.push(Screen.TERRAIN,trail.id,trail.name) }
        waitForTerrain()
        screen("medan-3d")
        press(text("Ikhtisar"))
        waitForTerrain()
        screen("medan-ikhtisar")
        press(text("Bentang"))
        waitForTerrain()
        press(text("Kemiringan"))
        waitForTerrain()
        text("Lereng • derajat").assertIsDisplayed()
        screen("medan-lereng")
        press(text("Ketinggian"))
        waitForTerrain()
        press(icon("Perbesar medan"))
        press(icon("Perbesar medan"))
        waitForTerrain()
        ui.onNodeWithText("2,6×",substring=true).assertIsDisplayed()
        press(icon("Layar penuh"))
        press(icon("Mode geser"))
        waitForTerrain()
        icon("Relief 3D").performTouchInput {
            swipe(center,center + androidx.compose.ui.geometry.Offset(-43f,54f),260)
        }
        waitForTerrain()
        screen("medan-dekat")
        press(icon("Garis kontur 3D"))
        ui.onAllNodesWithText("Kontur ",substring=true).assertCountEquals(0)
        press(icon("Atur ulang"))
        waitForTerrain()
        ui.onNodeWithText("HD  •  1×",substring=true).assertIsDisplayed()
        press(icon("Keluar layar penuh"))
        text("Garis kontur 3D").assertIsDisplayed()
        assertEquals(trail,vm.db.data.trail(trail.id))
    }

    @Test
    @Config(sdk = [34], qualifiers = "w740dp-h360dp-land-mdpi")
    fun terrainWideScreenAndFocusUseTheSameOfflineTrack() {
        val vm = start()
        val trail = hillTrail()
        ui.runOnIdle { vm.db.save(trail); vm.push(Screen.TERRAIN,trail.id,"Titik jalur",trail.points[59]) }
        waitForTerrain()
        text("3,8 km").assertIsDisplayed()
        val frame = icon("Relief 3D").fetchSemanticsNode().boundsInRoot
        assertTrue(frame.width > 300 && frame.height > 200)
        icon("Relief 3D").performTouchInput { doubleClick(center) }
        waitForTerrain()
        ui.onNodeWithText("2×",substring=true).assertIsDisplayed()
        screen("medan-land")
    }

    @Test fun auditPaperAndDuplicateChoiceRespectTheSource() {
        val vm=start()
        val t=hillTrail()
        ui.runOnIdle { vm.db.save(t);vm.push(Screen.ROUTE,t.id) }
        awaitLabel("Periksa jalur")
        press(text("Periksa jalur").performScrollTo())
        ui.waitUntil(25000) {
            ui.onAllNodesWithText("Tanda di sekitar jalur",substring=true,ignoreCase=true).fetchSemanticsNodes().isNotEmpty()
        }
        ui.onNodeWithText("Tanda di sekitar jalur",substring=true,ignoreCase=true).performScrollTo()
        screen("pemeriksaan-jalur")
        press(text("Salin peta ke kertas").performScrollTo())
        press(icon("Kunci dan hadapkan utara"))
        text("Utara di atas").assertIsDisplayed()
        press(icon("Buka kunci peta"))
        press(icon("Tutup peta kertas"))
        ui.runOnIdle { vm.duplicate=DuplicateRoute(t.copy(id="different"),t,"") }
        awaitLabel("Jalur sudah ada")
        press(text("Gunakan jalur lama"))
        assertEquals(listOf(t),vm.db.data.trails)
        assertEquals(t.id,vm.dest.id)
    }

    @Test fun newReportPanelsAndPrivateExportAreReadOnly() {
        val vm=start()
        val t=hillTrail()
        val stamp=1700000000000L
        val hike=Hike("Trek simulasi",trail=t.id,started=stamp,end=stamp+300000L,length=3000.0)
        val other=hike.copy(id="second",name="Kedua",length=2000.0)
        val pins=listOf(Pin("Tempat rehat",t.points.first(),hike=hike.id))
        val data=Library(hikes=listOf(hike,other),trails=listOf(t),pins=pins)
        val rows=data.hikes.flatMap { h -> t.points.take(24).mapIndexed { i,p ->
            Sample(hike=h.id,lat=p.lat,lon=p.lon,altitude=p.ele,time=stamp+i*8000,accuracy=6.0,
                reason=if (i==7) "Diam" else "",start=i==0)
        }}
        runBlocking { vm.db.replace(data,rows) }
        ui.runOnIdle { vm.push(Screen.REPORT,hike.id) }
        awaitLabel("Analisis rekaman")
        press(text("Analisis rekaman").performScrollTo())
        ui.onNodeWithText("tanpa filter gerak",substring=true).performScrollTo()
        ui.waitForIdle()
        press(text("25 m"))
        screen("laporan-gps")
        text("Analisis rekaman").performScrollTo()
        ui.waitForIdle()
        press(text("Per hari"))
        ui.waitUntil(12000) { ui.onAllNodesWithText("Zona jam HP",substring=true).fetchSemanticsNodes().isNotEmpty() }
        press(text("Dua jejak"))
        press(text("Pilih rekaman").performScrollTo())
        press(ui.onNodeWithText("Kedua • ",substring=true))
        ui.waitUntil(15000) { ui.onAllNodesWithContentDescription("Putar dua jejak").fetchSemanticsNodes().isNotEmpty() }
        icon("Putar dua jejak").performScrollTo()
        ui.waitForIdle()
        waitForMap()
        ui.mainClock.autoAdvance=false
        try {
            icon("Putar dua jejak").performSemanticsAction(SemanticsActions.OnClick)
            ui.waitForIdle()
            repeat(5) { ui.mainClock.advanceTimeByFrame(); ui.waitForIdle() }
            ui.mainClock.advanceTimeBy(1600)
            ui.waitForIdle()
            screen("dua-jejak-aktif")
            icon("Jeda dua jejak").performSemanticsAction(SemanticsActions.OnClick)
        } finally { ui.mainClock.autoAdvance=true }
        ui.onNodeWithText("Selisih jarak",substring=true).performScrollTo()
        screen("dua-jejak")
        press(text("Ekspor GPX tersamar").performScrollTo())
        text("Sembunyikan ujung jalur").assertIsDisplayed()
        press(text("Pratinjau & zona tambahan").performScrollTo())
        icon("Peta zona privasi").performScrollTo().assertIsDisplayed().performTouchInput { click(center) }
        ui.mainClock.advanceTimeBy(750)
        awaitLabel("Zona tambahan • 1/4")
        press(text("Batalkan zona terakhir").performScrollTo())
        text("Zona tambahan • 1/4").assertDoesNotExist()
        press(text("Batal"))
        assertEquals(hike,vm.db.data.hikes.first { it.id==hike.id })
        assertEquals(t,vm.db.data.trail(t.id))
    }

    @Test fun automaticRowsAndQuarterSpeedRemainReachable() {
        val vm=start()
        val t=hillTrail()
        ui.runOnIdle { vm.db.save(t);vm.push(Screen.EXPLORE,t.id) }
        awaitLabel("Profil")
        waitForMap()
        press(text("Ruas"))
        press(text("Antarpos").performScrollTo())
        ui.waitUntil(10000) { ui.onAllNodesWithText("Batas di pos",substring=true).fetchSemanticsNodes().isNotEmpty() }
        press(text("Lereng").performScrollTo())
        ui.waitUntil(10000) { ui.onAllNodesWithText("Perubahan lereng",substring=true).fetchSemanticsNodes().isNotEmpty() }
        press(text("Profil"))
        press(icon("Kecepatan putar"))
        press(text("0,25×"))
        text("0,25×").assertIsDisplayed()
        screen("profil-warna")
    }

    @Test fun activeTabsInBothThemesAndPerformanceSummarySurviveNavigation() {
        val vm=start()
        for ((i,label) in listOf("Beranda","Peta","Peralatan","Rekam","Saya").withIndex()) {
            val active = ui.onNode(hasText(label) and isSelectable())
            if(i>0) press(active)
            active.assertIsSelected()
            ui.onAllNodes(isSelected() and isSelectable()).assertCountEquals(1)
            if (i==1) waitForMap()
            screen("tab-$i")
        }
        ui.runOnIdle { vm.db.editProfile { it.copy(theme=3) } }
        ui.mainClock.advanceTimeBy(250)
        ui.onNode(hasText("Saya") and isSelectable()).assertIsSelected()
        screen("tab-malam")
        press(text("Diagnostik perangkat").performScrollTo())
        press(text("Mulai pengukuran").performScrollTo())
        press(text("Buka peta untuk diukur").performScrollTo())
        waitForMap(night=true)
        ui.runOnIdle {
            val m=requireNotNull(vm.meter)
            repeat(25) { m.window(MapTask.MAP).record(12_000_000L,16_000_000L,0L,0,60000000) }
            vm.back()
        }
        press(text("Hentikan pengukuran").performScrollTo())
        assertFalse(vm.meter!!.running)
        ui.onNodeWithText("P95 12",substring=true).performScrollTo().assertIsDisplayed()
        text("Bersihkan hasil tampilan").performScrollTo()
        screen("ukur-peta")
        press(text("Bersihkan hasil tampilan"))
        assertNull(vm.meter)
    }

    @Test fun probeShowsCorridorAtSummitAndCanBeTurnedOff() {
        val vm=start()
        ui.runOnIdle { vm.push(Screen.MAP,at=Geo(-7.454243,110.439688)) }
        press(icon("Lapisan peta"))
        press(text("Kerapatan elevasi").performScrollTo())
        press(text("Selesai"))
        awaitLabel("Koridor · ≈31 m")
        waitForMap()
        icon("Pusat kisi elevasi").assertIsDisplayed()
        screen("kisi-peta")
        press(text("Koridor · ≈31 m"))
        screen("kisi-detail")
        press(text("Sembunyikan"))
        icon("Pusat kisi elevasi").assertDoesNotExist()
        assertFalse(vm.db.data.profile.densityProbe)
    }

    @Test fun energyAndCoverPanelsKeepTheOriginalReadings() {
        val vm=start()
        val start=1700000000000L
        val h=Hike("Pengujian sinyal",started=start,end=start+2_400_000,
            skyChanges=listOf(SkyChange(start,1),SkyChange(start+40000,2)),
            powerLog=mapOf(0 to DrawLog(1_200_000,500_000,3,1_200_000,140000),2 to DrawLog(720_000,240_000,2,720_000,95000)))
        val rows=List(20) { i ->
            Sample(hike=h.id,lat=-7.45+i*.0001,lon=110.4,altitude=null,time=start+i*4000,
                reason=if (i<4) "Diam" else "",speed=if (i<4) 0.0 else 1.2,accuracy=if (i<10) 7.0 else 32.0)
        }
        runBlocking { vm.db.replace(Library(hikes=listOf(h)),rows) }
        ui.runOnIdle { vm.push(Screen.REPORT,h.id) }
        awaitLabel("Analisis rekaman")
        press(text("Analisis rekaman").performScrollTo())
        ui.onNodeWithText("tanpa filter gerak",substring=true).performScrollTo()
        ui.waitForIdle()
        screen("pilih-sinyal")
        press(text("Sinyal & daya"))
        awaitLabel("Tertutup • 10/10 posisi layak")
        text("Tertutup • 10/10 posisi layak").performScrollTo()
        screen("sinyal-perjalanan")
        ui.onNodeWithText("Konsumsi seluruh HP",substring=true).performScrollTo().assertIsDisplayed()
        screen("baterai-sinyal")
        assertEquals(h,vm.db.data.hikes.single())
        assertEquals(rows,runBlocking { vm.db.points(h.id,true) }.map { it.copy(seq=0) })
    }

    @Test fun calibrationUsesOnlySyntheticReceiverAndStoresNoCoordinates() {
        val vm=start()
        val app=ui.activity.application
        val manager=ui.activity.getSystemService(android.location.LocationManager::class.java)
        val provider=android.location.LocationManager.GPS_PROVIDER
        val simulated=org.robolectric.Shadows.shadowOf(manager)
        ui.runOnIdle {
            org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_COARSE_LOCATION,
                android.Manifest.permission.ACCESS_FINE_LOCATION)
            simulated.setProviderEnabled(provider,true)
            vm.push(Screen.DEVICE)
        }
        press(text("Baca posisi sekarang").performScrollTo())
        awaitLabel("Mulai uji 60 detik")
        press(text("Mulai uji 60 detik").performScrollTo())
        val epoch=android.os.SystemClock.elapsedRealtime()
        repeat(70) { i ->
            if (android.os.SystemClock.elapsedRealtime()-epoch<60500) {
                ui.runOnUiThread {
                    org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(1020))
                    simulated.simulateLocation(android.location.Location(provider).apply {
                        latitude=-7.45+i%3*.00003
                        longitude=110.44
                        accuracy=12f
                        time=now()
                        elapsedRealtimeNanos=android.os.SystemClock.elapsedRealtimeNanos()
                    })
                }
                ui.mainClock.advanceTimeBy(40)
            }
        }
        ui.mainClock.advanceTimeBy(1500)
        ui.waitUntil(6000) { vm.db.data.profile.fieldChecks.isNotEmpty() }
        val result=vm.db.data.profile.fieldChecks.getValue(1)
        assertTrue(result.secondsWithFix>=20)
        assertNotNull(result.cameraFloor)
        val apply = ui.onNodeWithText("Pakai peredam kamera",substring=true)
        apply.performScrollTo()
        screen("uji-kanopi")
        press(apply)
        assertTrue(vm.db.data.profile.cameraFloor in 2..10)
        press(ui.onNodeWithText("Pulihkan kamera otomatis",substring=true).performScrollTo())
        assertEquals(0,vm.db.data.profile.cameraFloor)
        assertTrue(vm.db.data.hikes.isEmpty() && vm.db.data.pins.isEmpty())
        press(text("Hapus ringkasan uji").performScrollTo())
        press(text("Hapus"))
        assertTrue(vm.db.data.profile.fieldChecks.isEmpty())
        text("LANGIT DAN SINYAL").performScrollTo().assertIsDisplayed()
        screen("gps-grafik")
    }

    @Test fun gps43SkyAndSignalFollowTheReceiverAndClearWhenItStops() {
        val vm=start()
        val ctx=ui.activity
        val manager=ctx.getSystemService(android.location.LocationManager::class.java)
        val provider=android.location.LocationManager.GPS_PROVIDER
        val sim=org.robolectric.Shadows.shadowOf(manager)
        ui.runOnIdle {
            org.robolectric.Shadows.shadowOf(ctx.application).grantPermissions(
                android.Manifest.permission.ACCESS_COARSE_LOCATION,android.Manifest.permission.ACCESS_FINE_LOCATION)
            sim.setProviderEnabled(provider,true)
            vm.push(Screen.DEVICE)
        }
        press(text("Baca posisi sekarang").performScrollTo())
        awaitLabel("LANGIT DAN SINYAL")
        text("LANGIT DAN SINYAL").performScrollTo().assertIsDisplayed()
        repeat(38) { i ->
            ui.runOnUiThread {
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(1010))
                val sky=android.location.GnssStatus.Builder()
                for(n in 0..12) {
                    val cn=if(i in 16..22) 18f+n%4 else 26f+(n+i)%16
                    sky.addSatellite(1,1+n,cn,(14+n*41%72).toFloat(),(12+n*137%360).toFloat(),
                        true,true,n<9,false,0f,false,0f)
                }
                // Two carrier bands from one satellite must count only once.
                sky.addSatellite(1,1,12f,14f,12f,true,true,false,false,0f,false,0f)
                sim.simulateGnssStatus(sky.build())
                sim.simulateLocation(android.location.Location(provider).apply {
                    latitude=-7.45
                    longitude=110.44
                    accuracy=if(i in 16..22) 20f+(i-16) else 5f+i%3
                    time=now()
                    elapsedRealtimeNanos=android.os.SystemClock.elapsedRealtimeNanos()
                })
            }
            ui.mainClock.advanceTimeBy(40)
        }
        awaitLabel("C/N₀ median")
        icon("Diagram satelit. 9 dari 13 satelit dipakai.").performScrollTo()
        ui.onNodeWithText("titik akurasi HP",substring=true).performScrollTo().assertIsDisplayed()
        icon("Diagram satelit. 9 dari 13 satelit dipakai.").assertIsDisplayed()
        screen("gps-langit")
        ui.runOnIdle {sim.simulateGnssStatusStopped()}
        awaitLabel("Menunggu data satelit dari ponsel.")
        text("C/N₀ median").assertDoesNotExist()
        assertTrue(vm.db.data.hikes.isEmpty() && vm.db.data.pins.isEmpty())
    }

    @Test fun playInTerrainKeepsMovingDuringPanAndRefocusesInFullscreen() {
        val vm=start()
        val trail=hillTrail()
        ui.runOnIdle { vm.db.save(trail); vm.push(Screen.TERRAIN,trail.id,trail.name) }
        waitForTerrain()
        press(icon("Layar penuh"))
        waitForTerrain()
        awaitLabel("Putar jalur 3D")
        ui.mainClock.autoAdvance=false
        fun advance(ms:Long=96) { ui.waitForIdle(); ui.mainClock.advanceTimeBy(ms); ui.waitForIdle() }
        fun tap(label:String) {
            icon(label).assertIsDisplayed().performSemanticsAction(SemanticsActions.OnClick)
            advance()
        }
        fun progress()=ui.onNodeWithText(" m / ",substring=true).fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.Text].first().text
        try {
            tap("Putar 3D")
            ui.waitUntil(20000) {
                advance(120)
                ui.onAllNodesWithText(" m / ",substring=true).fetchSemanticsNodes().isNotEmpty() && !progress().startsWith("0 m")
            }
            advance(700)
            screen("putar-3d")
            icon("Lepas kamera 3D").assertIsDisplayed()
            ui.onRoot().performTouchInput {
                down(center)
                for (i in 1..10) moveTo(center+androidx.compose.ui.geometry.Offset(5f*i,-3f*i),24)
                up()
            }
            repeat(4) { advance(32) }
            screen("lepas-3d")
            icon("Ikuti indikator 3D").assertIsDisplayed()
            val before=progress()
            advance(950)
            assertNotEquals(before,progress())
            screen("bebas-3d")
            tap("Ikuti indikator 3D")
            icon("Ikuti indikator 3D").assertDoesNotExist()
            tap("Lepas kamera 3D")
            tap("Ikuti indikator 3D")
            icon("Jeda 3D").assertIsDisplayed()
            tap("Jeda 3D")
        } finally { ui.mainClock.autoAdvance=true }
        waitForTerrain()
        screen("jeda-3d")
        press(icon("Keluar layar penuh"))
        icon("Posisi simulasi 3D").performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { it(.8f) }
        waitForTerrain()
        icon("Putar 3D").assertIsDisplayed()
        assertEquals(trail,vm.db.data.trail(trail.id))
        assertTrue(vm.db.data.hikes.isEmpty())
    }

    @Test fun featureFinderFiltersSelectsAPlanAndPreservesSearchOnReturn() {
        val vm=start()
        val trail=hillTrail()
        val plan=Plan("Pendakian uji",trail=trail.id,notes="Privat",emergency="Pribadi")
        val db=Library(trails=listOf(trail),plans=listOf(plan))
        runBlocking { vm.db.replace(db,emptyList()) }
        press(text("Cari fitur"))
        screen("cari-fitur")
        val search=ui.onNode(hasSetTextAction())
        search.performTextInput("kartu kontak")
        press(text("Kartu untuk kontak"))
        press(text(plan.name))
        text("Batas memberi kabar").performScrollTo().assertIsDisplayed()
        screen("kartu-kontak")
        press(icon("Kembali"))
        text("Kartu untuk kontak").assertIsDisplayed()
        search.performTextReplacement("antarpenanda")
        press(text("Jarak antarpenanda air"))
        press(text(trail.name))
        ui.waitUntil(25000) { ui.onAllNodesWithText("RUAS TERPANJANG").fetchSemanticsNodes().isNotEmpty() }
        text("RUAS TERPANJANG").performScrollTo()
        screen("ruas-air")
        press(icon("Kembali"))
        search.performTextReplacement("gps")
        screen("cari-gps")
        search.performTextReplacement("plus code")
        press(text("Koordinat dan Plus Code"))
        ui.onNode(hasSetTextAction()).performTextInput("6PH57VP3+PR")
        press(text("Lihat di peta").performScrollTo())
        waitForMap(requireDetail=true)
        screen("batas-sel")
        assertEquals(20.0,ui.runOnIdle { findMap(ui.activity.window.decorView)!!.plane.zoom },0.001)
        assertEquals(db,vm.db.data)
    }

    @Test fun dashboardCanChangeFormatForOneModeAndResetIt() {
        val vm=start()
        ui.runOnIdle { vm.push(Screen.SETTINGS) }
        press(text("Atur tiga angka utama").performScrollTo())
        press(text("Fokus"))
        press(text("Simpan"))
        val profile=vm.db.data.profile
        assertEquals(2,profile.layoutFor(profile.mode).format)
        assertEquals(0,profile.layoutFor(0).format)
        press(text("Atur tiga angka utama").performScrollTo())
        press(text("Kembali ke bawaan").performScrollTo())
        press(text("Simpan"))
        assertEquals(DashboardLayout(),vm.db.data.profile.layoutFor(profile.mode))
    }

    private fun checkFocusDashboard(frame: String) {
        val vm=start()
        val h=Hike("SIMULASI • Dasbor",mode=1,length=6412.0,activeTime=6500000)
        val profile=Profile(trackingScreen=1,dashboards=mapOf(1 to DashboardLayout(listOf(1,0,8),2)))
        runBlocking { vm.db.replace(Library(profile=profile,hikes=listOf(h)),emptyList()) }
        ui.runOnIdle {
            vm.db.recording.value=true
            vm.db.live.value=Live(battery=76)
            vm.root(Screen.TRACK)
        }
        try {
            ui.waitForIdle()
            screen(frame)
            text("Jeda").assertIsDisplayed().assertIsEnabled()
            icon("Akhiri rekaman").assertIsDisplayed().assertIsEnabled()
            icon("Darurat").assertIsDisplayed()
        } finally {
            ui.runOnIdle {
                vm.db.recording.value=false
                vm.db.updateHike(h.id) { it.copy(end=now()) }
                vm.db.live.value=Live()
                vm.root(Screen.HOME)
            }
            runBlocking { vm.db.flush() }
        }
    }

    @Test @Config(sdk=[34],qualifiers="w740dp-h360dp-land-mdpi")
    fun shortDashboardKeepsSafetyControls() = checkFocusDashboard("dasbor-land")

    @Test @Config(sdk=[34],qualifiers="w320dp-h568dp-port-mdpi")
    fun compactDashboardKeepsSafetyControls() = checkFocusDashboard("dasbor-kecil")
    private fun showFeature(vm:Hub,code:String,key:String="") {
        ui.runOnIdle {vm.stack.add(searchFeatures(code).single().destination(key,vm.mapCenter))}
        ui.waitForIdle()
    }

    @Test fun andong43ShowsTheReferenceSeparateFromTheMeasuredProfile() {
        val vm=start()
        ui.waitUntil(20000) { vm.db.peaks.value.any { it.referenceHeight!=null } }
        val peaks=vm.db.peaks.value
        val target=peaks.single { it.referenceHeight!=null }
        assertTrue(target.matches("Andong Magelang"))
        assertTrue(peaks.count { it.name==target.name }>=2)
        ui.runOnIdle { vm.push(Screen.PEAK,target.key) }
        awaitLabel("Rujukan puncak")
        text("Rujukan puncak").performScrollTo().assertIsDisplayed()
        text("Est. medan").assertExists()
        awaitLabel(meters(requireNotNull(vm.db.terrain?.elevation(target.at))))
        screen("tujuan-andong")
    }

    @Test fun gps43ReportAllowsRawExportWhenNoPointWasAccepted() {
        val vm=start()
        val t=1_700_000_000_000L
        val h=Hike("Uji penerimaan",started=t,end=t+25_000L,activeTime=25_000L)
        val rows=List(4) { i -> Sample(hike=h.id,lat=-7.0,lon=109.0,altitude=null,time=t+i*6000L,
            accuracy=62.0,reason="Akurasi rendah",start=true) }
        runBlocking { vm.db.replace(Library(hikes=listOf(h)),rows) }
        ui.runOnIdle { vm.push(Screen.REPORT,h.id) }
        awaitLabel("Ekspor data GPS mentah CSV")
        ui.onNodeWithText("Semua bacaan tersaring",substring=true).performScrollTo().assertIsDisplayed()
        text("Ekspor data GPS mentah CSV").performScrollTo().assertIsDisplayed()
        text("Simpan GPX").assertDoesNotExist()
        text("Jelajahi rekaman").assertDoesNotExist()
        ui.onNodeWithText("CSV berisi koordinat",substring=true).performScrollTo().assertIsDisplayed()
        screen("gps-tersaring")
        assertEquals(rows,runBlocking { vm.db.points(h.id,true) }.map { it.copy(seq=0) })
    }

    @Test fun andong43ReportExplainsGapsAndComparesTheMapWithoutSavingOverHistory() {
        val vm=start()
        val t=1_700_000_000_000L
        val hike=Hike("Contoh pemeriksaan",started=t,end=t+191_000L,length=180.0,activeTime=191_000L,
            moving=191_000L,up=20.0,top=1700.0,bottom=1680.0)
        val summit=Geo(-7.388670,110.371554)
        val sample=List(21) { i->
            val at=if(i==0) summit else requireNotNull(projectPoint(summit,252.0,9.0*(if(i==2)1 else i)))
            Sample(hike=hike.id,lat=at.lat,lon=at.lon,altitude=1680.0+i,
                time=t+if(i==0)0 else 1000L+10_000L*(i-1),accuracy=if(i==0)8.0 else 4.0,
                reason=if(i==2)"Diam" else "",start=i==0)
        }
        runBlocking { vm.db.replace(Library(hikes=listOf(hike)),sample) }
        ui.runOnIdle { vm.push(Screen.REPORT,hike.id) }
        awaitLabel("Laju stabil")
        waitForMap(null)
        press(text("Rincian waktu dan laju").performScrollTo())
        ui.onNodeWithText("Jeda / celah adalah total",substring=true).performScrollTo().assertIsDisplayed()
        text("Saat aktif").performScrollTo().assertIsDisplayed()
        screen("jejak-waktu")
        press(text("Tutup rincian waktu").performScrollTo())
        // Scroll the vertical report before targeting its horizontal speed tabs.
        text("Lihat titik mentah di peta").performScrollTo().assertIsDisplayed()
        press(text("Antartitik").performScrollTo())
        ui.onNodeWithText("Setiap pasangan titik",substring=true).assertExists()
        press(text("Laju stabil").performScrollTo())
        ui.onNodeWithText("Dihitung dari jejak",substring=true).performScrollTo().assertIsDisplayed()
        text("Lihat titik mentah di peta").performScrollTo().assertIsDisplayed()
        screen("jejak-laju")
        press(text("Analisis rekaman").performScrollTo())
        awaitLabel("SELA TERLAMA DALAM SATU SEGMEN")
        ui.onNodeWithText("Laju awal ",substring=true).performScrollTo().assertIsDisplayed()
        press(text("Bandingkan dengan setapak peta").performScrollTo())
        awaitLabel("SELISIH DENGAN SETAPAK")
        val extreme=ui.onNodeWithText("Tinjau selisih terbesar",substring=true)
        extreme.performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Selisih dapat berasal",substring=true).performScrollTo().assertIsDisplayed()
        screen("jejak-setapak")
        press(extreme)
        waitForMap(null)
        assertEquals(Screen.MAP,vm.dest.page)
        screen("jejak-tinjau")
        assertEquals(hike.id,vm.dest.id)
        assertNotNull(vm.dest.at)
        assertEquals(hike,vm.db.data.history.single())
        assertEquals(sample,runBlocking { vm.db.points(hike.id,true) }.map { it.copy(seq=0) })
    }

    @Test fun map43ResumeKeepsTheDrawnFrameAndItsViewport() {
        val vm=start()
        val here=Geo(-7.453,110.442)
        ui.runOnIdle {vm.push(Screen.MAP,at=here)}
        val map=ui.runOnIdle { requireNotNull(findMap(ui.activity.window.decorView)) }
        ui.runOnIdle {map.restore(here,15.3,42.0)}
        waitForMap(null,requireTrail=true)
        val before=ui.runOnIdle {map.plane}
        ui.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        ui.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        waitForMap(null,requireTrail=true)
        val resumed=ui.runOnIdle {requireNotNull(findMap(ui.activity.window.decorView))}
        assertEquals(before,resumed.plane)
        screen("peta-kembali")
    }

    @Test fun tour43SwipeOnSpeedDoesNotStealFreePans() {
        val vm=start()
        val trail=hillTrail()
        ui.runOnIdle {vm.db.save(trail);vm.push(Screen.EXPLORE,trail.id)}
        awaitLabel("Profil")
        waitForMap()
        press(icon("Layar penuh"))
        val map=ui.runOnIdle {requireNotNull(findMap(ui.activity.window.decorView))}
        fun swipeControl(direction:Int) {
            val speed=icon("Kecepatan putar").assertIsDisplayed()
            speed.performTouchInput {
                swipe(center,center+androidx.compose.ui.geometry.Offset(direction*58f,0f),270)
            }
            // The touch-up and the subsequent recomposition are separate frames.
            ui.waitForIdle()
            repeat(7) { ui.mainClock.advanceTimeByFrame(); ui.waitForIdle() }
        }
        ui.mainClock.autoAdvance=false
        try {
            swipeControl(1)
            icon("Jeda simulasi").assertIsDisplayed()
            ui.mainClock.advanceTimeBy(1500)
            val before=ui.runOnIdle {requireNotNull(map.displayedSample).along}
            assertTrue(before>0.0)
            swipeControl(-1)
            icon("Jeda simulasi").assertIsDisplayed()
            val after=ui.runOnIdle { requireNotNull(map.displayedSample).along }
            assertTrue("Rewind should move back from $before to an earlier position, got $after",after<before)
            swipeControl(1)
            icon("Simulasikan jalur").assertIsDisplayed()
        } finally {ui.mainClock.autoAdvance=true}
        assertEquals(trail,vm.db.data.trail(trail.id))
    }

    @Test fun dashboard43DragReordersValuesForJustTheSelectedMode() {
        val vm=start()
        val original=vm.db.data.profile
        val mode=original.mode
        val positions=original.layoutFor(mode).order
        ui.runOnIdle {vm.push(Screen.SETTINGS)}
        press(text("Atur tiga angka utama").performScrollTo())
        val row=icon("Urutan angka dasbor").performScrollTo()
        row.performTouchInput {
            swipe(androidx.compose.ui.geometry.Offset(width*.12f,center.y),
                androidx.compose.ui.geometry.Offset(width*.85f,center.y),490)
        }
        ui.waitForIdle()
        screen("dasbor-urutan")
        press(text("Simpan"))
        val expected=original.layoutFor(mode).copy(order=reordered(positions,0,2))
        assertEquals(expected,vm.db.data.profile.layoutFor(mode))
        assertEquals(original.copy(dashboards=original.dashboards+(mode to expected)),vm.db.data.profile)
    }

    @Test fun field43ControlsKeepLocationReachableAndRestoreWithOneTouch() {
        val vm=start()
        val original=vm.db.data.profile
        ui.runOnIdle { vm.push(Screen.SETTINGS) }
        press(text("Peta dan grafis"))
        fun pick(label:String,choice:String) {
            press(text(label).performScrollTo())
            press(text(choice))
        }
        pick("Sembunyikan setelah","5 detik")
        pick("Sisi tombol","Tangan kiri")
        pick("Tinggi tombol lokasi","Lebih tinggi")
        pick("Pintasan di atas penanda","Grafis")
        pick("Latar tombol dan status","Transparan")
        press(text("Kontrol"))
        text("KONTROL PETA").assertIsDisplayed()
        screen("kontrol-peta")
        press(text("Navigasi minimalis").performScrollTo())
        press(text("Kontras luar ruang").performScrollTo())
        press(text("Getaran tombol").performScrollTo())
        press(text("Utara saat berpindah tampilan").performScrollTo())
        val saved=vm.db.data.profile.field
        assertEquals(1,saved.hand)
        assertEquals(original.field.graphics.copy(minimal=true,feedback=true,outdoor=true,
            hideAfter=1,dock=2,shortcut=5,panel=2,keepNorth=true),saved.graphics)
        ui.runOnIdle { vm.root(Screen.MAP) }
        waitForMap(null)
        icon("Tampilkan alat peta").assertIsDisplayed()
        screen("peta-minimal")
        press(icon("Tampilkan alat peta"))
        icon("Grafis").assertIsDisplayed()
        screen("peta-tangan-kiri")
        ui.mainClock.advanceTimeBy(5250)
        icon("Tampilkan alat peta").assertIsDisplayed()
        press(icon("Tampilkan alat peta"))
        press(icon("Grafis"))
        text("KONTROL PETA").performScrollTo().assertIsDisplayed()
        assertEquals(saved,vm.db.data.profile.field)
    }

    @Test fun globe43SavePoseOrbitAndSelectRegionalDetail() {
        val vm=start()
        val prefs=ui.activity.getSharedPreferences("tourPositions",0)
        val before=vm.db.data
        ui.runOnIdle { vm.push(Screen.EARTH_VIEW) }
        waitEarth()
        press(icon("Panduan globe"))
        press(text("Relief di atas citra").performScrollTo())
        press(text("Simpan sudut pandang • 0/40").performScrollTo())
        ui.onNode(hasSetTextAction()).performTextReplacement("Pos pandang")
        press(text("Simpan"))
        press(text("Buka favorit • 1").performScrollTo())
        text("Pos pandang").performScrollTo().assertIsDisplayed()
        val saved=EarthFavorite.parse(checkNotNull(prefs.getString("earthSaved",null)))
        assertEquals("Pos pandang",saved?.name)
        screen("bumi-favorit")
        press(text("Atur jarak dan kemiringan kamera").performScrollTo())
        val sliders=ui.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
        sliders[0].performSemanticsAction(SemanticsActions.SetProgress) { it(8f) }
        sliders[1].performSemanticsAction(SemanticsActions.SetProgress) { it(38f) }
        waitEarth()
        ui.onNodeWithText("Kemiringan 38°",substring=true).assertIsDisplayed()
        screen("bumi-kamera")
        press(text("Tegak"))
        press(text("Selesai"))
        waitEarth()
        assertEquals(before,vm.db.data)
    }

    @Test fun globe43TwoMountainTourCanStopAndReturnToTheGlobe() {
        val vm=start()
        val before=vm.db.data
        ui.runOnIdle { vm.push(Screen.EARTH_VIEW) }
        waitEarth()
        press(icon("Panduan globe"))
        fun add(count:Int,area:String) {
            press(text("Tambah gunung • $count/8").performScrollTo())
            ui.onNode(hasSetTextAction()).performTextReplacement(area)
            press(text("Gunung $area").performScrollTo())
        }
        add(0,"Merbabu")
        add(1,"Rinjani")
        val takeOff=text("Terbang").performScrollTo()
        screen("bumi-pilihan")
        ui.mainClock.autoAdvance=false
        try {
            takeOff.performSemanticsAction(SemanticsActions.OnClick)
            ui.mainClock.advanceTimeBy(480)
            icon("Hentikan orbit").assertIsDisplayed()
            ui.onNodeWithText("1/2 • Gunung Merbabu").assertIsDisplayed()
            ui.mainClock.advanceTimeBy(7610)
            ui.onNodeWithText("2/2 • Gunung Rinjani").assertIsDisplayed()
            icon("Hentikan orbit").performSemanticsAction(SemanticsActions.OnClick)
            ui.mainClock.advanceTimeBy(80)
        } finally {ui.mainClock.autoAdvance=true}
        waitEarth()
        icon("Hentikan orbit").assertDoesNotExist()
        assertEquals(before,vm.db.data)
    }

    @Test fun terrain43CrossSectionAndSurfaceComparisonStayOnTheSameRoute() {
        val vm=start()
        val trail=hillTrail()
        ui.runOnIdle {vm.db.save(trail);vm.push(Screen.TERRAIN,trail.id,trail.name)}
        waitForTerrain()
        press(text("Bandingkan permukaan").performScrollTo())
        waitForTerrain()
        screen("medan-banding")
        press(text("Potongan melintang").performScrollTo())
        ui.waitUntil(18000) {
            ui.onAllNodesWithContentDescription("Profil melintang kiri ke kanan").fetchSemanticsNodes().isNotEmpty()
        }
        icon("Profil melintang kiri ke kanan").performScrollTo().performTouchInput {
            swipe(center,androidx.compose.ui.geometry.Offset(width*.83f,center.y),310)
        }
        ui.onNodeWithText("ke kanan",substring=true).performScrollTo().assertIsDisplayed()
        screen("medan-potongan")
        assertEquals(trail,vm.db.data.trail(trail.id))
    }

    @Test fun terrain43InspectARealSurfaceAndTryFourMoreCameras() {
        val vm=start()
        val trail=hillTrail()
        ui.runOnIdle {vm.db.save(trail);vm.push(Screen.TERRAIN,trail.id,trail.name)}
        waitForTerrain()
        press(text("Arah").performScrollTo())
        waitForTerrain()
        ui.onNodeWithText("Arah menurun",substring=true).assertExists()
        screen("medan-arah")
        icon("Relief 3D").performTouchInput { longClick(center) }
        awaitLabel("Titik medan")
        ui.onNodeWithText("jarak sampel",substring=true).assertExists()
        screen("medan-titik")
        press(text("Tutup"))
        press(text("Ketinggian").performScrollTo())
        waitForTerrain()
        for(name in extraCameras) {
            press(text(name).performScrollTo())
            waitForTerrain()
        }
        screen("medan-kamera")
        press(text("Bebas").performScrollTo())
        press(text("Kamera bebas • atur arah dan kemiringan").performScrollTo())
        icon("Arah pandang 3D").performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { it(90f) }
        text("Arah pandang • 90° T").performScrollTo().assertIsDisplayed()
        icon("Kemiringan kamera 3D").performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { it(45f) }
        text("Kemiringan kamera • 45°").performScrollTo().assertIsDisplayed()
        icon("Pembesaran kamera 3D").performScrollTo().assertIsDisplayed()
        text("Luruskan ke utara dan pusatkan").performScrollTo().assertIsDisplayed()
        screen("medan-bebas")
        assertEquals(trail,vm.db.data.trail(trail.id))
    }

    @Test fun tour43CanBookmarkAndLoopFromTransportWithoutEditingTheGpx() {
        val vm=start()
        val source=hillTrail()
        // A–B is explicitly scoped to one continuous recording. The full
        // fixture contains two separate segments and its summit is in #2.
        val trail=source.copy(points=source.points.take(RouteIndex(source.points).end(0)+1))
        ui.runOnIdle {vm.db.save(trail);vm.push(Screen.EXPLORE,trail.id)}
        awaitLabel("Profil")
        waitForMap(null)
        fun controls(){
            press(icon("Kecepatan putar"))
            press(text("Kendali tur"))
        }
        controls()
        press(text("Tur adaptif"))
        press(text("Simpan titik tur ini").performScrollTo())
        text("Lepas titik ini dari favorit").assertExists()
        screen("tur-kendali")
        press(ui.onNodeWithText("Tandai A • ",substring=true).performScrollTo())
        press(icon("Akhir jalur"))
        controls()
        ui.mainClock.autoAdvance=false
        try {
            press(text("Tandai B dan ulangi"))
            ui.mainClock.advanceTimeBy(660)
            icon("Jeda simulasi").assertIsDisplayed()
            press(icon("Jeda simulasi"))
            ui.mainClock.advanceTimeBy(180)
        } finally { ui.mainClock.autoAdvance=true }
        controls()
        text("Akhiri ulang A–B").assertExists()
        screen("tur-ulangi")
        press(text("Akhiri ulang A–B"))
        assertEquals(trail,vm.db.data.trail(trail.id))
    }

    private fun waitEarth() {
        ui.mainClock.advanceTimeBy(1750)
        val condition=SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.StateDescription,"Citra siap")
        ui.waitUntil(25000) {ui.onAllNodes(condition).fetchSemanticsNodes().isNotEmpty()}
        ui.waitForIdle()
        icon("Globe interaktif").assertIsDisplayed()
    }

    @Test fun graphicChoicesPersistAndResetWithoutChangingOtherSettings() {
        val vm=start()
        val before=vm.db.data
        ui.runOnIdle { vm.push(Screen.SETTINGS) }
        press(text("Peta dan grafis"))
        screen("grafis")
        fun select(label:String,choice:String) {
            press(text(label).performScrollTo())
            press(text(choice))
        }
        select("Kualitas grafis","HD")
        select("Batas animasi","30 FPS")
        select("Detail medan","Tinggi")
        select("Bayangan lereng","Detail")
        press(text("Cahaya mengikuti waktu").performScrollTo())
        select("Kamera awal","Sinematik")
        select("Kecepatan awal","0,25×")
        press(text("Kembali mengikuti").performScrollTo())
        press(text("Buka peta layar penuh").performScrollTo())
        val applied=Graphics(quality=3,fps=1,terrain=2,shadow=2,sun=true,camera=4,rate=5,autoFollow=true,full=true)
        assertEquals(applied,vm.db.data.profile.field.graphics)
        screen("grafis-tur")
        press(text("Mulai pengukuran").performScrollTo())
        assertTrue(vm.meter?.running==true)
        press(text("Hentikan pengukuran").performScrollTo())
        assertTrue(vm.meter?.running==false)
        press(icon("Kembali"))
        ui.runOnIdle { vm.root(Screen.MAP) }
        ui.waitForIdle()
        icon("Keluar layar penuh").assertIsDisplayed()
        press(icon("Keluar layar penuh"))
        press(icon("Lapisan peta"))
        press(text("Peta dan grafis"))
        assertEquals(applied,vm.db.data.profile.field.graphics)
        press(text("Pulihkan pengaturan grafis").performScrollTo())
        assertEquals(before,vm.db.data)
    }

    @Test fun globeGpsCanDetachAndRecenterWithoutCreatingATrack() {
        val vm=start()
        val manager=ui.activity.getSystemService(android.location.LocationManager::class.java)
        val provider=android.location.LocationManager.GPS_PROVIDER
        val simulation=org.robolectric.Shadows.shadowOf(manager)
        ui.runOnIdle {
            org.robolectric.Shadows.shadowOf(ui.activity.application).grantPermissions(
                android.Manifest.permission.ACCESS_COARSE_LOCATION,android.Manifest.permission.ACCESS_FINE_LOCATION)
            simulation.setProviderEnabled(provider,true)
            vm.push(Screen.EARTH_VIEW)
        }
        waitEarth()
        press(icon("Lokasi saya di Bumi"))
        ui.runOnIdle {
            simulation.simulateLocation(android.location.Location(provider).apply {
                latitude = -7.454243;longitude = 110.439688
                accuracy=8f;time=now();elapsedRealtimeNanos=android.os.SystemClock.elapsedRealtimeNanos()
            })
        }
        waitEarth()
        ui.onNodeWithText("GPS ±8",substring=true).assertIsDisplayed()
        text("Gunung Merbabu").assertIsDisplayed()
        screen("bumi-gps")
        icon("Globe interaktif").performTouchInput {
            swipe(center,center+androidx.compose.ui.geometry.Offset(140f,30f),230)
        }
        waitEarth()
        ui.onNodeWithText("Jelajah bebas",substring=true).assertIsDisplayed()
        press(icon("Lokasi saya di Bumi"))
        waitEarth()
        ui.onNodeWithText("Ikuti lokasi",substring=true).assertIsDisplayed()
        press(text("Peta 2D"))
        assertTrue(distance(Geo(-7.454243,110.439688),requireNotNull(vm.dest.at))<1)
        assertTrue(vm.db.data.hikes.isEmpty())
    }

    @Test fun earthGlobeSelectsMountainSwitchesToPhotoAndKeepsSettings() {
        val vm=start()
        val old=vm.db.data
        ui.runOnIdle {vm.root(Screen.MAP)}
        press(icon("Jelajahi Bumi"))
        waitEarth()
        screen("bumi-globe")
        press(text("Indonesia"))
        waitEarth()
        screen("bumi-indonesia")
        press(text("Merbabu"))
        waitEarth()
        text("Gunung Merbabu").assertIsDisplayed()
        screen("bumi-merbabu")
        press(text("Peta 2D"))
        val point=vm.dest.at!!
        assertTrue(distance(point,Geo(-7.454243,110.439688))<4)
        waitForMap(null)
        val renderer=ui.runOnIdle { requireNotNull(findMap(ui.activity.window.decorView)) }
        assertTrue(distance(point,renderer.centerPoint)<5)
        screen("bumi-hibrida")
        press(icon("Lapisan peta"))
        press(text("Satelit dan jalur").performScrollTo())
        press(text("Selesai"))
        waitForMap()
        assertEquals(old.profile,vm.db.data.profile)
        press(icon("Kembali"))
        waitEarth()
        text("Gunung Merbabu").assertIsDisplayed()
        press(text("Medan 3D"))
        waitForTerrain()
        screen("bumi-medan")
        press(icon("Layar penuh"))
        waitForTerrain()
        screen("bumi-medan-penuh")
        press(icon("Citra medan"))
        waitForTerrain()
        assertFalse(vm.db.data.profile.field.photoTerrain)
        press(icon("Citra medan"))
        waitForTerrain()
        assertEquals(old,vm.db.data)
    }

    @Test fun earthShowsFallbackReliefOnlyWhereAnElevationGridExists() {
        val vm=start()
        val p=Geo(-7.81,111.75)
        assertNull(vm.db.earth!!.area(p))
        ui.runOnIdle {vm.push(Screen.EARTH_VIEW,extra="dekat",at=p)}
        waitEarth()
        text("Relief • Blue Marble 2004").assertIsDisplayed()
        screen("bumi-relief")
        press(icon("Perbesar Bumi"))
        waitEarth()
        text("Relief • Blue Marble 2004").assertIsDisplayed()
        press(text("Peta 2D"))
        assertTrue(distance(vm.dest.at!!,p)<.01)
    }

    @Test fun earthFavoritesAreLocalReversibleAndOpenASelectedGpxTour() {
        val vm=start()
        val t=hillTrail()
        ui.runOnIdle {vm.db.save(t)}
        val before=vm.db.data
        press(text("Cari fitur"))
        ui.onNode(hasSetTextAction()).performTextInput("e-6")
        press(icon("Sematkan Tur GPX di Bumi"))
        press(text("Favorit"))
        text("Tur GPX di Bumi").assertIsDisplayed()
        screen("favorit-fitur")
        press(icon("Kembali"))
        text("Tur GPX di Bumi").assertIsDisplayed()
        screen("favorit-beranda")
        press(text("Tur GPX di Bumi"))
        press(text(t.name))
        waitEarth()
        icon("Putar tur").assertIsDisplayed()
        press(icon("Kembali"))
        press(text("Cari fitur"))
        press(text("Favorit"))
        press(icon("Lepas Tur GPX di Bumi"))
        assertEquals(before,vm.db.data)
    }

    @Test fun earthTripReviewShowsCrossChecksAndPreservesPlansAndInventory() {
        val vm=start()
        val t=hillTrail()
        val gear=Gear("Air termos","Air",unit="ml",stock=5000.0,consumable=true)
        val plan=Plan("Uji kesiapan",trail=t.id,date=today(),days=2,
            daily=mapOf(1 to DailyNeed(3.0)),choices=mapOf("Air" to Choice(gear=gear.id,unit="ml",quantity=2100.0)))
        val p=Pin("Sumber uji",t.points[6],"Sumber air",visits=listOf(SiteVisit(today(),"Kering")))
        val db=Library(gear=listOf(gear),plans=listOf(plan),trails=listOf(t),pins=listOf(p))
        runBlocking {vm.db.replace(db,emptyList())}
        ui.runOnIdle {vm.stack.add(Destination(Screen.PLAN,plan.id,tool="E07"))}
        awaitLabel("Bekal belum lengkap")
        text("Tinjau persiapan".uppercase()).performScrollTo().assertIsDisplayed()
        val amount=ui.onNodeWithText("Kurang 900",substring=true)
        amount.performScrollTo().assertIsDisplayed()
        screen("tinjau-persiapan")
        press(text("Sumber uji • Kering").performScrollTo())
        assertEquals(Screen.MAP,vm.dest.page)
        assertEquals(p.at,vm.dest.at)
        assertEquals(db,vm.db.data)
    }

    @Test fun receiverSummaryTracksAcceptedFixesAndDoesNotInviteStaleGuidance() {
        val vm=start()
        val db=vm.db
        val h=Hike("Uji tren",last=now())
        val at=Geo(-7.45,110.4)
        val w=FixWindow()
        var reading=FixInsight()
        listOf(7,5,5,34,61,27,19,14,14,16,13,9,7,6).forEachIndexed{ i,error->
            reading=w.read(at,error.toDouble(),(if(i<7)0 else 60000L)+i*1000L,3,error<40,false,"Berjalan",8,18)
        }
        ui.runOnIdle {
            db.save(h)
            db.recording.value=true
            db.live.value=Live(fix=at,accuracy=6.0,acceptedAt=android.os.SystemClock.elapsedRealtime(),
                status="Merekam",insight=reading,interval=30)
            vm.stack.add(Destination(Screen.TRACK,h.id,tool="H12"))
        }
        try {
            awaitLabel("Ketelitian membaik • 6 bacaan terakhir")
            text("14 BACAAN TERAKHIR").performScrollTo()
            text("Ketelitian membaik • 6 bacaan terakhir").performScrollTo().assertIsDisplayed()
            screen("gps-tren")
            ui.runOnIdle {db.live.value=db.live.value.copy(acceptedAt=null)}
            text("Ketelitian membaik • 6 bacaan terakhir").assertDoesNotExist()
            text("Posisi belum segar").performScrollTo().assertIsDisplayed()
        } finally {
            ui.runOnUiThread {
                db.recording.value=false
                db.updateHike(h.id){it.copy(end=now())}
                db.live.value=Live()
                vm.root(Screen.HOME)
            }
        }
    }

    @Test fun tour43PlaysAcrossMapTerrainAndGlobeUntilExplicitPause() {
        val vm=start()
        val trail=hillTrail()
        ui.runOnIdle { vm.db.save(trail);vm.push(Screen.EXPLORE,trail.id,routeCursor=20.5) }
        waitForMap()
        ui.mainClock.autoAdvance=false
        fun tick(ms:Long=100) {
            ui.waitForIdle()
            ui.mainClock.advanceTimeBy(ms)
            ui.waitForIdle()
        }
        fun expectIcon(label:String) {
            ui.waitUntil(24000) {
                tick()
                ui.onAllNodesWithContentDescription(label).fetchSemanticsNodes().isNotEmpty()
            }
            icon(label).assertIsDisplayed()
        }
        try {
            press(icon("Simulasikan jalur"))
            tick(700)
            press(icon("Ubah tampilan tur"))
            tick(350)
            press(text("Medan 3D"))
            expectIcon("Jeda 3D")
            val terrainAt=requireNotNull(vm.dest.routeCursor)
            assertTrue(terrainAt>20.5)
            tick(400)
            press(icon("Lihat di Bumi"))
            expectIcon("Jeda tur")
            assertTrue(requireNotNull(vm.dest.routeCursor)>=terrainAt)
            tick(500)
            press(text("Peta 2D"))
            expectIcon("Jeda simulasi")
            val back=requireNotNull(vm.dest.routeCursor)
            tick(800)
            press(icon("Jeda simulasi"))
            expectIcon("Simulasikan jalur")
            val map=ui.runOnIdle {requireNotNull(findMap(ui.activity.window.decorView))}
            assertTrue(ui.runOnIdle { requireNotNull(map.displayedSample).index }>back)
            press(icon("Ubah tampilan tur"))
            tick(350)
            press(text("Jelajahi Bumi"))
            expectIcon("Putar tur")
            assertNull(vm.dest.continueTour)
        } finally { ui.mainClock.autoAdvance=true }
        assertEquals(trail,vm.db.data.trail(trail.id))
    }

    @Test fun sameCursorSurvivesReturningFromGlobeAndSwitchingToTerrain() {
        val vm=start()
        val trail=hillTrail()
        ui.runOnIdle { vm.db.save(trail); vm.push(Screen.EXPLORE,trail.id,routeCursor=20.25) }
        waitForMap()
        press(icon("Ubah tampilan tur"))
        press(text("Jelajahi Bumi"))
        waitEarth()
        assertEquals(20.25,requireNotNull(vm.dest.routeCursor),1e-8)
        icon("Jarak tur Bumi").performSemanticsAction(SemanticsActions.SetProgress){it(.62f)}
        waitEarth()
        press(icon("Kecepatan putar"))
        press(text("Putar terbalik"))
        press(icon("Kecepatan putar"))
        press(text("0,1×").performScrollTo())
        val route=RouteIndex(trail.points)
        val target=route.at(route.distance*.62f)
        press(icon("Kembali"))
        waitForMap()
        val map=ui.runOnIdle { requireNotNull(findMap(ui.activity.window.decorView)) }
        assertEquals(target.index,requireNotNull(map.displayedSample).index,.0001)
        text("0,1×").assertIsDisplayed()
        press(icon("Ubah tampilan tur"))
        press(text("Medan 3D"))
        waitForTerrain()
        assertEquals(target.index,requireNotNull(vm.dest.routeCursor),.0001)
        assertTrue(vm.dest.backward)
        assertEquals(6,vm.dest.tourRate)
        press(icon("Jalur 2D"))
        waitForMap()
        val returned=ui.runOnIdle { requireNotNull(findMap(ui.activity.window.decorView)) }
        assertEquals(target.index,requireNotNull(returned.displayedSample).index,.0001)
        assertEquals(trail,vm.db.data.trail(trail.id))
    }

    @Test fun overviewAndFreeTerrainCanKeepPlayingWithoutAutoReturn() {
        val vm=start()
        val route=hillTrail()
        ui.runOnIdle {
            vm.db.save(route)
            vm.db.fieldEdit { it.copy(graphics=Graphics(autoFollow=true)) }
            vm.push(Screen.TERRAIN,route.id)
        }
        waitForTerrain()
        press(text("Seluruh GPX").performScrollTo())
        waitForTerrain()
        fun flight(ms:Long,returnToRoute:Boolean) {
            ui.mainClock.autoAdvance=false
            try {
                press(icon("Putar 3D"))
                ui.mainClock.advanceTimeBy(ms)
                icon("Ikuti indikator 3D").assertIsDisplayed()
                if (returnToRoute) {
                    press(icon("Ikuti indikator 3D"))
                    ui.mainClock.advanceTimeBy(420)
                    icon("Lepas kamera 3D").assertIsDisplayed()
                }
                press(icon("Jeda 3D"))
                ui.mainClock.advanceTimeBy(64)
            } finally { ui.mainClock.autoAdvance=true }
        }
        flight(440,false)
        waitForTerrain()
        screen("tur-ikhtisar")
        press(text("Bebas").performScrollTo())
        flight(8400,true)
        waitForTerrain()
        press(text("Sinematik").performScrollTo())
        waitForTerrain()
        screen("tur-sinematik")
        assertEquals(route,vm.db.data.trail(route.id))
    }

    @Test
    @Config(sdk=[34],qualifiers="w740dp-h360dp-land-mdpi")
    fun horizontalGlobeTourKeepsProgressAboveTheControls() {
        val vm=start()
        val route=hillTrail()
        ui.runOnIdle { vm.db.save(route);vm.push(Screen.EARTH_VIEW,route.id,"jalur") }
        waitEarth()
        press(text("Tur GPX"))
        waitEarth()
        val slider=icon("Jarak tur Bumi").assertIsDisplayed()
        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(.33f) }
        waitEarth()
        val globe=icon("Globe interaktif").fetchSemanticsNode().boundsInRoot
        val track=slider.fetchSemanticsNode().boundsInRoot
        assertTrue("Slider covers the cursor: $track",track.top>globe.center.y+20f)
        icon("Putar tur").assertIsDisplayed()
        icon("Lepas kamera tur").assertIsDisplayed()
        text("Medan 3D").assertIsDisplayed()
        screen("bumi-tur-mendatar")
        val initial=RouteIndex(route.points)
        press(text("Medan 3D"))
        waitForTerrain()
        assertEquals(initial.at(initial.distance*.33).index,requireNotNull(vm.dest.routeCursor),.0001)
    }

    @Test fun earthTourCanDetachWithoutPausingAndPickTheSame3dProgress() {
        val vm=start()
        val route=hillTrail()
        ui.runOnIdle {vm.db.save(route);vm.push(Screen.EARTH_VIEW,route.id,"jalur")}
        waitEarth()
        press(icon("Cakupan citra jalur"))
        awaitLabel("CAKUPAN JALUR")
        screen("bumi-cakupan")
        press(text("Mengerti"))
        awaitLabel("Tur GPX")
        press(text("Tur GPX"))
        waitEarth()
        icon("Jarak tur Bumi").performSemanticsAction(SemanticsActions.SetProgress){it(.2f)}
        waitEarth()
        screen("bumi-tur")
        ui.mainClock.autoAdvance=false
        try {
            press(icon("Putar tur"))
            ui.mainClock.advanceTimeBy(500)
            ui.waitForIdle()
            icon("Jeda tur").assertIsDisplayed()
            icon("Globe interaktif").performTouchInput {swipe(center,center+androidx.compose.ui.geometry.Offset(92f,14f),260)}
            ui.mainClock.advanceTimeBy(500)
            icon("Ikuti tur").assertIsDisplayed()
            icon("Jeda tur").assertIsDisplayed()
            press(icon("Ikuti tur"))
            ui.mainClock.advanceTimeBy(400)
            icon("Lepas kamera tur").assertIsDisplayed()
            press(icon("Jeda tur"))
            ui.mainClock.advanceTimeBy(260)
        } finally { ui.mainClock.autoAdvance=true }
        waitEarth()
        icon("Jarak tur Bumi").performSemanticsAction(SemanticsActions.SetProgress){it(.72f)}
        waitEarth()
        press(text("Medan 3D"))
        waitForTerrain()
        val index=RouteIndex(route.points)
        val expected=index.at(index.distance*.72)
        assertEquals(expected.index,vm.dest.routeCursor!!,.001)
        assertTrue(distance(vm.dest.at!!,expected.at)<1.0)
        assertEquals(route,vm.db.data.trail(route.id))
        assertTrue(vm.db.data.hikes.isEmpty())
    }

    @Test fun earthSearchFlyAndManualPinDoNotModifyTheTrail() {
        val vm=start()
        val trail=hillTrail()
        ui.runOnIdle {vm.db.save(trail);vm.push(Screen.EARTH_VIEW,trail.id,"jalur")}
        waitEarth()
        screen("bumi-gpx")
        press(text("Cari di Bumi"))
        text("Gunung, jalur, titik atau koordinat").performTextInput("Rinjani")
        press(text("Gunung Rinjani"))
        waitEarth()
        screen("bumi-rinjani")
        press(icon("Sembunyikan kontrol Bumi"))
        icon("Globe interaktif").performTouchInput {doubleClick(center)}
        waitEarth()
        screen("bumi-rinjani-dekat")
        press(icon("Tampilkan kontrol Bumi"))
        press(icon("Tandai pusat Bumi"))
        assertEquals(Screen.PIN,vm.dest.page)
        assertTrue(distance(Geo(-8.411727,116.458105),vm.dest.at!!)<100)
        assertTrue(vm.db.data.pins.isEmpty())
        assertEquals(trail,vm.db.data.trail(trail.id))
    }

    @Test
    @Config(sdk=[34],qualifiers="w740dp-h360dp-land-mdpi")
    fun earthLandscapeControlsAndSourceSurviveReturn() {
        val vm=start()
        ui.runOnIdle {vm.push(Screen.EARTH_VIEW)}
        waitEarth()
        screen("bumi-mendatar")
        press(text("Gunung"))
        text("Jelajahi Bumi").assertIsDisplayed()
        press(text("Gunung Rinjani"))
        waitEarth()
        press(text("Medan 3D"))
        waitForTerrain()
        screen("bumi-mendatar-3d")
        assertTrue(distance(vm.dest.at!!,Geo(-8.411727,116.458105))<10)
    }

    @Test fun releaseSplitScrubAlignsBothViewsAndKeepsSource() {
        val vm=start()
        val t=hillTrail()
        ui.runOnIdle {vm.db.save(t)}
        showFeature(vm,"H07",t.id)
        waitForTerrain()
        waitForMap()
        val map=ui.runOnIdle {requireNotNull(findMap(ui.activity.window.decorView))}
        press(text("Terbang").performScrollTo())
        waitForTerrain()
        icon("Posisi simulasi 3D").performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) {it(.55f)}
        waitForTerrain()
        val mark=ui.runOnIdle {requireNotNull(map.displayedSample)}
        assertTrue(mark.along>0.0)
        assertTrue(distance(mark.at,map.plane.center)<3)
        screen("v4-dua-peta")
        press(text("Sudut mata").performScrollTo())
        waitForTerrain()
        screen("v4-mata")
        press(text("Matahari & bayangan").performScrollTo())
        text("Tanggal simulasi").performScrollTo().assertIsDisplayed()
        waitForTerrain()
        screen("v4-cahaya")
        press(text("Terbang").performScrollTo())
        waitForTerrain()
        screen("v4-terbang")
        press(text("Potongan melintang").performScrollTo())
        ui.waitUntil(15000) {ui.onAllNodesWithText("Kiri dan kanan mengikuti",substring=true).fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithText("Kiri dan kanan mengikuti",substring=true).performScrollTo().assertIsDisplayed()
        screen("v4-melintang")
        press(icon("Kecepatan putar"))
        press(text("Ulangi otomatis"))
        assertEquals(t,vm.db.data.trail(t.id))
    }

    @Test fun releaseTrainingAndQrNeverSavePrivateInput() {
        val vm=start()
        val before=Library(profile=Profile(name="Contoh",medical="Data uji sensitif"))
        runBlocking {vm.db.replace(before,emptyList())}
        showFeature(vm,"H36")
        press(text("Melenceng"))
        waitForMap()
        press(text("Periksa titik terakhir sesuai GPX").performScrollTo())
        ui.onNodeWithText("Pilihan sesuai.",substring=true).performScrollTo().assertIsDisplayed()
        screen("v4-latihan")
        press(text("Daya rendah").performScrollTo())
        ui.onNodeWithText("Pilihan sesuai.",substring=true).assertDoesNotExist()
        showFeature(vm,"H34")
        text("Tampilkan QR").performScrollTo().assertIsNotEnabled()
        text("Catatan singkat").performScrollTo().performTextInput("Uji terbatas")
        press(text("Tampilkan QR").performScrollTo())
        icon("Kode QR darurat").performScrollTo().assertIsDisplayed()
        screen("v4-qr")
        press(text("Tutup QR").performScrollTo())
        assertEquals(before,vm.db.data)
    }

    @Test fun releaseVisitAndAlternateRouteCanBeSaved() {
        val vm=start()
        val t=hillTrail()
        val second=t.copy(id="b",name="Jalur alternatif")
        val p=Plan("Contoh",trail=t.id)
        val pin=Pin("Air uji",t.points.first(),"Sumber air")
        runBlocking {vm.db.replace(Library(trails=listOf(t,second),plans=listOf(p),pins=listOf(pin)),emptyList())}
        ui.runOnIdle {vm.push(Screen.PIN,pin.id)}
        press(text("Riwayat pengecekan").performScrollTo())
        press(text("Hasil pengamatan").performScrollTo())
        press(text("Kering"))
        press(text("Tambahkan ke catatan").performScrollTo())
        assertTrue(vm.db.data.pins.single().visits.isEmpty())
        screen("v4-pengamatan")
        press(text("Simpan titik").performScrollTo())
        assertEquals("Kering",vm.db.data.pins.single().lastVisit()?.status)
        showFeature(vm,"S03",p.id)
        press(text("Jalur keluar cadangan").performScrollTo())
        press(text(second.name))
        assertEquals(second.id,vm.db.data.plan(p.id)?.escapeTrail)
        assertEquals(t.id,vm.db.data.plan(p.id)?.trail)
        press(text("Pemeriksaan akhir").performScrollTo())
        text("Perangkat".uppercase()).performScrollTo().assertIsDisplayed()
        ui.mainClock.advanceTimeBy(4500L)
        ui.onNodeWithText("Tetap periksa izin",substring=true).performScrollTo()
        screen("v4-berangkat")
    }

    @Test fun releaseReminderFiresOnlyOnceAndLeavesOtherPlansAlone() {
        val vm=start()
        val at=now()+3600000L
        assertTrue("test timestamp must be positive: $at",at>0L)
        val a=Plan("Satu",contactAt=at)
        val b=Plan("Dua",contactAt=at+3600000)
        val c=Plan("Tiga",contactAt=at,contactDone=true)
        val db=Library(plans=listOf(a,b,c))
        runBlocking {
            vm.db.replace(db,emptyList())
            assertSame(vm.db,vm.db.ctx.store)
            assertSame(ui.activity.application,vm.getApplication<HaulaApp>())
            assertSame(vm.db,ui.activity.store)
            assertEquals(db.plans,vm.db.data.plans)
            assertEquals(0,checkContact(ui.activity.applicationContext,at-1))
            val before=vm.db.data.plans
            assertTrue("Alert was processed too early: ${before.map {it.contactAlerted}}",before.first().needsCheckIn(at))
            assertEquals("Check at $at • ${before.map { it.contactAt }} • ready ${vm.db.ready.value}",1,checkContact(ui.activity.applicationContext,at))
            assertEquals(0,checkContact(ui.activity.applicationContext,at+1))
        }
        assertTrue(vm.db.data.plan(a.id)!!.contactAlerted)
        assertEquals(b,vm.db.data.plan(b.id))
        assertEquals(c,vm.db.data.plan(c.id))
        assertEquals(b.contactAt,vm.db.data.plans.nextContact())
        showFeature(vm,"S07",a.id)
        press(text("Sudah memberi kabar").performScrollTo())
        press(text("Selesai"))
        assertTrue(vm.db.data.plan(a.id)!!.contactDone)
    }

    @Test fun releasePackAndRationsKeepInventoryAndPendingApproval() {
        val vm=start()
        val g=Gear("Air uji","Air",stock=6000.0,unit="ml",weight=1.0,consumable=true)
        val tent=Gear("Tenda uji","Tenda",weight=1800.0)
        val p=Plan("Uji logistik",camp=true,people=2,days=2,team=listOf(PartnerLoad("Rekan uji",2400.0)))
        val data=Library(plans=listOf(p),gear=listOf(g,tent))
        runBlocking {vm.db.replace(data,emptyList())}
        showFeature(vm,"H52",p.id)
        text("Air (liter)").performScrollTo().performTextInput("2")
        press(text("Gunakan juga untuk hari yang belum diisi").performScrollTo())
        press(text("Sesuaikan checklist").performScrollTo())
        assertEquals(4000.0,vm.db.data.plan(p.id)!!.choices.getValue("Air").quantity,.01)
        screen("v4-bekal")
        showFeature(vm,"H51",p.id)
        text("Terapkan sebagai usulan").performScrollTo()
        screen("v4-regu")
        press(text("Terapkan sebagai usulan"))
        press(text("Simpan"))
        val choice=vm.db.data.plan(p.id)!!.choices.getValue("Tenda")
        assertFalse(choice.confirmed)
        assertEquals("Rekan uji",choice.owner)
        assertEquals(data.gear,vm.db.data.gear)
    }

    @Test fun releaseFieldControlsAndSavedTabRetainChoices() {
        val vm=start()
        showFeature(vm,"H57")
        press(text("Jangkauan kontrol").performScrollTo())
        press(text("Tangan kiri"))
        press(text("Mode hujan").performScrollTo())
        press(text("Sarung tangan").performScrollTo())
        press(text("Malam merah").performScrollTo())
        screen("v4-lapangan")
        assertEquals(1,vm.db.data.profile.field.hand)
        assertTrue(vm.db.data.profile.field.gloves && vm.db.data.profile.field.rain && vm.db.data.profile.field.red)
        ui.runOnIdle {vm.root(Screen.MAP)}
        icon("Alat cepat peta").assertIsDisplayed()
        press(icon("Alat cepat peta"))
        text("Mode tersesat").assertIsDisplayed()
        press(icon("Tutup alat cepat"))
        val key=vm.dest.key
        ui.runOnIdle { vm.switchTab(Screen.ME) }
        ui.runOnIdle { vm.switchTab(Screen.MAP) }
        assertEquals(key,vm.dest.key)
    }

    @Test fun releaseHeatAndPersonalTimingAreReadOnly() {
        val vm=start()
        val t=Trail("Ruas latih",(0..60).map { Geo(-7.46+it*.00017,110.44,1500.0) })
        val hikes=listOf(1,2,3).map { n->
            val stamp=1700000000000L+n*86400000L
            Hike("Latihan $n",trail=t.id,started=stamp,end=stamp+1300000L,length=1150.0,
                activeTime=1250000L,moving=1120000L,plannedMinutes=22)
        }
        val data=Library(trails=listOf(t),hikes=hikes)
        val rows=hikes.flatMapIndexed { n,h->t.points.mapIndexed {i,p->
            Sample(hike=h.id,lat=p.lat,lon=p.lon,altitude=p.ele,time=h.started+i*(18000L+1000L*n),accuracy=5.0,start=i==0)
        }}
        runBlocking {vm.db.replace(data,rows)}
        showFeature(vm,"S05")
        awaitLabel("3+ kali")
        press(text("3+").performScrollTo())
        ui.onNodeWithText("sekali per perjalanan",substring=true).performScrollTo()
        waitForMap()
        screen("v4-frekuensi")
        showFeature(vm,"H39")
        awaitLabel("Lokasi sering melambat".uppercase())
        text("Lokasi sering melambat".uppercase()).performScrollTo()
        screen("v4-laju")
        showFeature(vm,"S04",t.id)
        awaitLabel("Berat tas (kg), opsional")
        ui.onNodeWithText("Ruas terpisah dihitung",substring=true).performScrollTo()
        screen("v4-ruas")
        assertEquals(data,vm.db.data)
    }
}
