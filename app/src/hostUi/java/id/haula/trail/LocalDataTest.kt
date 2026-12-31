package id.haula.trail

import androidx.test.core.app.ApplicationProvider
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Entirely synthetic files in Robolectric's private Android storage. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LocalDataTest {
    @Test fun coldViewportPersistsOnlyTheCameraAndIgnoresLateCallbacksAfterRestore() {
        val ctx=ApplicationProvider.getApplicationContext<HaulaApp>()
        val v=Hub(ctx)
        val p=MapPlane(Geo(-7.451234,110.44987,3100.0,time=5300000L),16.829,37.0,477)
        v.rememberViewport(v.viewportSession,p)
        val saved=requireNotNull(Hub(ctx).nationalCamera)
        assertEquals(p.zoom,saved.zoom,1e-10)
        assertEquals(p.angle,saved.angle,1e-10)
        assertEquals(Geo(p.center.lat,p.center.lon),saved.center)
        val old=v.viewportSession
        v.clearVisits()
        v.rememberViewport(old,p)
        assertNull(readViewport(ctx))
        ctx.getSharedPreferences("mainViewport",0).edit().putString("view","NaN,117,8,6").apply()
        assertNull(readViewport(ctx))
        saveViewport(ctx,null)
    }

    @Test fun legacyProfileAndNewPreferencesSurviveBackupAndRoomRoundTrip() {
        val ctx = ApplicationProvider.getApplicationContext<HaulaApp>()
        val db = ctx.store
        val gear = Gear("Peluit uji", "Peluit", weight = 13.0)
        val route = Trail("Rute uji", listOf(Geo(-7.4,110.4,start = true),Geo(-7.41,110.4),
            Geo(-7.5,110.5,start = true),Geo(-7.51,110.5)))
        val plan = Plan("Uji lokal", trail = route.id, prep = setOf(preChecks.first()))
        val chosen = packing(plan,listOf(gear)).rows.first { it.key == "Peluit" }
        val checked = requireNotNull(plan.packChange(chosen,true)).apply(plan)
        val hike = Hike("Uji",plan = plan.id, trail = route.id,started = 1000L,end = 5000L)
        val samples = route.points.mapIndexed { i, point ->
            Sample(hike = hike.id,lat = point.lat,lon = point.lon,altitude = 1000.0+i,
                time = (i+1)*1000L,accuracy = 5.0,start = point.start)
        }
        val image = uid()+".jpg"
        val fixture = byteArrayOf(-1,-40,-1,-32,0,2,-1,-39)
        val pin = Pin("Berkas uji", route.points.first(), photo = image)
        val data = Library(Profile(nightMap = true,showPlaces = false), listOf(gear),listOf(checked),
            listOf(pin),listOf(hike),listOf(route))
        val legacy = codec.encodeToString(data).replace(",\"highlightPaths\":true", "")
            .replace(",\"graphics\":"+codec.encodeToString(Graphics()),"")
        assertFalse(legacy.contains("graphics"))
        assertFalse(legacy.contains("highlightPaths"))
        val restored = codec.decodeFromString<Library>(legacy)
        assertEquals(data, restored)
        assertTrue(restored.profile.nightMap)
        assertFalse(restored.profile.showPlaces)
        assertTrue(restored.profile.highlightPaths)
        runBlocking(Dispatchers.IO) {
            withTimeout(20000) { db.ready.first { it } }
            File(db.folder,image).writeBytes(fixture)
            db.replace(restored,samples)
            db.fieldEdit { it.copy(graphics=Graphics(4,2,2,false,2,true,5,6,true,true,false)) }
            db.editProfile { it.copy(highlightPaths = false, dashboard=listOf(3,4,7),dashboards=mapOf(2 to DashboardLayout(listOf(2,5,7),2)),
            cameraFloor=4,densityProbe=true,
            reportMeters=500,reportVibration=true,mapGroup="Lawu",shoeChecks=mapOf(gear.id to 300)) }
            db.updateHike(hike.id) { it.copy(shoeId=gear.id,shoeName=gear.name,progressHint=180.0,pinRadius=100,
                pinExited=true,repeatPin=true,skyChanges=listOf(SkyChange(1200,2)),powerLog=mapOf(0 to DrawLog(40000,5000,0)),
                report=ProgressReport(4000L,500.0,2000L,1500L,20.0,70),visitTimes=mapOf("v" to listOf(1200L,3400L))) }
            db.save(pin.copy(group="Lawu"))
            db.flush()
            val before = db.data
            val bytes = ByteArrayOutputStream()
            val session = uid()
            db.archive(bytes,session)
            db.flush()
            db.replace(Library(),emptyList())
            db.restore(bytes.toByteArray().inputStream(),session)
            db.flush()
            assertNull(db.error.value)
            val after = db.data
            assertEquals(before.profile,after.profile)
            assertEquals(Graphics(4,2,2,false,2,true,5,6,true,true,false),after.profile.field.graphics)
            assertEquals(before.plans,after.plans)
            assertEquals(before.trails,after.trails)
            assertEquals(before.hikes,after.hikes)
            assertEquals(before.gear,after.gear)
            assertEquals(pin.copy(group="Lawu"),after.pins.single().copy(photo = image))
            assertArrayEquals(fixture,File(db.folder,after.pins.single().photo).readBytes())
            assertEquals(samples,db.points(hike.id, true).map { it.copy(seq = 0) })
            assertEquals(2,db.path(hike.id).stats().segments)
            assertTrue(packing(after.plans.single(),after.gear).rows.single { it.key == "Peluit" }.packed)
        }
    }
}
