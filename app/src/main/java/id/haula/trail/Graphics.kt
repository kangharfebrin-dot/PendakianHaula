package id.haula.trail

import android.os.Build
import android.os.PowerManager
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable

// Each field is optional in pre-4.2 profiles, including profiles inside local backups.
@Serializable
data class Graphics(
    val quality:Int=0, val fps:Int=0, val terrain:Int=0, val crisp:Boolean=true,
    val shadow:Int=1, val sun:Boolean=false, val camera:Int=1, val rate:Int=0,
    val autoFollow:Boolean=false, val full:Boolean=false, val save:Boolean=true,
) {
    fun intervalMs(reduced:Boolean) = if (reduced || fps==1 || quality==1) 33L else 16L
    fun detail(reduced:Boolean) = if (reduced) 1 else when(terrain) {
        1 -> 2
        2 -> maxOf(3,quality)
        else -> quality.coerceIn(0,4)
    }
}

internal val cameraNames = listOf("Ikhtisar","Ikuti","Drone","Pendaki","Sinematik","Bebas")
internal val qualityNames = listOf("Otomatis","Hemat","Seimbang","HD","Ultra")
internal val speedOrder = listOf(6,5,0,1,2,3,4)

@Composable
internal fun GraphicsLink() {
    val v=hub
    val g=lib.profile.field.graphics
    Item("Peta dan grafis",qualityNames[g.quality.coerceIn(0,4)]+" • Kamera, daya dan tur", I.Layers) {
        v.push(Screen.GRAPHICS)
    }
}

@Composable
internal fun GraphicsPage() {
    val db=repo
    val g=lib.profile.field.graphics
    fun change(update:(Graphics)->Graphics) = db.fieldEdit { it.copy(graphics=update(it.graphics)) }
    Page("Peta dan grafis") {
        Panel {
            Cap("Gambar")
            @Composable fun row(title:String, names:List<String>,i:Int, update:(Int)->Unit) =
                Pick(title,names[i.coerceIn(names.indices)],names,update)
            row("Kualitas grafis",qualityNames,g.quality) { i->change { it.copy(quality=i) } }
            row("Batas animasi",listOf("Otomatis","30 FPS","60 FPS"),g.fps) { i->change { it.copy(fps=i) } }
            row("Detail medan",listOf("Otomatis","Standar","Tinggi"),g.terrain) { i->change { it.copy(terrain=i) } }
            row("Bayangan lereng",listOf("Mati","Ringan","Detail"),g.shadow) { i->change { it.copy(shadow=i) } }
            SwitchRow("Ketajaman jalur tinggi",g.crisp,"Perjelas garis GPX di atas kontur dan foto.") { b-> change { it.copy(crisp=b) } }
            SwitchRow("Cahaya mengikuti waktu",g.sun,"Gunakan arah matahari saat membuka medan.") { b->change { it.copy(sun=b) } }
        }
        Panel {
            Cap("Tur dan navigasi")
            Pick("Kamera awal",cameraNames[g.camera.coerceIn(0,5)],cameraNames) { i->change { it.copy(camera=i) } }
            Sub("Enam pilihan kamera untuk Medan 3D. Ikhtisar dan Bebas juga berlaku di peta dan globe.")
            val speeds=speedOrder.map { playLabels[it] }
            Pick("Kecepatan awal",playLabels.getOrNull(g.rate) ?: speeds[2],speeds) { i->change { it.copy(rate=speedOrder[i]) } }
            SwitchRow("Kembali mengikuti",g.autoFollow,"Ikuti indikator 8 detik setelah jari dilepas dari layar.") { b->change { it.copy(autoFollow=b) } }
            SwitchRow("Buka peta layar penuh",g.full,"Tekan Kembali untuk memunculkan kontrol.") { b->change { it.copy(full=b) } }
            SwitchRow("Hemat baterai otomatis",g.save,"Ringankan grafis saat baterai menipis, hemat daya aktif, atau merekam.") { b->change { it.copy(save=b) } }
            Sub("Suhu dan memori dapat membatasi tampilan. Ketelitian rekaman GPS tetap sama.")
        }
        PerformancePanel()
        Link("Pulihkan pengaturan grafis") { change { Graphics() } }
    }
}

@Composable
internal fun reducedGraphics(g:Graphics):Boolean {
    val ctx=LocalContext.current
    val recording by repo.recording.collectAsStateWithLifecycle()
    val threshold=lib.profile.lowBattery
    var reduce by remember { mutableStateOf(false) }
    LaunchedEffect(g.save,threshold,recording) {
        val power=ctx.getSystemService(PowerManager::class.java)
        val battery=ctx.getSystemService(android.os.BatteryManager::class.java)
        while (true) {
            val hot=Build.VERSION.SDK_INT>=29 &&
                runCatching { power.currentThermalStatus>=PowerManager.THERMAL_STATUS_MODERATE }.getOrDefault(false)
            val low=battery.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY) in 1..threshold
            reduce = hot || (g.save && (power.isPowerSaveMode || low || recording))
            delay(8000)
        }
    }
    return reduce
}
