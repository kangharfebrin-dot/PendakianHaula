package id.haula.trail

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class OfflineScreenTest {
    @get:Rule val app = createAndroidComposeRule<MainActivity>()

    private fun text(value: String) = app.onNodeWithText(value)
    private fun click(value: String) {
        text(value).performSemanticsAction(SemanticsActions.OnClick)
        app.waitForIdle()
    }

    @Test
    fun newToolsWorkWithoutNetworkOrSensorPermissions() {
        // Each Robolectric activity has its own ViewModel. Read the store that actually drives this UI.
        val vm = app.runOnIdle { androidx.lifecycle.ViewModelProvider(app.activity)[Hub::class.java] }
        val db = vm.db
        app.waitUntil(20000) { db.ready.value }
        app.waitForIdle()
        fun open(screen: Screen,id: String="") {
            app.runOnIdle { vm.push(screen,id) }
            app.waitForIdle()
        }
        open(Screen.SAFETY)
        text("Cari posisi sekarang").assertExists()
        text("Kedipkan SOS").performScrollTo().assertIsDisplayed()
        open(Screen.ALERTS)
        val voice = app.onAllNodes(isToggleable())[1]
        voice.performScrollTo().assertIsOff().performClick()
        app.waitForIdle()
        voice.assertIsOn()
        app.runOnIdle {
            assertTrue("Status suara tidak tersimpan", db.data.profile.voice)
        }
        voice.performClick()
        app.waitForIdle()
        val plan = Plan("Uji simulasi")
        app.runOnIdle {
            db.save(Gear("Tas 40 L","Carrier",capacity=40.0,weight=900.0))
            db.save(Gear("Peluit uji","Peluit",weight=12.0,volume=.1))
            db.save(plan)
        }
        open(Screen.LOADOUT,plan.id)
        text("Tas 40 L").assertExists()
        text("Saku luar").performScrollTo().assertIsDisplayed()
        text("Salin daftar").assertExists()
        app.runOnIdle { vm.root(Screen.MAP) }
        app.waitForIdle()
        fun button(label: String) {
            app.onNodeWithContentDescription(label).performSemanticsAction(SemanticsActions.OnClick)
            app.waitForIdle()
        }
        button("Layar penuh")
        text("Rekam").assertDoesNotExist()
        button("Ikuti arah HP")
        button("Utara di atas")
        button("Keluar layar penuh")
        text("Rekam").assertIsDisplayed()
        button("Lapisan peta")
        click("Kemiringan GPX")
        click("Peta malam")
        assertTrue(db.data.profile.gradient && db.data.profile.nightMap)
        click("Selesai")
        runBlocking { db.flush() }
        assertNull(db.error.value)
    }

    @Test
    fun layerChangesAndNavigationStayInTheHostWindow() {
        val vm = app.runOnIdle { androidx.lifecycle.ViewModelProvider(app.activity)[Hub::class.java] }
        val db = vm.db
        app.waitUntil(20000) { db.ready.value }
        app.waitForIdle()
        click("Peta")
        app.onNodeWithContentDescription("Lapisan peta")
            .performSemanticsAction(SemanticsActions.OnClick)
        text("Garis kontur").performScrollTo().assertIsDisplayed()
        val placesBefore = db.data.profile.showPlaces
        val previous = db.data.profile.showContours
        click("Garis kontur")
        assertNotEquals(previous, db.data.profile.showContours)
        click("Lokasi pendakian")
        assertNotEquals(placesBefore, db.data.profile.showPlaces)
        click("Selesai")
        text("Garis kontur").assertDoesNotExist()
        app.onNodeWithContentDescription("Lapisan peta")
            .performSemanticsAction(SemanticsActions.OnClick)
        click("Garis kontur")
        click("Lokasi pendakian")
        click("Selesai")
        assertEquals(previous, db.data.profile.showContours)
        assertEquals(placesBefore, db.data.profile.showPlaces)
        click("Rekam")
        text("Periksa perangkat").performScrollTo()
        click("Periksa perangkat")
        text("Diagnostik").assertIsDisplayed()
        text("Elevasi").performScrollTo().assertIsDisplayed()
        app.onNodeWithContentDescription("Kembali").performSemanticsAction(SemanticsActions.OnClick)
        click("Saya")
        text("Cadangan lokal").performScrollTo()
        click("Cadangan lokal")
        text("ZIP terenkripsi").assertIsDisplayed()
        // Test Pocket / Rain Touch Lock on active recording dashboard
        app.runOnIdle {
            db.save(Hike("Uji kunci sentuh"))
            db.recording.value = true
            vm.root(Screen.TRACK)
        }
        app.waitForIdle()
        app.onNodeWithContentDescription("Kunci layar sentuh")
            .performSemanticsAction(SemanticsActions.OnClick)
        app.waitForIdle()
        text("Layar terkunci • Tahan 1 detik untuk buka").assertIsDisplayed()
        text("Beranda").assertDoesNotExist()
        app.onNodeWithContentDescription("Buka kunci layar")
            .performSemanticsAction(SemanticsActions.OnLongClick)
        app.waitForIdle()
        text("Beranda").assertIsDisplayed()
        app.runOnIdle {
            app.activity.finishSession()
            vm.root(Screen.HOME)
        }
        app.waitForIdle()
        runBlocking { db.flush() }
        assertNull(db.error.value)
    }
}
