package id.haula.trail

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.*
import kotlin.math.*
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

internal val FieldSetup.touchSize get()=if (gloves || rain) 58 else 48

/** In-memory poses only. No map views, bitmaps or history on disk. */
internal class MapVisitHistory {
    private val queue=ArrayDeque<MapPlane>()
    private fun similar(a: MapPlane,b:MapPlane) = distance(a.center,b.center)<max(2.0,a.metersPerPixel(a.center)*6) &&
        abs(a.zoom-b.zoom)<.1 && abs(signedAngle(a.angle-b.angle))<2.0
    fun add(p:MapPlane) {
        if (!p.center.valid() || queue.lastOrNull()?.let { similar(it,p) }==true) return
        if (queue.size>=16) queue.removeFirst()
        queue.addLast(p)
    }
    fun previous(p:MapPlane):MapPlane? {
        while (queue.isNotEmpty()) {
            val prior=queue.removeLast()
            if (!similar(prior,p)) return prior
        }
        return null
    }
    fun clear() = queue.clear()
}
internal fun Hub.restoreVisit(view:HaulaMap) {
    val old=views.previous(view.plane)
    if (old==null) message="Belum ada tampilan lain"
    else {
        view.manualTurn()
        view.manualCamera()
        view.restore(old.center,old.zoom,old.angle)
    }
}

internal fun Modifier.redDisplay(enabled:Boolean):Modifier=if (!enabled) this else drawWithCache {
    // Map luminance to warm red. Keep a little green for legibility of thin lines.
    val paint=Paint().apply {
        colorFilter=ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
            .23f,.68f,.09f,0f,0f,
            .04f,.105f,.015f,0f,0f,
            .015f,.032f,.003f,0f,0f,
            0f,0f,0f,1f,0f
        )))
    }
    onDrawWithContent {
        val c=drawContext.canvas
        c.saveLayer(Rect(Offset.Zero,size),paint)
        try { drawContent() } finally { c.restore() }
    }
}

@Composable
internal fun QuickTools(map:HaulaMap?,modifier:Modifier,onMove:()->Unit) {
    val v=hub
    val db=repo
    val f=lib.profile.field
    var target by remember { mutableStateOf<Geo?>(null) }
    if (map==null) return
    Box(modifier) {
        Glyph(I.Apps,"Alat cepat peta",Deep,Lime,f.touchSize) { target=map.centerPoint }
    }
    val p=target ?: return
    val spot by produceState<Double?>(null,p) { value=withContext(Dispatchers.IO) { db.terrain?.elevation(p) } }
    Dialog({ target=null },properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Box(Modifier.fillMaxSize().clickable { target=null }) {
            val side=when(f.hand) { 1->Alignment.BottomStart; 2->Alignment.BottomEnd; else->Alignment.BottomCenter }
            Column(Modifier.align(side).padding(10.dp).widthIn(max=394.dp).fillMaxWidth().clip(jumbo)
                .background(card).redDisplay(f.red).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement=tight) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Cap("Pusat peta")
                        Txt(coords(p),16,ink,bold)
                        Sub("Elevasi medan ≈ "+meters(spot))
                    }
                    Glyph(I.Close,"Tutup alat cepat",sz=f.touchSize){ target=null }
                }
                fun go(s:Screen,at:Geo?=null) { target=null; v.push(s,at=at) }
                Row(horizontalArrangement=tight) {
                    Action("Kompas",I.Explore,Modifier.weight(1f),alt=true){go(Screen.FIELD,p)}
                    Action("Tandai",I.Place,Modifier.weight(1f)){go(Screen.PIN,p)}
                }
                Row(horizontalArrangement=tight) {
                    Action("Periksa GPS",mod=Modifier.weight(1f),alt=true){go(Screen.DEVICE)}
                    Action("Darurat",I.HealthAndSafety,Modifier.weight(1f),orange=true){go(Screen.SAFETY)}
                }
                if(f.graphics.shortcut!=0) Action("Medan 3D",I.Terrain,alt=true) {
                target=null
                val plane=map.plane
                v.changeView(Screen.TERRAIN,v.dest.id,p,"Pusat peta",plane.angle,
                    plane.metersPerPixel(p)*min(map.viewportWidth,map.viewportHeight))
            }
            Action("Mode tersesat",I.Explore,alt=true) { go(Screen.ORIENT) }
                Action("Tampilan sebelumnya",I.Undo,alt=true) {
                    target=null;onMove();v.restoreVisit(map)
                }
                Action("Mode lapangan",I.Tune,alt=true) { go(Screen.FIELD_OPTIONS) }
            }
        }
    }
}
