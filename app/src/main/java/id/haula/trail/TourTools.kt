package id.haula.trail

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/** Restrict the shortcut to the transport. A horizontal map pan must
 * always release the camera, never seek the timeline. */
internal fun Modifier.tourSwipe(player:RoutePlayer)=pointerInput(player) {
    awaitEachGesture {
        val first=awaitFirstDown(requireUnconsumed=false,pass=PointerEventPass.Initial)
        var dragging=false
        while(true) {
            val event=awaitPointerEvent(PointerEventPass.Initial)
            val p=event.changes.singleOrNull()?.takeIf { it.id==first.id } ?: break
            val delta=p.position-first.position
            if(!dragging) {
                if(abs(delta.y)>maxOf(viewConfiguration.touchSlop,abs(delta.x))) break
                dragging=abs(delta.x)>viewConfiguration.touchSlop
            }
            if(dragging) p.consume()
            if(!p.pressed) {
                if(dragging && abs(delta.x)>abs(delta.y)) {
                    if(delta.x < -22.dp.toPx() && player.canRewind) player.rewind(if(delta.x < -64.dp.toPx())30 else 10)
                    if(delta.x > 22.dp.toPx()) player.toggle()
                }
                break
            }
        }
    }
}

@Composable
internal fun TourTools(player:RoutePlayer,close:()->Unit) {
    val route=player.route ?: return
    val v=hub
    val point=player.readout
    val a=player.markA
    val current=player.marked
    val near=player.favorites.firstOrNull { abs(it-point.index)<.0001 }
    AlertDialog(onDismissRequest=close,title={Txt("Kendali tur",19,ink,bold)},confirmButton={
        TextButton(onClick=close) { Txt("Selesai",15,accent,bold) }
    },text={
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement=tight) {
            SwitchRow("Tur adaptif",player.adaptive,if(player.rate==7)"Waktu Asli dipertahankan. Hanya kamera yang menyesuaikan."
                else "Melambat di belokan, pos dan simpang yang dikenali.") {player.adaptive=it}
            Row(Modifier.fillMaxWidth(),horizontalArrangement=gap) {
                for(sec in listOf(10,30)) Action("−$sec dtk",I.Replay,Modifier.weight(1f),
                    alt=true,enabled=player.canRewind) {player.rewind(sec);close()}
            }
            Sub("Geser angka kecepatan ke kiri untuk mundur atau ke kanan untuk putar dan jeda.")
            Line()
            when {
                current!=null -> {
                    Cap("Ulang A–B • "+trailDistance(current.length))
                    Link("Akhiri ulang A–B") {player.clearLoop();close()}
                }
                a==null -> Link("Tandai A • "+trailDistance(point.along)) {player.startLoop();close()}
                else -> {
                    Sub("A • "+trailDistance(route.point(a).along)+" dari awal. Geser grafik atau lanjutkan tur sebelum memilih B.")
                    Link("Tandai B dan ulangi") {
                        if(!player.endLoop()) v.message="Pilih dua titik berjarak minimal 1 m dalam satu segmen."
                        close()
                    }
                    Link("Batal memilih A") { player.clearLoop() }
                }
            }
            Line()
            Cap("Bagian favorit")
            Link(if(near==null)"Simpan titik tur ini" else "Lepas titik ini dari favorit") {
                player.favorite(near ?: player.head.value.index)
            }
            for(index in player.favorites) {
                val fav=route.point(index)
                Item(trailDistance(fav.along),"Segmen "+(fav.segment+1)+" • "+meters(fav.at.ele),I.Star) {
                    player.jumpStar(index);close()
                }
            }
            Sub("Favorit hanya menandai posisi di tur ini. GPX asli tetap utuh.")
        }
    })
}
