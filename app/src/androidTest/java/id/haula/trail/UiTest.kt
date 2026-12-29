package id.haula.trail

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UiTest {
    @get:Rule val app = createEmptyComposeRule()
    private val device = InstrumentationRegistry.getInstrumentation()
    private lateinit var panel: PrivatePanel

    @Before fun open() {
        device.runOnMainSync {
            panel = PrivatePanel(device.targetContext.applicationContext as HaulaApp)
            panel.show()
        }
    }

    @After fun close() {
        device.runOnMainSync { if (::panel.isInitialized) panel.close() }
    }

    @Test
    fun searchCoordinatesAndPlacesOffline() {
        awaitText("Beranda")
        click("Gunung")
        click("Koordinat")
        text("Lintang, bujur").performTextReplacement("-7.62738, 111.19432")
        awaitText("Lihat di peta")
        click("Lihat di peta")
        awaitText("Tandai lokasi")
        back()
        click("Pos & lokasi")
        text("Cari nama atau jenis lokasi").performTextReplacement("Rinjani")
        app.waitUntil(12000) { app.onAllNodesWithText("Rinjani", substring = true).fetchSemanticsNodes().size > 1 }
    }

    private fun text(label: String) = app.onNodeWithText(label)

    private fun click(label: String) {
        awaitText(label)
        text(label).performSemanticsAction(SemanticsActions.OnClick)
        app.waitForIdle()
    }

    private fun scroll(label: String) = text(label).performScrollTo()

    private fun submit(label: String) {
        app.waitForIdle()
        scroll(label).assertIsEnabled().performSemanticsAction(SemanticsActions.OnClick)
        app.waitForIdle()
    }

    private fun back() {
        app.onNodeWithContentDescription("Kembali").performSemanticsAction(SemanticsActions.OnClick)
        app.waitForIdle()
    }

    private fun awaitText(label: String) {
        app.waitUntil(16000) { app.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun addPlanAndPack() {
        val store = panel.ctx.store
        val marker = uid().take(6)
        val name = "Headlamp " + marker
        val plan = "Ciremai " + marker
        awaitText("Beranda")
        click("Peralatan")
        app.onNodeWithContentDescription("Tambah barang").performSemanticsAction(SemanticsActions.OnClick)
        app.onNodeWithText("Nama barang").performTextReplacement(name)
        submit("Simpan barang")
        app.waitUntil(12000) { store.data.gear.any { it.name == name } }
        assertEquals("Lampu kepala", store.data.gear.first { it.name == name }.kind)
        click("Beranda")
        click("Rencana")
        app.onNodeWithContentDescription("Rencana baru").performSemanticsAction(SemanticsActions.OnClick)
        text("Nama pendakian").performTextReplacement(plan)
        submit("Simpan rencana")
        awaitText("Checklist otomatis")
        click("Checklist otomatis")
        awaitText("Cari barang")
        text("Cari barang").performTextReplacement("Lampu kepala")
        app.waitForIdle()
        app.onNode(isToggleable())
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        val id = store.data.plans.first { it.name == plan }.id
        app.waitUntil(8000) { store.data.plan(id)?.choices?.get("Lampu kepala")?.packed == true }
        assertEquals(1, packing(store.data.plan(id)!!, store.data.gear).packed)
        back()
        scroll("Logistik & menu").performSemanticsAction(SemanticsActions.OnClick)
        text("Nama").performTextReplacement("Menu uji")
        submit("Tambah logistik")
        assertEquals(1, store.data.plan(id)!!.meals.size)
        back()
        scroll("Pengeluaran").performSemanticsAction(SemanticsActions.OnClick)
        text("Nominal tanpa pemisah ribuan").performTextReplacement("12345")
        submit("Catat pengeluaran")
        assertEquals(12345L, store.data.plan(id)!!.totalCost)
        back()
        runBlocking { store.flush() }
        assertNull(store.error.value)
    }

    @Test
    fun mapAndDevicePages() {
        awaitText("Beranda")
        click("Peta")
        app.onNodeWithContentDescription("Lapisan peta").performSemanticsAction(SemanticsActions.OnClick)
        awaitText("Garis kontur")
        click("Selesai")
        click("Rekam")
        awaitText("Periksa perangkat")
        scroll("Periksa perangkat").performSemanticsAction(SemanticsActions.OnClick)
        awaitText("Diagnostik")
        scroll("Elevasi").assertIsDisplayed()
        back()
        click("Saya")
        awaitText("Cadangan lokal")
        scroll("Cadangan lokal").performSemanticsAction(SemanticsActions.OnClick)
        awaitText("ZIP terenkripsi")
        text("ZIP terenkripsi").assertIsDisplayed()
    }
}
