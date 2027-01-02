package id.haula.trail

import android.os.Build
import android.os.PowerManager
import androidx.compose.material.icons.outlined.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable

// Keep the original positional parameters first. All additions have defaults for older local backups.
@Serializable
data class Graphics(
    val quality:Int=0, val fps:Int=0, val terrain:Int=0, val crisp:Boolean=true,
    val shadow:Int=1, val sun:Boolean=false, val camera:Int=1, val rate:Int=0,
    val autoFollow:Boolean=false, val full:Boolean=false, val save:Boolean=true,
    val hideAfter:Int=0,val dock:Int=0,val shortcut:Int=0,val panel:Int=0,
    val outdoor:Boolean=false,val feedback:Boolean=false,val minimal:Boolean=false,
    val keepNorth:Boolean=false,
    val adaptiveTour:Boolean=false, val stepHint:Boolean=false, val smoothGps:Boolean=true,
) {
    fun intervalMs(reduced:Boolean) = if (reduced || fps==1 || quality==1) 33L else 16L
    fun intervalAt(pressure:Int)=if(pressure>=3) 50L else intervalMs(pressure>=2)
    fun detail(reduced:Boolean) = if (reduced) 1 else when(terrain) {
        1 -> 2
        2 -> maxOf(3,quality)
        else -> quality.coerceIn(0,4)
    }
}

internal val cameraNames = listOf("Ikhtisar","Ikuti","Drone","Pendaki","Sinematik","Bebas")
internal val qualityNames = listOf("Otomatis","Hemat","Seimbang","HD","Ultra")
internal val speedOrder = listOf(6,5,0,8,1,9,2,10,3,11,4)

@Composable
internal fun GraphicsLink() {
    val v=hub
    val g=lib.profile.field.graphics
    Item("Peta dan grafis",qualityNames[g.quality.coerceIn(0,4)]+" • Kamera, daya dan tur", I.Layers) {
        v.push(Screen.GRAPHICS)
    }
}

/** Keep the original scrollable content for accessibility and deep links.
 * Positions are relative to a fixed inner column, independent of scrolling. */
@Composable
private fun GraphicsSections(content:@Composable (Int)->Unit) {
    val names=listOf("Gambar","Tur & GPS","Kontrol","Kinerja")
    val scroll=rememberScrollState()
    val scope=rememberCoroutineScope()
    val offsets=remember { mutableStateListOf(0,Int.MAX_VALUE,Int.MAX_VALUE,Int.MAX_VALUE) }
    val active by remember(scroll) { derivedStateOf {
        if(scroll.value>0 && scroll.value==scroll.maxValue) 3
        else offsets.indexOfLast { it<=scroll.value+maxOf(2,scroll.viewportSize/6) }.coerceAtLeast(0)
    } }
    Column(Modifier.fillMaxSize().imePadding()) {
        Top("Peta dan grafis")
        Box(Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=5.dp)) {
            InlineChoices(names,active) { i->
                val y=offsets[i]
                if(y!=Int.MAX_VALUE) scope.launch { scroll.animateScrollTo(y.coerceAtMost(scroll.maxValue)) }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll)) {
            Column(Modifier.fillMaxWidth().padding(horizontal=18.dp).padding(top=6.dp,bottom=30.dp),
                verticalArrangement=Arrangement.spacedBy(14.dp)) {
                for(i in names.indices) Column(Modifier.fillMaxWidth().onPlaced {
                    val y=it.positionInParent().y.toInt()
                    if(offsets[i]!=y) offsets[i]=y
                },verticalArrangement=gap) { content(i) }
            }
        }
    }
}

@Composable
internal fun GraphicsPage() {
    val db=repo
    val g=lib.profile.field.graphics
    fun change(update:(Graphics)->Graphics) = db.fieldEdit { it.copy(graphics=update(it.graphics)) }
    GraphicsSections { section->
        when(section) {
            0 -> Panel {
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
            1 -> Panel {
                Cap("Tur dan navigasi")
                val allCameras=cameraNames+extraCameras
                Pick("Kamera awal",allCameras[g.camera.coerceIn(allCameras.indices)],allCameras,searchable=false) { i->change { it.copy(camera=i) } }
                Sub("Sepuluh pilihan kamera untuk Medan 3D. Ikhtisar dan Bebas juga berlaku di peta dan globe.")
                val speeds=speedOrder.map { playLabels[it] }
                Pick("Kecepatan awal",playLabels.getOrNull(g.rate) ?: speeds[2],speeds,searchable=false) { i->change { it.copy(rate=speedOrder[i]) } }
                SwitchRow("Tur adaptif",g.adaptiveTour,"Sesuaikan kecepatan dan pandangan di tikungan, simpang dan pos. Waktu Asli tetap mengikuti GPX.") { b->change { it.copy(adaptiveTour=b) } }
                SwitchRow("Stabilkan titik GPS",g.smoothGps,"Redam getaran di layar. Lingkaran akurasi tetap berpusat pada bacaan GPS.") { b->change { it.copy(smoothGps=b) } }
                SwitchRow("Sketsa langkah saat GPS hilang",g.stepHint,"Garis ungu hingga 25 detik sejak GPS terakhir. Pegang HP menghadap arah berjalan. Memerlukan kompas, sensor dan izin aktivitas. Tidak masuk rekaman.") { b->change { it.copy(stepHint=b) } }
                SwitchRow("Kembali mengikuti",g.autoFollow,"Ikuti indikator 8 detik setelah jari dilepas dari layar.") { b->change { it.copy(autoFollow=b) } }
                SwitchRow("Buka peta layar penuh",g.full,"Tekan Kembali untuk memunculkan kontrol.") { b->change { it.copy(full=b) } }
                SwitchRow("Hemat baterai otomatis",g.save,"Ringankan grafis saat baterai menipis, hemat daya aktif, atau merekam.") { b->change { it.copy(save=b) } }
                Sub("Suhu dan memori dapat membatasi tampilan. Ketelitian rekaman GPS tetap sama.")
            }
            2 -> ControlsPanel()
            else -> {
                PerformancePanel()
                Link("Pulihkan pengaturan grafis") { change { Graphics() } }
            }
        }
    }
}

@Composable
internal fun graphicsPressure(g:Graphics,task:MapTask):Int {
    val ctx=LocalContext.current
    val recording by repo.recording.collectAsStateWithLifecycle()
    val threshold=lib.profile.lowBattery
    val profile=remember(ctx,task,g.quality) {
        if(g.quality==0) ctx.performance().getInt(task.preference(),0).coerceIn(0,2) else 0
    }
    var reduce by remember { mutableIntStateOf(0) }
    val heat=remember(ctx) { HeatSteps() }
    LaunchedEffect(g.save,threshold,recording) {
        val power=ctx.getSystemService(PowerManager::class.java)
        val battery=ctx.getSystemService(android.os.BatteryManager::class.java)
        while (true) {
            val thermal=if(Build.VERSION.SDK_INT>=29)
                runCatching { power.currentThermalStatus }.getOrDefault(0) else 0
            val low=battery.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY) in 1..threshold
            reduce=maxOf(heat.read(thermal),if(g.save && (power.isPowerSaveMode || low || recording)) 2 else 0)
            delay(8000)
        }
    }
    return maxOf(reduce,profile)
}
