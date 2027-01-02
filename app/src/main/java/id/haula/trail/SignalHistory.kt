package id.haula.trail

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import kotlin.math.*

internal data class SignalSample(val second:Long,val power:Float?,val accuracy:Float?,val used:Int)

internal class SignalTimeline {
    private val log=ArrayDeque<SignalSample>()
    fun add(row:SignalSample):List<SignalSample>{
        if(log.isNotEmpty() && row.second<log.last().second) log.clear()
        if(log.lastOrNull()?.second==row.second) log.removeLast()
        while(log.isNotEmpty() && row.second-log.first().second>=60L) log.removeFirst()
        log.addLast(row)
        return log.toList()
    }
}

@Composable
internal fun SignalHistory(signal:PositionSearch,time:Long) {
    val timeline=remember { SignalTimeline() }
    val sky=signal.sky
    val history=remember(time/1000L,sky?.median,sky?.used,signal.current?.accuracy) {
        timeline.add(SignalSample(time/1000L,sky?.median,signal.current?.accuracy,sky?.used ?: 0))
    }
    val line=ink
    val mapColor=accent
    val other=if(card.luminance()>.4f) androidx.compose.ui.graphics.Color(0xffa55103)
        else androidx.compose.ui.graphics.Color(0xfff8b634)
    Cap("Langit dan sinyal")
    if(sky!=null) {
        val letters=remember { android.graphics.Paint(1).apply { textAlign=android.graphics.Paint.Align.CENTER } }
        Canvas(Modifier.fillMaxWidth().height(164.dp).semantics {
            contentDescription="Diagram satelit. ${sky.used} dari ${sky.total} satelit dipakai."
        }) {
            val c=center
            val radius=size.minDimension*.395f
            for(i in 1..3) drawCircle(line.copy(alpha=.3f),radius*i/3,c,style=Stroke(1.dp.toPx()))
            drawLine(line.copy(alpha=.25f),c.copy(y=c.y-radius),c.copy(y=c.y+radius))
            drawLine(line.copy(alpha=.25f),c.copy(x=c.x-radius),c.copy(x=c.x+radius))
            letters.color=line.toArgb()
            letters.textSize=11.dp.toPx()
            for((i,t) in listOf("U","T","S","B").withIndex()){
                val a=i*PI/2
                drawContext.canvas.nativeCanvas.drawText(t,c.x+sin(a).toFloat()*(radius+10.dp.toPx()),
                    c.y-cos(a).toFloat()*(radius+10.dp.toPx())+4.dp.toPx(),letters)
            }
            for(used in listOf(false,true)) for(s in sky.satellites) {
                if(s.used!=used || s.az !in 0f..360f || s.elevation !in 0f..90f) continue
                val r=radius*(1f-s.elevation/90f)
                val at=c+Offset(sin(s.az*RAD).toFloat()*r,-cos(s.az*RAD).toFloat()*r)
                val size=if(s.cn>=32) 4.dp.toPx() else 3.dp.toPx()
                if(used) drawCircle(mapColor,size,at)
                else drawCircle(other,size,at,style=Stroke(1.2.dp.toPx()))
            }
        }
        Sub("Utara di atas • pusat tepat di atas kepala. Titik penuh dipakai GPS, lingkaran kosong hanya terlihat.")
        Metrics("Dipakai" to "${sky.used}/${sky.total}","C/N₀ median" to (sky.median?.let { num(it.toDouble(),1) } ?: "—"),
            "≥32 dB-Hz" to sky.strong.toString())
    } else Sub("Menunggu data satelit dari ponsel.")
    val status=history.last()
    val strength=status.power?.let {num(it.toDouble(),1)+" dB-Hz"} ?: "belum tersedia"
    val radius=status.accuracy?.let {meters(it.toDouble())} ?: "belum tersedia"
    Canvas(Modifier.fillMaxWidth().height(64.dp).semantics {
        contentDescription="60 detik terakhir. Sinyal $strength. Akurasi HP $radius."
    }){
        val right=history.last().second
        for(i in 0..2) drawLine(line.copy(alpha=.18f),Offset(0f,i*size.height/2),Offset(size.width,i*size.height/2))
        for(p in history) {
            val x=size.width*(59-(right-p.second))/59f
            p.power?.let { drawLine(mapColor,Offset(x,size.height),Offset(x,size.height*(1f-(it/60f).coerceIn(0f,1f))),2.dp.toPx()) }
            p.accuracy?.let { drawCircle(other,2.dp.toPx(),Offset(x,size.height*(1f-(it/60f).coerceIn(0f,1f)))) }
        }
    }
    Sub("60 detik terakhir • batang sinyal 0–60 dB-Hz • titik akurasi HP 0–60 m. Celah menandakan data belum tersedia.")
}
