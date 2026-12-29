package id.haula.trail

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import kotlin.math.*
import android.hardware.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.*
import androidx.lifecycle.compose.LocalLifecycleOwner

@Composable
internal fun LevelAndPressure() {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val manager = remember(ctx) { ctx.getSystemService(SensorManager::class.java) }
    val tiltSensor = remember(manager) { manager.getDefaultSensor(Sensor.TYPE_GRAVITY) ?:
        manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) }
    val pressureSensor = remember(manager) { manager.getDefaultSensor(Sensor.TYPE_PRESSURE) }
    var tilt by remember { mutableStateOf<Double?>(null) }
    var pressure by remember { mutableStateOf<Double?>(null) }
    var reference by remember { mutableStateOf<Double?>(null) }
    var start by remember { mutableLongStateOf(0L) }
    var locked by remember { mutableStateOf<Double?>(null) }
    fun reset(p: Double) {
        reference = p
        start = now()
    }
    DisposableEffect(owner,manager) {
        val listener = object : SensorEventListener {
            override fun onAccuracyChanged(s: Sensor?, accuracy: Int) {}
            override fun onSensorChanged(event: SensorEvent) {
                val values = event.values
                if (event.sensor == tiltSensor && values.size >= 3) {
                    val reading = deviceTilt(values[0],values[1],values[2])
                    val last = tilt
                    tilt = if (last == null || reading == null) reading else last*.68 + reading*.32
                } else if (event.sensor == pressureSensor && values.isNotEmpty()) {
                    val p = values[0].toDouble().takeIf { it in 100.0..1200.0 } ?: return
                    if (reference == null) reset(p)
                    pressure = p
                }
            }
        }
        val observer = LifecycleEventObserver { _,e ->
            if (e == Lifecycle.Event.ON_RESUME) {
                tiltSensor?.let { manager.registerListener(listener,it,100000) }
                pressureSensor?.let { manager.registerListener(listener,it,500000) }
            }
            if (e == Lifecycle.Event.ON_PAUSE) {
                manager.unregisterListener(listener)
                tilt = null
                pressure = null
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            manager.unregisterListener(listener)
        }
    }
    Panel {
        Cap("Klinometer • sudut layar")
        val angle = locked ?: tilt
        val fg = accent
        val bg = edge
        val arc = if (angle == null) 0f else angle.toFloat()
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = gap) {
            Canvas(Modifier.size(102.dp)) {
                val r = size.minDimension*.88f
                val p = Offset(size.width*.06f,size.height*.94f)
                for (n in 0..9) {
                    val a = n*10*RAD
                    val v = Offset(cos(a).toFloat(),-sin(a).toFloat())
                    drawLine(bg,p+v*(r*.78f),p+v*r,2.dp.toPx())
                }
                drawLine(bg,p,p+Offset(r,0f),2.dp.toPx())
                drawLine(if (angle == null) bg else fg,p,
                    p+Offset(cos(arc*RAD).toFloat(),-sin(arc*RAD).toFloat())*r,4.dp.toPx(),StrokeCap.Round)
                drawCircle(Clay,6.dp.toPx(),p)
            }
            Column(Modifier.weight(1f)) {
                Txt(angle?.let { num(it,1) + "°" } ?: "—",32,fg,bold)
                Sub(when {
                    tiltSensor == null -> "Sensor gerak tidak tersedia."
                    locked != null -> "Angka ditahan"
                    angle == null -> "Tunggu hingga HP stabil."
                    else -> "Sudut dari bidang datar"
                })
            }
        }
        if (tiltSensor != null)
            Action(if (locked == null) "Tahan sudut" else "Baca lagi", I.Straighten,
                alt = true, enabled = angle != null) { locked = if (locked == null) tilt else null }
        Sub("Letakkan punggung HP sejajar permukaan dan diamkan. Sudut ini menunjukkan kemiringan HP saat diukur.")
    }
    HeightTool(locked)
    Panel {
        Cap("Barometer")
        val p = pressure
        val first = reference
        if (pressureSensor == null) Sub("HP tidak melaporkan sensor tekanan.")
        else if (p == null || first == null) Sub("Menunggu pembacaan sensor…")
        else {
            Metrics("Tekanan saat ini" to (num(p,1) + " hPa"),
                "Sejak " + dateText(start,"HH:mm") to ((if (p > first) "+" else "") + num(p-first,1) + " hPa"))
            Link("Atur ulang acuan") { reset(p) }
        }
        Sub("Perubahan ketinggian juga memengaruhi tekanan. Data hanya berlaku selama panel ini terbuka.")
    }
}

@Composable
private fun HeightTool(locked: Double?) {
    var active by rememberSaveable { mutableStateOf(false) }
    var range by rememberSaveable { mutableStateOf("") }
    var eye by rememberSaveable { mutableStateOf("1,5") }
    var angle by rememberSaveable { mutableStateOf("") }
    fun read(s:String) = s.replace(',','.').toDoubleOrNull() ?: Double.NaN
    Panel {
        SwitchRow("Perkiraan tinggi objek",active,"Klinometer • jarak datar dan sudut ke puncak objek.") { active=it }
        if (active) {
            Sub("Gunakan bila kaki objek sejajar tanah tempatmu berdiri. Sejajarkan sisi panjang HP ke puncak tanpa memiringkannya ke samping, lalu tahan sudut di atas.")
            Field("Jarak mendatar (m)",range,number=true) { range=it }
            Field("Tinggi alat dari tanah (m)",eye,number=true) { eye=it }
            Field("Sudut ke atas (0–85°)",angle,number=true) { angle=it }
            if (locked != null) Link("Gunakan sudut tertahan • "+num(locked,1)+"°") { angle=locked.toString() }
            val h = objectHeight(read(range),read(eye),read(angle))
            if (h != null) Txt("Perkiraan tinggi • "+num(h,1)+" m",17,accent,bold)
            else Sub("Masukkan jarak 0,1–10.000 m, tinggi alat 0–5 m dan sudut ke atas.")
        }
    }
}
