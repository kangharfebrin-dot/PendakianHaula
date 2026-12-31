package id.haula.trail

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.*
import kotlin.math.*

import android.Manifest
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraCharacteristics
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.time.*

@Composable
fun TurnControl(at: Long, change: (Long) -> Unit) {
    val ctx = LocalContext.current
    Item("Batas putar balik", if (at == 0L) "Belum diatur" else dateText(at,"d MMM • HH:mm z"), I.Alarm) {
        val time = ZonedDateTime.now()
        TimePickerDialog(ctx, { _,h,m ->
            val next = time.withHour(h).withMinute(m).withSecond(0).withNano(0)
            change((if (next.isAfter(ZonedDateTime.now())) next else next.plusDays(1)).toInstant().toEpochMilli())
        }, time.hour, time.minute, true).show()
    }
    if (at != 0L) {
        Sub("Alarm terjadwal di jam HP dan tetap berbunyi meski rekaman sedang dijeda.")
        Link("Batalkan batas waktu") { change(0L) }
    }
}

@Composable
fun AlertSettings() {
    val ctx = LocalContext.current
    val db = repo
    val p = lib.profile
    val voice = remember(ctx) { Voice(ctx) }
    DisposableEffect(voice) { onDispose { voice.stop() } }
    Page("Pengingat perjalanan") {
        Panel {
            SwitchRow("GPS adaptif", p.adaptive, "Kurangi frekuensi saat diam atau daya rendah. Di luar jalur, target maksimal 6 detik.") { on ->
                db.editProfile { it.copy(adaptive = on) }
            }
            SwitchRow("Suara bahasa Indonesia", p.voice, "Peringatan lokal mengikuti volume media.") { on ->
                db.editProfile { it.copy(voice = on) }
            }
            Action("Coba suara", I.VolumeUp, alt = true) { voice.play(0) }
            Sub("Peringatan jalur, pos, GPS, baterai dan waktu. Aktifkan izin notifikasi agar teks muncul saat layar terkunci.")
        }
        ReportSettings()
        Panel {
            Cap("Berdasarkan durasi aktif")
            val mins = listOf(0,10,15,20,25,30,40,45,60,75,90,120,150,180,240)
            val labels = mins.map { if (it==0) "Nonaktif" else "$it menit" }
            listOf("Minum" to p.waterMinutes,"Makan" to p.foodMinutes,"Istirahat" to p.restMinutes).forEachIndexed { i, (name,value) ->
                Pick(name, labels[mins.indexOf(value).coerceAtLeast(0)], labels) { n ->
                    db.editProfile { when(i) {
                        0 -> it.copy(waterMinutes = mins[n])
                        1 -> it.copy(foodMinutes = mins[n])
                        else -> it.copy(restMinutes = mins[n])
                    } }
                }
            }
            Sub("Batas putar balik dapat diatur sebelum merekam atau di tab Statistik saat merekam. Pengingat berhenti jika Android menghentikan layanan.")
        }
    }
}

@Composable
fun SunPanel(at: Geo, date: LocalDate = LocalDate.now()) {
    val sun = daylight(at,date) ?: return
    Panel {
        val v = hub
        Cap("Matahari • " + dateText(date.toString()))
        Metrics("Terbit" to sun.first, "Terbenam" to sun.second)
        Sub("Perkiraan di horizon datar • jam HP ${ZoneId.systemDefault().id}. Medan dan cuaca dapat mengubah waktu terang.")
        Link("Fajar, senja dan zona waktu") { v.push(Screen.FIELD, "sun", date.toString(), at) }
    }
}

@Suppress("DEPRECATION")
@Composable
fun SafetyPage() {
    val ctx = LocalContext.current
    val db = repo
    val v = hub
    val profile = lib.profile
    val current = lib.current
    val plan = lib.plan(current?.plan.orEmpty())
    val live by db.live.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    var watch by remember { mutableStateOf(false) }
    val search = watchPosition(watch)
    val local = search.current
    val cached by produceState<Geo?>(null,current?.id) {
        if (current != null) value = db.path(current.id).lastOrNull()
    }
    val at = listOfNotNull(local?.geo(ctx),live.fix,cached).maxByOrNull { it.time }
    val fresh = currentRecordedPosition(live) && current?.paused == false
    val accuracy = when(at?.time) {
        null -> null
        local?.time -> local?.accuracy?.toDouble()
        live.fix?.time -> live.accuracy.takeIf { fresh }
        else -> null
    }
    var medical by rememberSaveable { mutableStateOf(profile.medical) }
    var contact by rememberSaveable { mutableStateOf(profile.emergency) }
    var edit by rememberSaveable { mutableStateOf(false) }
    Page("Darurat") {
        Panel(bg = Deep) {
            Cap(if (at!=null && (at.time==local?.time || fresh && at.time==live.fix?.time)) "Posisi terkini" else "Posisi terakhir", Lime)
            if (watch && local==null) Sub(search.message,color=white)
            if (at != null) {
                val time = dateText(at.time,"d MMM yyyy HH:mm:ss z")
                val details = (if (at.estimated) "DEM " else "Elevasi ") + meters(at.ele) + " • Akurasi " +
                    (accuracy?.let { "±" + meters(it) } ?: "tidak tersedia")
                Txt(coords(at),23,white,bold)
                Txt("Plus Code • " + plusCode(at),14,white,bold)
                Txt(details,13,white)
                Txt(time,14,white,bold)
                LiveAge(at.time)
                Action("Salin posisi",I.ContentCopy,alt=true) {
                    clipboard.setText(AnnotatedString("${coords(at)}\n$details\n$time"))
                    v.message = "Posisi disalin"
                }
            } else Txt("Belum ada koordinat",18,white,bold)
            Action(if(watch) "Hentikan pencarian GPS" else "Cari posisi sekarang",I.GpsFixed,orange=true) {
                if (watch) watch = false
                else v.locate { ok ->
                    watch = ok
                    if (!ok || !ctx.gpsOn()) v.message = "Aktifkan GPS dan izinkan lokasi presisi"
                }
            }
        }
        Panel {
            Cap("Identitas • ${profile.name}")
            if (edit) {
                Field("Kontak darurat",contact) { contact = it.take(400) }
                Field("Alergi, obat dan catatan medis",medical,multi=true) { medical = it.take(2000) }
                Sub("Data ini tersimpan di HP dan termasuk dalam cadangan pribadi.")
                Action("Simpan di perangkat",I.Check) {
                    db.editProfile { it.copy(medical = medical.trim(),emergency = contact.trim()) }
                    edit = false
                }
            } else {
                if (!plan?.emergency.isNullOrBlank()) Txt("Tim • " + plan?.emergency,16,ink,bold)
                Txt(profile.emergency.ifBlank { "Kontak belum diisi" },17,ink,bold)
                Txt(profile.medical.ifBlank { "Catatan medis belum diisi" },15)
                Link("Edit identitas darurat") { edit = true }
            }
        }
        EmergencyCard(at)
        Panel {
            Item("Mode tersesat","Acuan terakhir, kompas dan jejak",I.Explore) { v.push(Screen.ORIENT) }
            Item("Latihan kondisi darurat","Coba tiga situasi tanpa menjalankan GPS",I.School) { v.push(Screen.DRILL) }
        }
        TorchPanel()
        if (at != null) SunPanel(at)
    }
}

@Composable
private fun LiveAge(timestamp: Long) {
    var time by remember { mutableLongStateOf(now()) }
    LaunchedEffect(Unit) { while(isActive) { time = now(); delay(5000) } }
    val age = (time-timestamp)/1000
    Txt(when {
        age < 0 -> "Periksa jam HP"
        age > 60 -> "Data lama • ${age/60} menit lalu"
        else -> "Diterima $age detik lalu"
    }, 13, Lime)
}

internal val sosUnits = listOf(1,1,1,3,3,3,1,1,1)

@Composable
private fun TorchPanel() {
    val ctx = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val camera = remember { ctx.getSystemService(CameraManager::class.java) }
    var mode by remember { mutableIntStateOf(0) }
    var pending by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf("") }
    val permission = rememberLauncherForActivityResult(RequestPermission()) {
        if (it) mode = pending else error = "Izin kamera diperlukan untuk LED. Haula tidak mengambil gambar."
    }
    fun start(n: Int) {
        error = ""
        pending = n
        if (ctx.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) mode = n
        else permission.launch(Manifest.permission.CAMERA)
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _,event -> if (event == Lifecycle.Event.ON_PAUSE) mode = 0 }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(mode) {
        if (mode == 0 || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@LaunchedEffect
        var owned: String? = null
        try {
            val id = camera.cameraIdList.first {
                val c = camera.getCameraCharacteristics(it)
                c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            }
            camera.setTorchMode(id,true)
            owned = id
            if (mode == 1) awaitCancellation()
            while(isActive) {
                sosUnits.forEachIndexed { i,n ->
                    camera.setTorchMode(id,true)
                    delay(300L*n)
                    camera.setTorchMode(id,false)
                    delay(if (i==8) 2100L else 300L)
                }
            }
        } catch(e: CancellationException) { throw e }
        catch(_: Exception) { mode = 0; error = "LED tidak tersedia atau kamera sedang dipakai." }
        finally { owned?.let { runCatching { camera.setTorchMode(it,false) } } }
    }
    Panel {
        Cap("Sinyal cahaya")
        Sub("SOS menyalakan LED berkedip. Hindari jika sensitif terhadap kilatan. Tidak ada pesan atau panggilan yang dikirim.",color=warn)
        if (mode == 0) {
            Action("Nyalakan senter", I.FlashlightOn,alt=true) { start(1) }
            Action("Kedipkan SOS", I.Warning,orange=true) { start(2) }
        } else Action("Matikan lampu",I.FlashlightOff,orange=true) { mode = 0 }
        if (error.isNotBlank()) Sub(error,color=warn)
        Sub("Lampu mati saat meninggalkan layar Darurat.")
    }
}
