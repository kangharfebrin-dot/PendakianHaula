package id.haula.trail

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.*

@Composable
internal fun GroundInspector(hit:Pair<Geo,FieldSlope?>,dismiss:()->Unit,center:()->Unit) {
    val v=hub
    val (at,s)=hit
    AlertDialog(onDismissRequest=dismiss,title={Text("Titik medan")},
        text={ Column(verticalArrangement=gap) {
            Txt(coords(at),15,ink,bold)
            Txt(meters(at.ele)+" • "+(s?.let { num(it.degrees,1)+"°" } ?: "Kemiringan tidak tersedia"),15,ink,bold)
            Sub(s?.downhill?.let { "Arah turun "+headingText(it) } ?: "Arah turun belum dapat ditentukan.")
            Sub("Perkiraan dari elevasi medan"+(s?.let { " • jarak sampel "+meters(it.spacing) } ?: "")+".")
            Link("Simpan sebagai penanda") { dismiss();v.push(Screen.PIN,at=at) }
        } },
        confirmButton={TextButton(onClick=center) { Text("Pusatkan di sini") }},
        dismissButton={TextButton(onClick=dismiss) { Text("Tutup") }})
}

@Composable
internal fun FreeCamera(pose:TerrainPose,move:(TerrainPose)->Unit) {
    var open by remember { mutableStateOf(false) }
    Link(if(open) "Tutup kendali kamera" else "Kamera bebas • atur arah dan kemiringan") { open=!open }
    if(!open) return
    val bearing=signedAngle(-pose.angle.toDouble()).toFloat()
    Sub("Arah pandang • "+headingText(bearing.toDouble()))
    Slider(bearing, {move(pose.copy(angle=-it))},
        Modifier.semantics {contentDescription="Arah pandang 3D"},valueRange=-180f..180f)
    Sub("Kemiringan kamera • "+num(pose.tilt.toDouble(),0)+"°")
    Slider(pose.tilt.coerceIn(12f,86f),{move(pose.copy(tilt=it))},
        Modifier.semantics {contentDescription="Kemiringan kamera 3D"},valueRange=12f..86f)
    Sub("Pembesaran • "+num(pose.zoom.toDouble(),1)+"×")
    Slider(pose.zoom.coerceIn(.6f,8f),{move(pose.copy(zoom=it))},
        Modifier.semantics {contentDescription="Pembesaran kamera 3D"},valueRange=.6f..8f)
    Link("Luruskan ke utara dan pusatkan") { move(pose.copy(angle=0f,x=0f,y=0f)) }
}
