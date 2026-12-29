package id.haula.trail

import android.app.Presentation
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.ViewTreeObserver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Exercise a private display. No input, screen capture or mock fixes on the user's display. */
@RunWith(AndroidJUnit4::class)
class PrivateMapTest {
    @Test
    fun staticPanZoomAndTrackSettleOnTallDisplay() {
        val test = InstrumentationRegistry.getInstrumentation()
        val ctx = test.targetContext
        check(ctx.packageName.endsWith(".qa"))
        val manager = ctx.getSystemService(DisplayManager::class.java)
        val width = 1220
        val height = 2712
        val worker = HandlerThread("HaulaDisplay").apply { start() }
        val stream = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3)
        val frames = AtomicInteger()
        val draws = AtomicInteger()
        stream.setOnImageAvailableListener({
            it.acquireLatestImage()?.use { frames.incrementAndGet() }
        }, Handler(worker.looper))
        val screen = manager.createVirtualDisplay(
            "HaulaTest", width, height, 450, stream.surface,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY or
                DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION
        ) ?: error("Tidak ada layar uji")
        var presentation: Presentation? = null
        lateinit var map: HaulaMap
        val lawu = Geo(-7.627383, 111.194316)
        var scene = Scene(reference = listOf(lawu, Geo(-7.6374, 111.1881)))
        fun settle(step: String) {
            var before = draws.get()
            val deadline = android.os.SystemClock.elapsedRealtime() + 25000
            var stable = 0
            while (android.os.SystemClock.elapsedRealtime() < deadline && stable < 6) {
                Thread.sleep(250)
                val current = draws.get()
                stable = if (current == before && current > 0) stable + 1 else 0
                before = current
            }
            assertTrue("$step: no stable frame, draws=$before", stable >= 6)
            val count = frames.get()
            assertTrue("$step: no rendered frames", count > 0)
            repeat(if (step == "zoom") 30 else 6) {
                test.runOnMainSync { map.setScene(scene.copy()) }
                Thread.sleep(200)
            }
            val extra = draws.get() - before
            Log.i("HaulaQA", "$step: $before draws, $count frames, idle=$extra")
            assertEquals(step, 0, extra)
        }
        fun change(step: String, move: () -> Unit) {
            val before = draws.get()
            test.runOnMainSync { move() }
            settle(step)
            assertTrue("$step: map did not update", draws.get() > before)
        }
        try {
            test.runOnMainSync {
                val holder = Presentation(ctx, screen.display)
                presentation = holder
                map = HaulaMap(holder.context)
                assertNull(map.failure)
                map.move(Geo(-2.8, 118.0), 4)
                map.setScene(scene)
                map.viewTreeObserver.addOnDrawListener(ViewTreeObserver.OnDrawListener { draws.incrementAndGet() })
                holder.setContentView(map)
                holder.show()
            }
            settle("overview")
            change("zoom") { map.move(Geo(-2.8, 118.0), 9) }
            change("pan") { map.move(Geo(-2.6, 117.7), 9) }
            change("national layer") { map.move(lawu, 11) }
            change("trail layer") { map.move(lawu, 12) }
            change("terrain") { map.move(lawu, 14) }
            change("zoom button") { map.zoomBy(1) }
            change("gps") {
                scene = scene.copy(position = lawu, accuracy = 6.0, profile = Profile(showPlaces = true))
                map.move(lawu.copy(lat = lawu.lat + .0005), 14)
                map.setScene(scene)
            }
            change("heading 45") { map.setHeading(45f) }
            change("heading 137") { map.setHeading(137f) }
            change("north") { map.setHeading(null) }
            change("night") {
                scene = scene.copy(dark = true, profile = scene.profile.copy(nightMap = true, gradient = true))
                map.setScene(scene)
            }
            assertNull(map.failure)
        } finally {
            test.runOnMainSync {
                presentation?.dismiss()
                presentation?.let { map.release() }
            }
            screen.release()
            stream.close()
            worker.quitSafely()
        }
    }
}
