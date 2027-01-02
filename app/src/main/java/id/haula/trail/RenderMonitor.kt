package id.haula.trail

import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.FrameMetrics
import android.view.Window
import androidx.activity.compose.LocalActivity
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlin.math.ceil
import kotlin.math.roundToLong

internal enum class MapTask(val title: String) {
    MAP("Peta 2D"), EARTH("Jelajah Bumi"), EARTH_TOUR("Tur GPX di Bumi"), ROUTE("Jelajah & putar ulang"), RECORD("Peta rekaman"), TERRAIN("Medan 3D"), FLY("Putar GPX 3D"),
}

internal data class FrameSummary(
    val count: Int, val window: Int, val p95: Double, val late: Int, val dropped: Long,
    val heapPeak: Long, val estimates: Int, val p99:Double=0.0, val images:String="",
) {
    fun describe() = "$count bingkai • P95 " + num(p95,1) + " • P99 " + num(p99,1) + " ms dari $window terakhir\n" +
        "$late melewati batas • $dropped laporan terlewat • puncak heap Java " +
        num(heapPeak/1048576.0,1) + " MiB" + (if (estimates>0) "\n$estimates batas memakai laju layar." else "") + images
}

/** Window callbacks may arrive on a private handler after a screen is left. Only
 * bounded, anonymous numbers are retained. Dropped reports are not lost frames. */
internal class FrameWindow(capacity: Int = 1800) {
    private val times = LongArray(capacity)
    private val gpuTimes=LongArray(capacity)
    private val overruns=LongArray(capacity)
    private var gpuCount=0
    private var overrunCount=0
    private val memory=RuntimeChanges()
    @Synchronized fun runtime(sample:RuntimeSample,reset:Boolean=false) { memory.add(sample,reset) }
    private var count = 0
    private var slow = 0
    private var missed = 0L
    private var peak = 0L
    private var estimates = 0
    private var lastImage=0L
    private var lastTouch=0L
    private var lastStamp=0L
    private var samples=0
    private var intervals=0
    private var busy=0L
    private var detail=0L
    private var details=0
    private val durations=LongArray(256)
    private val input=LongArray(512)
    private var inputs=0

    /** One stamp per newly drawn map, never count redraws of a moving location dot.
     * Elapsed time ends in the draw callback, before compositor/display latency. */
    @Synchronized
    fun picture(stamp:Long,renderNs:Long,sharp:Boolean,touchMs:Long=0L,
                at:Long=System.nanoTime(),uptime:Long=SystemClock.uptimeMillis(),transformed:Boolean=false) {
        if(stamp<=0L || stamp==lastStamp && !transformed)return
        if(touchMs>lastTouch && uptime-touchMs in 0..5000) {
            input[inputs++ % input.size]=uptime-touchMs
            lastTouch=touchMs
        }
        if(stamp==lastStamp)return
        if(lastImage>0 && at-lastImage in 1..1_000_000_000L) { busy+=at-lastImage;intervals++ }
        lastImage=at
        lastStamp=stamp
        samples++
        if(sharp && renderNs>0) {
            detail+=renderNs
            durations[details++ % durations.size]=renderNs
        }
    }
    private fun extra()=buildString {
        fun percentile(times:LongArray,n:Int):String {
            val list=times.copyOf(minOf(n,times.size)).apply { sort() }
            return num(list[ceil(list.size*.95).toInt()-1]/1e6,1)
        }
        if(gpuCount>0) append("\nGPU P95 "+percentile(gpuTimes,gpuCount)+" ms")
        if(overrunCount>0) append("\nTerlambat P95 "+percentile(overruns,overrunCount)+" ms")
        append(memory.describe())
        if(samples>0) append("\n$samples gambar baru")
        if(busy>0) append(" • "+num(intervals*1e9/busy,1)+" gambar/dtk saat aktif")
        if(details>0) {
            val sorted=durations.copyOf(minOf(details,durations.size)).apply { sort() }
            append("\nRata-rata gambar detail "+num(detail/1e6/details,1)+" ms • P95 "+
                num(sorted[ceil(sorted.size*.95).toInt()-1]/1e6,1)+" • P99 "+
                num(sorted[ceil(sorted.size*.99).toInt()-1]/1e6,1)+" ms")
        }
        if(inputs>0) {
            val list=input.copyOf(minOf(inputs,input.size)).apply { sort() }
            append("\nSentuh → gambar P95 "+list[ceil(list.size*.95).toInt()-1]+
                " ms • P99 "+list[ceil(list.size*.99).toInt()-1]+" ms")
        }
    }

    @Synchronized
    fun record(ns: Long, deadline: Long, fallback: Long, dropped: Int, heap: Long,gpu:Long=-1L) {
        missed += dropped.coerceAtLeast(0)
        val limit = if (deadline > 0) deadline else fallback
        if (ns <= 0 || limit <= 0) return
        times[count++ % times.size] = ns
        if(gpu>0L) gpuTimes[gpuCount++ % gpuTimes.size]=gpu
        if(ns>limit) overruns[overrunCount++ % overruns.size]=ns-limit
        if (ns >= limit) slow++
        if (deadline <= 0) estimates++
        peak = maxOf(peak,heap)
    }

    @Synchronized
    fun summary(): FrameSummary? {
        if (count == 0) return null
        val sorted = times.copyOf(minOf(count,times.size)).apply { sort() }
        return FrameSummary(count,sorted.size,sorted[ceil(sorted.size*.95).toInt()-1]/1e6,slow,missed,peak,estimates,
            sorted[ceil(sorted.size*.99).toInt()-1]/1e6,extra())
    }
}

/** The layer worker keeps the start time across partial renders of the same
 * area. Publish the timestamps as one immutable value. A drag can transform
 * the displayed image immediately while the worker still fetches detail. */
internal class TileFrames(val target:FrameWindow) {
    private data class Timing(val id:Long,val start:Long)
    @Volatile private var ready:Timing?=null
    private var started=0L
    private var complete=false
    private var zoom=-1
    private var x=0.0
    private var y=0.0
    private var width=0
    private var height=0

    fun begin(z:Int,left:Double,top:Double,w:Int,h:Int,at:Long=System.nanoTime()) {
        if (started==0L || z!=zoom || left!=x || top!=y || w!=width || h!=height) {
            zoom=z
            x=left
            y=top
            width=w
            height=h
            started=at
        }
        complete=true
    }

    fun missing() { complete=false }

    fun publish(at:Long=System.nanoTime()) {
        if(started==0L)return
        ready=Timing(at,if (complete) started else 0L)
        if (complete) started=0L
    }

    fun drawn(touch:Long,now:Long=System.nanoTime(),up:Long=SystemClock.uptimeMillis()) {
        val frame=ready ?: return
        target.picture(frame.id,now-frame.start,frame.start>0L,touch,now,up,transformed=true)
    }
}

internal class RenderMeter {
    private val samples = MapTask.entries.associateWith { FrameWindow() }
    var until by mutableLongStateOf(0)
        private set
    val running get() = until != 0L
    fun start() {
        until = SystemClock.elapsedRealtime() + 300_000
    }
    fun stop() { until = 0 }
    fun window(task: MapTask) = samples.getValue(task)
    fun snapshots() = samples.mapNotNull { (task,frames) -> frames.summary()?.let { task.title to it } }
}

@Composable
internal fun activeFrames(task:MapTask):FrameWindow? = hub.meter?.takeIf { it.running }?.window(task)

@Composable
internal fun MeasureMapFrames(task: MapTask) {
    val session = hub.meter ?: return
    val end = session.until
    if (end == 0L) return
    val window = LocalActivity.current?.window ?: return
    LifecycleResumeEffect(window,session,task) {
        val worker = HandlerThread("Haula-frames").apply { start() }
        val buffer = session.window(task)
        val runtime = Runtime.getRuntime()
        val display = window.decorView.display
        var lastGc=-1L
        val listener = Window.OnFrameMetricsAvailableListener { _, metrics, dropped ->
            if (SystemClock.elapsedRealtime() < end && session.until == end) {
                val deadline = if (Build.VERSION.SDK_INT >= 31) metrics.getMetric(FrameMetrics.DEADLINE) else 0L
                val fallback = if (deadline > 0) 0L else display?.refreshRate
                    ?.takeIf { it.isFinite() && it > 0 }?.let { (1e9 / it).roundToLong() } ?: 0L
                buffer.record(metrics.getMetric(FrameMetrics.TOTAL_DURATION),deadline,fallback,dropped,
                    runtime.totalMemory() - runtime.freeMemory(),
                    if(Build.VERSION.SDK_INT>=31) metrics.getMetric(FrameMetrics.GPU_DURATION) else -1L)
                val now=SystemClock.elapsedRealtime()
                if(lastGc<0L || now-lastGc>=1200L) {
                    buffer.runtime(RuntimeSample.read(),reset=lastGc<0L)
                    lastGc=now
                }
            }
        }
        val installed = runCatching {
            window.addOnFrameMetricsAvailableListener(listener, Handler(worker.looper))
        }.isSuccess
        if (!installed) worker.quitSafely()
        onPauseOrDispose {
            if (installed) {
                runCatching { window.removeOnFrameMetricsAvailableListener(listener) }
                worker.quitSafely()
            }
        }
    }
}

@Composable
internal fun PerformancePanel() {
    val v = hub
    val meter = v.meter
    val running = meter?.running == true
    val rows = remember(meter,running) { meter?.snapshots().orEmpty() }
    Panel {
        Section("Kelancaran peta")
        Sub("Ukur selama 5 menit atau hentikan lebih awal. Geser dan putar peta, lalu coba pemutaran 3D. Kembali ke sini untuk melihat hasil.")
        if (running) {
            Action("Hentikan pengukuran",I.Stop) { meter?.stop() }
            Link("Buka peta untuk diukur") { v.push(Screen.MAP) }
        } else Action(if (meter == null) "Mulai pengukuran" else "Ukur lagi",I.Speed,alt = true) {
            v.meter = RenderMeter().apply { start() }
        }
        if (meter != null && rows.isEmpty())
            Sub("Belum ada waktu bingkai dari Android. Buka peta saat pengukuran aktif.")
        for ((name,s) in rows) {
            Line()
            Txt(name,14,ink,bold)
            Sub(s.describe())
        }
        if (rows.isNotEmpty()) {
            Sub("P95 dan P99 menunjukkan waktu untuk 95% dan 99% bingkai. Gambar baru dihitung terpisah, jeda lebih dari 1 detik dikecualikan. Sentuh → gambar berakhir saat menggambar, sebelum tampilan fisik. Heap Java hanya sebagian RAM.")
            Link("Simpan hasil tampilan tanpa lokasi") {
                val report = rows.joinToString("\n\n") { (name,s) -> name+"\n"+s.describe() }
                v.export("Haula-tampilan.txt") { it.write(report.toByteArray()) }
            }
        }
        ProfileActions(rows,running)
        if (meter != null && !running) Link("Bersihkan hasil tampilan") { v.meter = null }
    }
}
