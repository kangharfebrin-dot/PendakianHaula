package id.haula.trail

import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import kotlin.math.*

internal class IdleControls(val delayMs:Long,val minimal:Boolean) {
    var visible by mutableStateOf(!minimal)
    var epoch by mutableIntStateOf(0)
    var down by mutableStateOf(false)
    fun show(){ visible=true;epoch++ }
    fun expire(token:Int) {
        if(!down && token==epoch && delayMs>0) visible=false
    }
}

@Composable
internal fun idleControls(minimal:Boolean=false):IdleControls {
    val setting=lib.profile.field.graphics
    val context=LocalContext.current
    val spoken=context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled==true
    val time=if(spoken) 0L else when(setting.hideAfter) {1->5000L;2->10000L;3->20000L;else->if(minimal) 6500L else 0L}
    val controls=remember(time,minimal,spoken) { IdleControls(time,minimal && !spoken) }
    val token=controls.epoch
    LaunchedEffect(controls,token,controls.down) {
        if(time>0 && controls.visible && !controls.down) {
            delay(time)
            controls.expire(token)
        }
    }
    return controls
}

internal fun Modifier.revealOnTouch(state:IdleControls):Modifier=if(state.delayMs==0L) this else pointerInput(state) {
    try {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed=false,pass=PointerEventPass.Initial)
            state.down=true
            // The same event continues to the map and gesture detectors.
            state.show()
            do { val e=awaitPointerEvent(PointerEventPass.Final) } while(e.changes.any { it.pressed })
            state.down=false
        }
    } finally { state.down=false }
}

@Composable
internal fun tapFeedback(click:()->Unit):()->Unit {
    val g=LocalLibrary.current.profile.field.graphics
    val haptic=LocalHapticFeedback.current
    if(!g.feedback) return click
    return {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        click()
    }
}

internal val shortcutNames=listOf("Medan 3D","Periksa GPS","Kompas","Jelajah Bumi","Ukur jarak","Grafis")
internal fun Graphics.opacity():Float=if(outdoor) 1f else when(panel){ 1 -> .93f; 2 -> .84f;else->1f }
internal fun Graphics.dockOffset(compact:Boolean)=if(compact) 0 else when(dock){1->42;2->84;else->0}

@Composable
internal fun ControlsPanel() {
    val db=repo
    val f=lib.profile.field
    val g=f.graphics
    fun update(change:(Graphics)->Graphics)=db.fieldEdit { it.copy(graphics=change(it.graphics)) }
    Panel {
        Cap("Kontrol peta")
        ControlPreview(g,f.hand)
        val timing=listOf("Selalu terlihat","5 detik","10 detik","20 detik")
        Pick("Sembunyikan setelah",timing[g.hideAfter.coerceIn(timing.indices)],timing) { i->update { it.copy(hideAfter=i) } }
        Sub("Sentuh layar untuk menampilkan kembali. Tombol rekam dan peringatan GPS tetap tersedia.")
        val side=listOf("Biasa","Tangan kiri","Tangan kanan")
        Pick("Sisi tombol",side[f.hand.coerceIn(side.indices)],side) { i->db.fieldEdit { it.copy(hand=i) } }
        val heights=listOf("Bawah","Naik sedikit","Lebih tinggi")
        Pick("Tinggi tombol lokasi",heights[g.dock.coerceIn(heights.indices)],heights) { i->update { it.copy(dock=i) } }
        Pick("Pintasan di atas penanda",shortcutNames[g.shortcut.coerceIn(shortcutNames.indices)],shortcutNames) { i->update { it.copy(shortcut=i) } }
        val levels=listOf("Pekat","Sedikit tembus","Transparan")
        Pick("Latar tombol dan status",levels[g.panel.coerceIn(levels.indices)],levels) { i->update { it.copy(panel=i) } }
        SwitchRow("Utara saat berpindah tampilan",g.keepNorth,"Matikan untuk mempertahankan sudut putar dari peta, Bumi atau Medan 3D.") { b->update { it.copy(keepNorth=b) } }
        SwitchRow("Kontras luar ruang",g.outdoor,"Pertegas teks dan gunakan latar pekat. Kecerahan sistem tetap sama.") { b->update { it.copy(outdoor=b) } }
        SwitchRow("Getaran tombol",g.feedback,"Mengikuti izin dan setelan getar perangkat.") { b->update { it.copy(feedback=b) } }
        SwitchRow("Navigasi minimalis",g.minimal,"Mulai dengan kontrol ringkas di peta dan saat merekam. Sentuh layar untuk membuka alat.") { b->update { it.copy(minimal=b) } }
    }
}

@Composable
private fun ControlPreview(g:Graphics,hand:Int) {
    val base=card.copy(alpha=g.opacity())
    val green=accent
    Box(Modifier.fillMaxWidth().height(134.dp).background(Color(0xffcee1cb),small)) {
        Canvas(Modifier.fillMaxSize()) {
            val w=size.width; val h=size.height
            val band=Path().apply {
                moveTo(w*.35f,h)
                cubicTo(w*.54f,h*.54f,w*.22f,h*.44f,w*.67f,0f)
            }
            drawPath(band,Color.White,style=androidx.compose.ui.graphics.drawscope.Stroke(6.dp.toPx()))
            drawPath(band,Color(0xffc54a0b),style=androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
            drawCircle(Color.White,8.dp.toPx(),Offset(.42f*w,.56f*h))
            drawCircle(Color(0xff1c65cd),5.5.dp.toPx(),Offset(.42f*w,.56f*h))
        }
        Box(Modifier.align(Alignment.TopCenter).padding(8.dp)) { Tag("Pratinjau • GPS ±6 m",ink,card) }
        Column(Modifier.align(if(hand==1)Alignment.BottomStart else Alignment.BottomEnd)
            .padding(start=10.dp,end=10.dp,bottom=(7+g.dockOffset(false)/3).dp),verticalArrangement=tight) {
            Box(Modifier.size(36.dp).background(base,pill),contentAlignment=Alignment.Center) {
                Ic(quickIcon(g.shortcut),green,19)
            }
            Box(Modifier.size(36.dp).background(Deep,pill),contentAlignment=Alignment.Center) { Ic(I.MyLocation,Lime,20) }
        }
    }
}
internal fun quickIcon(i:Int)=when(i) {
    1 -> I.GpsFixed
    2 -> I.Explore
    3 -> I.Public
    4 -> I.Straighten
    5 -> I.Tune
    else -> I.Terrain
}
