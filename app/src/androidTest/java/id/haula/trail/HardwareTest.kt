package id.haula.trail

import android.app.KeyguardManager
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Only the disposable QA package may create samples. No coordinates in test output. */
@RunWith(AndroidJUnit4::class)
class HardwareTest {
    private val test = InstrumentationRegistry.getInstrumentation()
    private val ctx = (test.targetContext.applicationContext as HaulaApp).also {
        check(it.packageName == "id.haula.trail.qa")
    }

    private fun await(message: String, timeoutMs: Long = 10000L, done: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + timeoutMs
        while (!done() && SystemClock.elapsedRealtime() < end) Thread.sleep(150)
        assertTrue(message, done())
    }

    @Test fun physicalCompassAndMotion() {
        val sensors = ctx.getSystemService(SensorManager::class.java)
        val types = listOf(Sensor.TYPE_ACCELEROMETER, Sensor.TYPE_MAGNETIC_FIELD,
            Sensor.TYPE_ROTATION_VECTOR, Sensor.TYPE_PRESSURE, Sensor.TYPE_GYROSCOPE)
        val present = types.filter { sensors.getDefaultSensor(it) != null }
        val events = ConcurrentHashMap.newKeySet<Int>()
        val listener = object : SensorEventListener {
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
            override fun onSensorChanged(event: SensorEvent) {
                if (event.values.all { it.isFinite() }) events.add(event.sensor.type)
            }
        }
        try {
            present.forEach { type ->
                sensors.registerListener(listener, sensors.getDefaultSensor(type), SensorManager.SENSOR_DELAY_NORMAL)
            }
            await("No data from one of the motion sensors", 8000) { events.containsAll(present) }
            assertTrue(events.contains(Sensor.TYPE_ACCELEROMETER))
            assertTrue(events.contains(Sensor.TYPE_MAGNETIC_FIELD))
        } finally {
            sensors.unregisterListener(listener)
            Log.i("HaulaQA", "sensor types available=$present, live=$events")
        }
    }

    @Test fun offlineAudioAndTorchCapabilities() {
        val clips = listOf(R.raw.alert_route,R.raw.alert_battery,R.raw.alert_gps,
            R.raw.alert_turn,R.raw.alert_water,R.raw.alert_food,R.raw.alert_rest,
            R.raw.alert_post,R.raw.alert_sample)
        for (id in clips) {
            val player = requireNotNull(android.media.MediaPlayer.create(ctx,id))
            try {
                assertTrue("Empty voice resource", player.duration > 0)
                // Silence only this player. Never change the device volume.
                player.setVolume(0f,0f)
                player.start()
                await("Audio playback did not advance", 3500) { player.currentPosition > 0 }
                player.stop()
            } finally {
                player.release()
            }
        }
        assertEquals(listOf(1,1,1,3,3,3,1,1,1),sosUnits)
        val camera = ctx.getSystemService(android.hardware.camera2.CameraManager::class.java)
        val torch = camera.cameraIdList.any {
            val features = camera.getCameraCharacteristics(it)
            features[android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE] == true &&
                features[android.hardware.camera2.CameraCharacteristics.LENS_FACING] ==
                    android.hardware.camera2.CameraCharacteristics.LENS_FACING_BACK
        }
        Log.i("HaulaQA","Muted voice clips=${clips.size} rear flash present=$torch")
        assertEquals(ctx.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_CAMERA_FLASH), torch)
    }

    @Test fun photoImportUsesPrivateStorageAndResizes() {
        val image = android.graphics.Bitmap.createBitmap(2000,1200,android.graphics.Bitmap.Config.ARGB_8888)
        val file = java.io.File.createTempFile("synthetic-qa", ".png",ctx.cacheDir)
        try {
            image.eraseColor(android.graphics.Color.GREEN)
            file.outputStream().use { assertTrue(image.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)) }
            val stored = ctx.store.saveImage(android.net.Uri.fromFile(file))
            val target = java.io.File(ctx.store.folder,stored)
            try {
                assertTrue(target.isFile && target.name.endsWith(".jpg"))
                val scaled = requireNotNull(android.graphics.BitmapFactory.decodeFile(target.absolutePath))
                assertEquals(1600,scaled.width)
                assertEquals(960,scaled.height)
                scaled.recycle()
            } finally {
                target.delete()
            }
        } finally {
            file.delete()
            image.recycle()
        }
    }

    @Test fun realGpsStartPauseResumeFinish() {
        // Opt in explicitly after permission and location state are confirmed by the owner.
        assumeTrue(InstrumentationRegistry.getArguments().getString("liveGps") == "yes")
        val store = ctx.store
        val power = ctx.getSystemService(PowerManager::class.java)
        val lock = ctx.getSystemService(KeyguardManager::class.java)
        await("Startup failed") { store.ready.value }
        check(ctx.precise() && ctx.gpsOn() && store.data.current == null)
        val requireLocked = InstrumentationRegistry.getArguments().getString("lockedGps") == "yes"
        val hike = Hike("GPS QA", mode = 0)
        var lockedSince = Long.MAX_VALUE
        var lastLocked = 0L
        var screenOff = 0
        var locked = 0
        try {
            test.runOnMainSync {
                store.save(hike)
                ctx.trackAction("START")
            }
            await("Location foreground service did not start") { store.recording.value || store.error.value != null }
            assertNull(store.error.value)
            assertTrue(store.recording.value)
            Log.i("HaulaQA","GPS foreground started interval=${store.live.value.interval}")
            assertEquals(1, store.live.value.interval)
            val start = SystemClock.elapsedRealtime()
            val end = start + if (requireLocked) 85000L else 65000L
            while (SystemClock.elapsedRealtime() < end) {
                if (!power.isInteractive) screenOff++
                if (lock.isKeyguardLocked && !power.isInteractive) {
                    locked++
                    lockedSince = minOf(lockedSince, now())
                    lastLocked = now()
                }
                if (store.live.value.points.isNotEmpty() &&
                    SystemClock.elapsedRealtime() - start > (if (requireLocked) 60000L else 18000L)) break
                Thread.sleep(500)
            }
            val initial = store.live.value.points.size
            val first = store.live.value.accuracy != null
            Log.i("HaulaQA","Acquisition interval after search=${store.live.value.interval}")
            Log.i("HaulaQA","GPS callbacks=$first accepted=$initial screenOffChecks=$screenOff lockedChecks=$locked")
            test.runOnMainSync { ctx.trackAction("PAUSE") }
            await("Did not pause") { store.data.current?.paused == true && store.live.value.status == "Dijeda" }
            val count = store.live.value.points.size
            Thread.sleep(2600)
            assertEquals(count, store.live.value.points.size)
            test.runOnMainSync { ctx.trackAction("RESUME") }
            await("Did not resume") { store.data.current?.paused == false && store.live.value.status != "Dijeda" }
            Thread.sleep(if (requireLocked) 17500 else 8500)
            if (lock.isKeyguardLocked && !power.isInteractive) lastLocked = now()
            test.runOnMainSync { ctx.trackAction("FINISH") }
            await("Did not finish") { !store.recording.value && store.data.current == null }
            runBlocking { store.flush() }
            assertNull(store.error.value)
            val raw = runBlocking { store.points(hike.id, raw = true) }
            Log.i("HaulaQA", "GPS rejected=${raw.count { it.reason.isNotBlank() }}")
            val kept = runBlocking { store.points(hike.id) }
            Log.i("HaulaQA","GPS paused resumed finished raw=${raw.size} kept=${kept.size} segments=${kept.count { it.geo().start }}")
            if (requireLocked) {
                val rawLocked = raw.count { it.time in lockedSince..lastLocked }
                val acceptedLocked = kept.count { it.time in lockedSince..lastLocked }
                Log.i("HaulaQA","GPS while locked raw=$rawLocked accepted=$acceptedLocked")
                assertTrue("Screen was not locked long enough", locked >= 20)
                assertTrue("No sensor reading while locked", rawLocked > 0)
            }
            assertTrue("No reading from GPS before timeout", raw.isNotEmpty())
            assertTrue("No sufficiently accurate GPS reading before timeout", kept.isNotEmpty())
            assertTrue(kept.all { it.geo().valid() })
        } finally {
            test.runOnMainSync {
                ctx.stopService(Intent(ctx, TrackService::class.java))
                if (store.data.current?.id == hike.id) ctx.finishSession()
                store.change { lib -> lib.copy(hikes = lib.hikes.filterNot { it.id == hike.id }) }
            }
            runBlocking { store.flush() }
        }
    }
}
