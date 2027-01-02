package id.haula.trail

import android.content.Context
import android.graphics.Bitmap
import androidx.core.graphics.createBitmap
import android.os.Debug
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import kotlinx.coroutines.*
import kotlin.math.*

/** Unpublished pixels only. Handed-off bitmaps can still be retained by HWUI
 * long after composition and must never be reconfigured or recycled here. */
internal class DraftImage {
    private var pending:Bitmap?=null
    fun take(w:Int,h:Int):Bitmap {
        val old=pending
        if(old!=null && old.width==w && old.height==h && old.isMutable && !old.isRecycled) return old
        return createBitmap(w,h,Bitmap.Config.ARGB_8888).also { pending=it }
    }
    fun publish(image:Bitmap) { if(pending===image) pending=null }
}

@OptIn(ExperimentalCoroutinesApi::class)
internal object DrawingQueue {
    // Keep graphics and speculative work bounded. Room, foreground location
    // and journal writes never queue behind the rendering dispatcher.
    val drawing=Dispatchers.Default.limitedParallelism(2)
    val spare=Dispatchers.Default.limitedParallelism(1)
    val recording=Dispatchers.Default.limitedParallelism(1)
    fun active(busy:Boolean)=if(busy) recording else drawing
}

internal data class RuntimeSample(val allocation:Long?,val count:Long?,val blockingMs:Long?) {
    companion object {
        fun read():RuntimeSample {
            fun measure(key:String)=runCatching { Debug.getRuntimeStat(key)?.toLongOrNull()?.takeIf { it>=0 } }.getOrNull()
            return RuntimeSample(measure("art.gc.bytes-allocated"),measure("art.gc.gc-count"),measure("art.gc.blocking-gc-time"))
        }
    }
}
internal class RuntimeChanges {
    private var previous:RuntimeSample?=null
    private var bytes:Long?=null
    private var runs:Long?=null
    private var pauses:Long?=null
    fun add(s:RuntimeSample,reset:Boolean=false) {
        fun advance(last:Long?,before:Long?,value:Long?)=if(reset || value==null || before==null || value<before) last
            else (last ?: 0L)+(value-before)
        bytes=advance(bytes,previous?.allocation,s.allocation)
        runs=advance(runs,previous?.count,s.count)
        pauses=advance(pauses,previous?.blockingMs,s.blockingMs)
        previous=s
    }
    fun describe()=buildString {
        bytes?.let { append("\nAlokasi proses "+num(it/1048576.0,1)+" MiB") }
        runs?.let { append(" • GC $it kali") }
        pauses?.let { append(" • jeda GC $it ms") }
    }
}

internal fun FrameSummary.tier():Int? {
    if(count<120 || dropped>count/5) return null
    val fraction=late.toDouble()/count
    return when {
        fraction>=.20 || p95>44 -> 2
        fraction>=.075 || p95>26 -> 1
        else -> 0
    }
}

internal class HeatSteps {
    private var cooldown=0
    var step=0
        private set
    fun read(status:Int):Int {
        val next=status.coerceIn(0,3)
        if(next>=step) { step=next; cooldown=0 }
        else if(++cooldown>=3) { step--; cooldown=0 }
        return step
    }
}

internal fun Context.performance()=getSharedPreferences("framePolicy",Context.MODE_PRIVATE)
internal fun MapTask.preference()=when(this) {
    MapTask.EARTH_TOUR,MapTask.EARTH -> "globe"
    MapTask.TERRAIN,MapTask.FLY -> "surface"
    else -> "map"
}

@Composable
internal fun ProfileActions(rows:List<Pair<String,FrameSummary>>,running:Boolean) {
    val context=LocalContext.current
    val local=remember(context) { context.performance() }
    var saved by remember { mutableStateOf<Map<String,*>>(local.all.toMap()) }
    val entries=rows.mapNotNull { (title,stats)->
        val key=MapTask.entries.firstOrNull { it.title==title }?.preference()
        val tier=stats.tier()
        if(key==null || tier==null) null else key to tier
    }
    if(entries.isNotEmpty() && !running) {
        Link("Sesuaikan mode Otomatis dengan hasil ini") {
            local.edit {
                for((group,results) in entries.groupBy { it.first }) putInt(group,results.maxOf { it.second })
            }
            saved=local.all.toMap()
        }
        Sub("Profil menyimpan tingkat beban tiap tampilan di HP ini. Minimal 120 bingkai per sampel. Ulangi bila kondisi perangkat berubah.")
    }
    val status=listOf("map" to "Peta","globe" to "Bumi","surface" to "Medan").mapNotNull { (key,title)->
        val level=saved[key] as? Int ?: return@mapNotNull null
        title+" • "+listOf("normal","ringan","hemat")[level.coerceIn(0,2)]
    }
    if(status.isNotEmpty()) {
        Sub(status.joinToString("   "))
        Link("Hapus profil kinerja lokal") { local.edit { clear() }; saved=emptyMap<String,Any>() }
    }
}
