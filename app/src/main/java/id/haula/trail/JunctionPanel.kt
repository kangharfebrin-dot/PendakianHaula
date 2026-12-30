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

@Composable
internal fun JunctionBadge(fork:TrailFork,modifier:Modifier=Modifier) {
    val hi=accent
    val line=muted
    Canvas(modifier.size(62.dp).clip(pill).background(soft).padding(6.dp)) {
        val r=size.minDimension*.44f
        fun point(arm:Int,extra:Double=0.0,ratio:Float=1f):Offset {
            val a=(fork.arms[arm]-fork.arms[fork.entry]+180+extra)*RAD
            return center+Offset(sin(a).toFloat(),-cos(a).toFloat())*r*ratio
        }
        for (i in fork.arms.indices) drawLine(line,center,point(i),2.dp.toPx(),StrokeCap.Round)
        for (i in listOf(fork.entry,fork.exit)) drawLine(hi,center,point(i),4.dp.toPx(),StrokeCap.Round)
        for (a in listOf(-28.0,28.0)) drawLine(hi,point(fork.exit),point(fork.exit,a,.7f),3.dp.toPx(),StrokeCap.Round)
        drawCircle(hi,4.dp.toPx(),center)
    }
}

@Composable
internal fun RouteReview(t:Trail) {
    val v=hub
    val ctx=LocalContext.current
    var expanded by rememberSaveable(t.id) { mutableStateOf(v.dest.tool in listOf("review","H01","H06")) }
    val report by produceState<RouteAudit?>(null,t.id) {
        value=withContext(Dispatchers.Default) { inspectTrack(t.points) { ensureActive() } }
    }
    Panel {
        val audit=report
        val hint=if (audit==null) "Memeriksa titik…" else
            "${audit.count} temuan • ${audit.breaks} jeda segmen • ${audit.estimated} elevasi taksiran"
        SwitchRow("Kondisi GPX & simpang",expanded,hint) { expanded=it }
        if (expanded && audit!=null) {
            var cap by rememberSaveable { mutableIntStateOf(4) }
            Sub("${audit.unknown} titik tanpa elevasi. Jarak lebih dari 350 m antartitik dan perubahan ekstrem ditandai untuk diperiksa. GPX tetap utuh.")
            audit.flags.take(cap).forEach { flag->
                Item(flag.kind,"Titik ${flag.index+1} • ${flag.detail}",I.Info) {
                    v.push(Screen.MAP,t.id,"survey",t.points[flag.index])
                }
            }
            if (cap<audit.flags.size) Link("Temuan lain") { cap+=8 }
            if (audit.count>audit.flags.size) Sub("Maksimal 160 temuan ditampilkan.")
            Cap("Simpang di sepanjang jalur")
            val result by produceState<Result<TrailForks>?>(null,t.id) {
                value=runCatching { ctx.assets.forks(t.points) }
            }
            val all=result?.getOrNull()
            if (result==null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else if (all==null) Note("Data simpang tidak terbaca.",true)
            else {
                var limit by rememberSaveable { mutableIntStateOf(6) }
                if (all.partial) Note("Cakupan pemeriksaan sebagian.",true)
                if (all.list.isEmpty()) Sub("Tidak ada simpang yang dapat dipastikan dari data ini.")
                for (j in all.list.take(limit)) Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=tight) {
                    JunctionBadge(j)
                    Item(j.label,"${trailDistance(j.along)} • Segmen ${j.leg+1} • ${j.arms.size} cabang",mod=Modifier.weight(1f)) {
                        v.push(Screen.MAP,t.id,"fork",j.at)
                    }
                }
                if (all.list.size>limit) Link("Simpang lainnya") { limit+=8 }
            }
            Sub("Arah dibaca dari jalur masuk GPX. Ikuti tanda setempat dan periksa izin lintasan.")
        }
    }
}

@Composable
internal fun JunctionCard(fork:TrailFork,remaining:Double,click:()->Unit) {
    Row(Modifier.widthIn(max=255.dp).clip(round).background(card).clickable(onClick=click).padding(8.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=tight) {
        JunctionBadge(fork)
        Column {
            Txt(fork.label,15,accent,bold)
            Sub("Simpang • "+meters(remaining))
        }
    }
}
