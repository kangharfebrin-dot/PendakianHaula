package id.haula.trail

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RecordingTest {
    @Test
    @Suppress("DEPRECATION")
    fun precise43KeepsColdAndSmallSamplesAndSplitsARealReceiverGap() {
        val ctx = ApplicationProvider.getApplicationContext<HaulaApp>()
        shadowOf(ctx).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.POST_NOTIFICATIONS)
        val component=ComponentName(ctx,MainActivity::class.java)
        val pkg=shadowOf(ctx.packageManager)
        pkg.addActivityIfNotPresent(component)
        pkg.addIntentFilterForActivity(component,IntentFilter(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        })
        shadowOf(ctx.getSystemService(LocationManager::class.java)).setProviderEnabled(LocationManager.GPS_PROVIDER,true)
        val clock=shadowOf(Looper.getMainLooper())
        val store=ctx.store
        fun awaitState(predicate:()->Boolean) {
            repeat(1500) { clock.idle();if(predicate()) return;Thread.sleep(10) }
            error("No active test hike: "+store.error.value)
        }
        awaitState { store.ready.value }
        runBlocking { store.replace(Library(),emptyList()) }
        val hike=Hike("Penerimaan awal",mode=1,autoPause=false)
        store.save(hike)
        runBlocking { store.flush() }
        val service=Robolectric.buildService(TrackService::class.java).create()
        val base=System.currentTimeMillis()-SystemClock.elapsedRealtime()
        fun push(action:String)=service.get().onStartCommand(Intent(ctx,TrackService::class.java).setAction(action),0,1)
        fun read(meters:Double,dt:Long,s:Float=1f,acc:Float=4f) {
            clock.idleFor(dt,TimeUnit.SECONDS)
            val now=SystemClock.elapsedRealtime()
            service.get().onLocationChanged(Location("gps").apply {
                latitude=-7.0+meters/111195.0
                longitude=110.0
                time=base+now
                elapsedRealtimeNanos=now*1_000_000L
                speed=s
                accuracy=acc
                speedAccuracyMetersPerSecond=.25f
                altitude=1550.0
                verticalAccuracyMeters=7f
            })
        }
        try {
            push("START")
            awaitState { store.data.current?.segment==1 }
            read(-10.0,6,3.8f,9f)
            assertTrue(store.live.value.points.isEmpty())
            read(0.0,3)
            read(1.1,1)
            assertEquals(1,store.live.value.points.size)
            read(7.0,6)
            val earlier=store.live.value.points.stats().distance
            assertEquals(7.0,earlier,.1)
            read(100.0,210)
            read(107.0,7)
            val line=store.live.value.points
            assertEquals(listOf(true,false,true,false),line.map { it.start })
            assertEquals(2,line.stats().segments)
            assertEquals(14.0,line.stats().distance,.1)
            // Trustworthy speed for 24 seconds with a bit-identical position
            // should not drive the guide or add fictitious movement.
            repeat(4) { read(107.0,6) }
            val held=store.live.value
            assertEquals(HELD_POSITION,held.status)
            assertNull(held.acceptedAt)
            assertNull(held.progress)
            assertFalse(held.offRoute)
            assertEquals(4,held.points.size)
            read(114.0,7)
            assertNotNull(store.live.value.acceptedAt)
            assertEquals(21.0,store.live.value.points.stats().distance,.1)
            push("FINISH")
            runBlocking { store.flush() }
            val audit=runBlocking { store.points(hike.id,true) }
            assertEquals(11,audit.size)
            assertEquals(HELD_POSITION,audit[9].reason)
            assertEquals("Menstabilkan GPS",audit[0].reason)
            assertEquals(SMALL_MOVE,audit[2].reason)
            assertEquals(5,runBlocking { store.points(hike.id,false) }.size)
            assertNull(store.error.value)
        } finally { service.destroy() }
    }

    @Test
    fun checkInReceiverNotifiesOnceReschedulesAndClearsOnConfirmation() {
        val ctx = ApplicationProvider.getApplicationContext<HaulaApp>()
        shadowOf(ctx).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val store = ctx.store
        val clock = shadowOf(Looper.getMainLooper())
        val alarms = shadowOf(ctx.getSystemService(AlarmManager::class.java))
        val nm = ctx.getSystemService(NotificationManager::class.java)
        fun awaitState(predicate: () -> Boolean) {
            repeat(1000) {
                clock.idle()
                if (predicate()) return
                Thread.sleep(10)
            }
            error("Check-in state did not converge: " + store.error.value)
        }
        awaitState { store.ready.value }
        val due = Plan("PRIVATE", contactAt = now() - 2000L)
        val later = Plan("Future", contactAt = now() + 7200000L)
        val done = Plan("Done", contactAt = due.contactAt, contactDone = true)
        runBlocking { store.replace(Library(plans = listOf(due, done, later)), emptyList()) }
        val alarmIntent = Intent(ctx, AlarmReceiver::class.java).setAction(CONTACT_DUE)
        AlarmReceiver().onReceive(ctx, alarmIntent)
        awaitState { store.data.plan(due.id)?.contactAlerted == true && shadowOf(nm).allNotifications.isNotEmpty() }
        runBlocking {
            store.flush()
            assertEquals(0, checkContact(ctx))
        }
        val note = shadowOf(nm).allNotifications.single()
        assertTrue(note.extras.getString("android.title")?.contains("memberi kabar") == true)
        assertFalse(note.extras.getString("android.text").orEmpty().contains(due.name))
        assertEquals(later.contactAt, requireNotNull(alarms.peekNextScheduledAlarm()).triggerAtMs)
        assertEquals(done, store.data.plan(done.id))
        assertEquals(later, store.data.plan(later.id))
        store.save(store.data.plan(due.id)!!.copy(contactDone = true))
        runBlocking { store.flush() }
        assertTrue(shadowOf(nm).allNotifications.isEmpty())
        assertEquals(later.contactAt, requireNotNull(alarms.peekNextScheduledAlarm()).triggerAtMs)
        store.save(later.copy(contactDone = true))
        runBlocking { store.flush() }
        assertNull(alarms.peekNextScheduledAlarm())
        assertNull(store.error.value)
    }

    @Test
    fun returnGuidanceSurvivesServiceRestartAndNeverBridgesPause() {
        val ctx = ApplicationProvider.getApplicationContext<HaulaApp>()
        shadowOf(ctx).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.POST_NOTIFICATIONS)
        // The private QA manifest intentionally hides the launcher. Model the release shortcut here.
        val pkg = shadowOf(ctx.packageManager)
        val component = ComponentName(ctx, MainActivity::class.java)
        pkg.addActivityIfNotPresent(component)
        pkg.addIntentFilterForActivity(component, IntentFilter(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        })
        val gps = ctx.getSystemService(LocationManager::class.java)
        shadowOf(gps).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        val store = ctx.store
        val clock = shadowOf(Looper.getMainLooper())
        fun awaitState(predicate: () -> Boolean) {
            repeat(1500) {
                clock.idle()
                if (predicate()) return
                Thread.sleep(15)
            }
            error("Session not ready: " + store.error.value)
        }
        awaitState { store.ready.value }
        val plan = Trail("Simulasi", listOf(Geo(-7.0,110.0), Geo(-7.02,110.0)))
        val exit = Trail("Alternatif", listOf(Geo(-7.01,110.005),Geo(-7.03,110.005)))
        store.save(exit)
        val hike = Hike("Uji lokal", mode = 0, trail = plan.id, autoPause = true, escapeTrail=exit.id)
        store.save(plan)
        store.save(hike)
        runBlocking { store.flush() }
        var service = Robolectric.buildService(TrackService::class.java).create()
        fun send(action: String) {
            service.get().onStartCommand(Intent(ctx, TrackService::class.java).setAction(action), 0, 1)
        }
        val baseEpoch = System.currentTimeMillis() - SystemClock.elapsedRealtime()
        fun fix(lat: Double, lon: Double, elapsed: Long = 4) {
            clock.idleFor(elapsed, TimeUnit.SECONDS)
            service.get().onLocationChanged(Location("gps").apply {
                latitude = lat
                longitude = lon
                time = baseEpoch + SystemClock.elapsedRealtime()
                elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
                accuracy = 4f
                altitude = 1234.0
            })
        }
        send("START")
        awaitState { store.data.current?.segment == 1 }
        fix(-7.0,110.0)
        fix(-7.00015,110.0)
        val latest = store.live.value.fix
        assertTrue(store.live.value.fixRemainingMs(SystemClock.elapsedRealtime()) > 0)
        send("PAUSE")
        assertEquals(0L,store.live.value.fixRemainingMs(SystemClock.elapsedRealtime()))
        assertEquals(latest, store.live.value.fix)
        fix(-7.01,110.005)
        assertEquals(store.live.value.status, 2, store.live.value.points.size)
        send("RESUME")
        assertNull(store.live.value.acceptedAt)
        fix(-7.01,110.005)
        assertTrue(store.live.value.fixRemainingMs(SystemClock.elapsedRealtime()) > 0)
        assertTrue(store.data.current!!.length in 16.0..17.0)
        fix(-7.01,110.005)
        assertTrue(store.live.value.offRoute)
        fix(-7.01015,110.005)
        send("RETURN")
        val original = store.backtrack.value
        assertEquals(4, original.size)
        assertEquals(2, original.stats().segments)
        assertFalse(store.live.value.offRoute)
        assertTrue(store.live.value.progress!!.offset < 1.0)
        fix(-7.01005,110.005)
        assertEquals(5, store.live.value.points.size)
        assertEquals(4, store.data.current!!.returnCount)
        runBlocking { store.flush() }
        service.destroy()
        service = Robolectric.buildService(TrackService::class.java).create()
        send("START")
        awaitState { store.data.current?.segment == 3 }
        assertEquals(original, store.backtrack.value)
        assertNull(store.live.value.acceptedAt)
        fix(-7.01005,110.005)
        repeat(35) { fix(-7.01005,110.005) }
        assertTrue(store.live.value.autoStopped)
        assertEquals(6, store.live.value.points.size)
        send("OUTBOUND")
        assertTrue(store.backtrack.value.isEmpty())
        assertTrue(store.live.value.progress!!.offset > 500.0)
        val beforeSwitch=store.live.value.points.toList()
        send("EXIT")
        assertEquals(exit.id,store.data.current!!.navigationId)
        assertEquals(plan.id,store.data.current!!.trail)
        assertTrue(store.live.value.progress!!.offset<1)
        assertNull(store.data.current!!.onCourse)
        assertEquals(beforeSwitch,store.live.value.points)
        send("MAIN")
        assertEquals(plan.id,store.data.current!!.navigationId)
        assertTrue(store.live.value.progress!!.offset>500)
        assertEquals(beforeSwitch,store.live.value.points)
        // Six hours of service time, without making a device or changing location providers.
        store.editProfile { it.copy(waterMinutes=30,restMinutes=60,foodMinutes=120) }
        send("RESUME")
        repeat(720) { i -> fix(-7.01005-i*.0001,110.005,30) }
        val simulated = store.data.current!!
        assertTrue(simulated.activeTime >= TimeUnit.HOURS.toMillis(6))
        assertTrue(simulated.alerts.keys.containsAll(listOf("water","rest","food")))
        assertTrue(simulated.length in 8000.0..8100.0)
        val accepted = store.live.value.points.size
        assertEquals(726,accepted)
        send("FINISH")
        service.destroy()
        runBlocking { store.flush() }
        assertNull(store.data.current)
        assertEquals(simulated.length, store.data.history.single().length, 0.01)
        val saved=runBlocking { store.path(hike.id) }
        assertEquals(accepted,saved.size)
        assertTrue(store.data.history.single().inspectSaved(saved).matching)
        val copy=requireNotNull(store.tail.read())
        assertTrue(copy.belongsTo(hike))
        assertFalse(store.tailProblem.value)
        assertEquals(256,copy.points.size)
        assertEquals(saved.takeLast(256),copy.points)
        store.change { it.copy(hikes=emptyList()) }
        runBlocking { store.flush() }
        assertNull(store.tail.read())
        assertNull(store.error.value)
    }

    @Test
    @Suppress("DEPRECATION")
    fun autoPauseAndScreenOffKeepContinuousTrailAndWakeLock() {
        val ctx = ApplicationProvider.getApplicationContext<HaulaApp>()
        shadowOf(ctx).grantPermissions(
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.POST_NOTIFICATIONS,
        )
        val pkg = shadowOf(ctx.packageManager)
        val component = ComponentName(ctx, MainActivity::class.java)
        pkg.addActivityIfNotPresent(component)
        pkg.addIntentFilterForActivity(
            component,
            IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) },
        )
        val gps = ctx.getSystemService(LocationManager::class.java)
        shadowOf(gps).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        val power = ctx.getSystemService(PowerManager::class.java)
        val store = ctx.store
        val clock = shadowOf(Looper.getMainLooper())
        fun awaitState(predicate: () -> Boolean) {
            repeat(1500) {
                clock.idle()
                if (predicate()) return
                Thread.sleep(15)
            }
            error("Session not ready: " + store.error.value)
        }
        awaitState { store.ready.value }
        runBlocking { store.replace(Library(), emptyList()) }
        val hike = Hike("Uji layar mati", mode = 1, autoPause = true)
        store.save(hike)
        runBlocking { store.flush() }

        var service = Robolectric.buildService(TrackService::class.java).create()
        val baseEpoch = System.currentTimeMillis() - SystemClock.elapsedRealtime()
        fun send(action: String?) {
            val intent = action?.let { Intent(ctx, TrackService::class.java).setAction(it) }
            service.get().onStartCommand(intent, 0, 1)
        }
        fun fixAt(lat: Double, lon: Double, elapsedSec: Long = 6, delayMs: Long = 0L) {
            clock.idleFor(elapsedSec, TimeUnit.SECONDS)
            val stampElapsed = SystemClock.elapsedRealtime() - delayMs
            service.get().onLocationChanged(
                Location("gps").apply {
                    latitude = lat
                    longitude = lon
                    time = baseEpoch + stampElapsed
                    elapsedRealtimeNanos = stampElapsed * 1_000_000L
                    accuracy = 5f
                    altitude = 1690.0
                }
            )
        }

        send("START")
        awaitState { store.data.current?.segment == 1 }
        assertNotNull(org.robolectric.shadows.ShadowPowerManager.getLatestWakeLock())
        assertTrue(org.robolectric.shadows.ShadowPowerManager.getLatestWakeLock().isHeld)

        // Walk 25m, stop >1 min (auto-pause), walk 15m, stop >1 min again, walk 25m.
        fixAt(-7.00000, 110.0)
        fixAt(-7.00022, 110.0)
        repeat(15) { fixAt(-7.00022, 110.0) }
        assertTrue(store.live.value.autoStopped)
        fixAt(-7.00036, 110.0)
        assertFalse(store.live.value.autoStopped)
        repeat(15) { fixAt(-7.00036, 110.0) }
        assertTrue(store.live.value.autoStopped)
        fixAt(-7.00050, 110.0)
        fixAt(-7.00060, 110.0)

        // Screen turns OFF: buffered fixes + 2-minute canopy dropout must stay 1 unbroken segment.
        shadowOf(power).setIsInteractive(false)
        clock.idleFor(75, TimeUnit.SECONDS)
        service.get().onLocationChanged(
            Location("gps").apply {
                latitude = -7.00072
                longitude = 110.0
                val t1 = SystemClock.elapsedRealtime() - 50_000L
                time = baseEpoch + t1
                elapsedRealtimeNanos = t1 * 1_000_000L
                accuracy = 6f
                altitude = 1692.0
            }
        )
        service.get().onLocationChanged(
            Location("gps").apply {
                latitude = -7.00085
                longitude = 110.0
                val t2 = SystemClock.elapsedRealtime() - 25_000L
                time = baseEpoch + t2
                elapsedRealtimeNanos = t2 * 1_000_000L
                accuracy = 6f
                altitude = 1694.0
            }
        )
        // 130s canopy dropout while walking ~65m with screen still off
        fixAt(-7.00145, 110.0, elapsedSec = 130)

        // Sticky OS background restart (null intent) while screen is off keeps the same segment
        runBlocking { store.flush() }
        service.destroy()
        service = Robolectric.buildService(TrackService::class.java).create()
        send(null)
        awaitState { store.recording.value && store.live.value.points.size == 8 }
        val saved = store.live.value.points.last()
        clock.idleFor(1,TimeUnit.SECONDS)
        service.get().onLocationChanged(Location("gps").apply {
            latitude=saved.lat
            longitude=saved.lon
            time=saved.time
            elapsedRealtimeNanos=SystemClock.elapsedRealtime()*1_000_000L
            accuracy=5f
        })
        assertEquals(8,store.live.value.points.size)
        assertEquals(saved,store.live.value.points.last())
        fixAt(-7.00160, 110.0, elapsedSec = 7)

        val points = store.live.value.points
        assertEquals(9, points.size)
        assertEquals(1, points.stats().segments)
        assertTrue(points.drop(1).none { it.start })
        assertTrue(store.data.current!!.length in 175.0..182.0)

        send("FINISH")
        assertFalse(org.robolectric.shadows.ShadowPowerManager.getLatestWakeLock().isHeld)
        service.destroy()
        shadowOf(power).setIsInteractive(true)
        runBlocking { store.flush() }
        assertNull(store.error.value)
    }

    @Test
    @Suppress("DEPRECATION")
    fun barometerStepsBootRecoveryAndPausedTurnAlarm() {
        val ctx = ApplicationProvider.getApplicationContext<HaulaApp>()
        shadowOf(ctx).grantPermissions(
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACTIVITY_RECOGNITION,
            Manifest.permission.POST_NOTIFICATIONS,
        )
        val pkg = shadowOf(ctx.packageManager)
        val component = ComponentName(ctx, MainActivity::class.java)
        pkg.addActivityIfNotPresent(component)
        pkg.addIntentFilterForActivity(
            component,
            IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) },
        )
        val gps = ctx.getSystemService(LocationManager::class.java)
        shadowOf(gps).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        val alarms = ctx.getSystemService(AlarmManager::class.java)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val store = ctx.store
        val clock = shadowOf(Looper.getMainLooper())
        fun awaitState(predicate: () -> Boolean) {
            repeat(1500) {
                clock.idle()
                if (predicate()) return
                Thread.sleep(15)
            }
            error("Session not ready: " + store.error.value)
        }
        awaitState { store.ready.value }
        runBlocking { store.replace(Library(), emptyList()) }
        val deadline = now() + 60_000L
        val hike = Hike("Uji sensor & alarm", mode = 1, autoPause = true, turnAt = deadline)
        store.save(hike)
        ctx.syncTurnAlarm(hike)
        runBlocking { store.flush() }
        assertNotNull(shadowOf(alarms).nextScheduledAlarm)

        val service = Robolectric.buildService(TrackService::class.java).create()
        val baseEpoch = System.currentTimeMillis() - SystemClock.elapsedRealtime()
        fun send(action: String) {
            service.get().onStartCommand(Intent(ctx, TrackService::class.java).setAction(action), 0, 1)
        }
        fun fixWithBaro(lat: Double, lon: Double, wgsAlt: Double, hpa: Float, sec: Long = 6) {
            clock.idleFor(sec, TimeUnit.SECONDS)
            val el = SystemClock.elapsedRealtime()
            service.get().onPressureSample(hpa, el)
            service.get().onLocationChanged(
                Location("gps").apply {
                    latitude = lat
                    longitude = lon
                    time = baseEpoch + el
                    elapsedRealtimeNanos = el * 1_000_000L
                    accuracy = 5f
                    altitude = wgsAlt
                }
            )
        }

        send("START")
        awaitState { store.recording.value && store.data.current?.segment == 1 }

        // At (-7.5, 110.5) geoid is ~+27 m, so WGS84 2027 m -> ~2000 mdpl; pressure drops 800 -> 794 hPa (~60 m climb)
        fixWithBaro(-7.50000, 110.5, 2027.0, 800f)
        assertTrue(store.live.value.barometric)
        assertTrue(store.live.value.fix!!.ele!! in 1995.0..2005.0)
        repeat(8) { i ->
            fixWithBaro(-7.50000 - (i + 1) * 0.0001, 110.5, 2020.0, 800f - (i + 1) * 0.75f)
        }
        assertTrue(store.data.current!!.up >= 40.0)

        // Trigger auto-pause, then verify footsteps wake recording immediately
        val holdLat = -7.50080
        repeat(15) { fixWithBaro(holdLat, 110.5, 2020.0, 794f) }
        assertTrue(store.live.value.autoStopped)
        clock.idleFor(2, TimeUnit.SECONDS)
        service.get().onStepSample(3, SystemClock.elapsedRealtime())
        assertFalse(store.live.value.autoStopped)
        assertEquals("Merekam", store.live.value.status)

        // Pause recording, then verify standalone AlarmManager handler fires turnAt alarm while paused
        send("PAUSE")
        assertTrue(store.data.current!!.paused)
        store.updateHike(hike.id) { it.copy(turnAt = now() - 1_000L) }
        runBlocking {
            store.flush()
            assertTrue(handleTurnAlarm(ctx))
            assertFalse(handleTurnAlarm(ctx))
        }
        assertTrue(shadowOf(nm).allNotifications.any { it.extras.getString("android.text")?.contains("putar balik") == true })

        // Simulate device reboot recovery notification
        nm.cancelAll()
        runBlocking { assertTrue(handleBootRecovery(ctx)) }
        assertTrue(shadowOf(nm).allNotifications.any { it.extras.getString("android.title")?.contains("Rekaman belum selesai") == true })

        send("FINISH")
        service.destroy()
        runBlocking { store.flush() }
        assertNull(shadowOf(alarms).nextScheduledAlarm)
        assertNull(store.error.value)
    }
}
