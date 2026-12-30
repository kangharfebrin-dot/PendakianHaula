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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.window.Dialog

@Composable
internal fun EmergencyCard(at:Geo?) {
    val data=lib.profile
    val initial=hub.dest.tool=="H34"
    var expanded by remember { mutableStateOf(initial) }
    var show by remember { mutableStateOf("") }
    Panel {
        SwitchRow("QR darurat",expanded,"Pilih informasi yang boleh dibaca pemindai di dekatmu.") { expanded=it }
        if (expanded) {
            var name by remember { mutableStateOf(false) }
            var phone by remember { mutableStateOf(false) }
            var medical by remember { mutableStateOf(false) }
            var position by remember { mutableStateOf(false) }
            var note by remember { mutableStateOf("") }
            val fix=remember { at }
            if (data.name.isNotBlank()) SwitchRow("Nama",name){name=it}
            if (data.emergency.isNotBlank()) SwitchRow("Kontak",phone){phone=it}
            if (data.medical.isNotBlank()) SwitchRow("Informasi medis",medical){medical=it}
            if (fix!=null && fix.time>0) SwitchRow("Posisi saat kartu dibuka",position,
                "GPS terakhir • "+dateText(fix.time,"dd MMM HH:mm:ss")){position=it}
            Field("Catatan singkat",note,multi=true) {note=it.take(160)}
            val value=emergencyText(data,fix,name,phone,medical,position,note)
            val bytes=value.toByteArray().size
            Cap("Pratinjau • $bytes / ${EmergencyCode.maxBytes} byte")
            if (value.isNotBlank()) Txt(value,14,ink)
            if (bytes>EmergencyCode.maxBytes) Note("Ringkas catatan atau kurangi pilihan. Teks tidak dipotong otomatis.",true)
            Sub("QR berisi teks biasa. Siapa pun dapat memindainya. Tidak ada pesan yang dikirim.")
            Action("Tampilkan QR",I.QrCode,enabled=bytes in 1..EmergencyCode.maxBytes) { show=value }
        }
    }
    if (show.isNotBlank()) Dialog({show=""}) {
        val code=remember(show){ EmergencyCode.matrix(show) }
        Column(Modifier.fillMaxWidth().clip(round).background(Color.White).verticalScroll(rememberScrollState())
            .padding(12.dp),verticalArrangement=tight) {
            Canvas(Modifier.fillMaxWidth().aspectRatio(1f),contentDescription="Kode QR darurat") {
                val n=EmergencyCode.side
                val step=floor(size.minDimension/(n+8))
                val origin=floor((size.minDimension-n*step)/2)
                for (i in code.indices) if (code[i]) drawRect(Color.Black,
                    Offset(origin+i%n*step,origin+i/n*step),Size(step,step))
            }
            Txt(show,14,Color.Black)
            Action("Tutup QR",I.Close){ show="" }
        }
    }
}
