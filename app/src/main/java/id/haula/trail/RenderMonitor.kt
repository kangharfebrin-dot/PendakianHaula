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
    MAP("Peta 2D"), ROUTE("Jelajah & putar ulang"), RECORD("Peta rekaman"), TERRAIN("Medan 3D"), FLY("Putar GPX 3D"),
}

internal data class FrameSummary(
    val count: Int, val window: Int, val p95: Double, val late: Int, val dropped: Long,
    val heapPeak: Long, val estimates: Int,
) {
    fun describe() = "$count bingkai • P95 " + num(p95,1) + " ms dari $window terakhir\n" +
        "$late melewati batas • $dropped laporan terlewat • puncak heap Java " +
        num(heapPeak/1048576.0,1) + " MiB" + if (estimates>0) "\n$estimates batas memakai laju layar." else ""
}

/** Window callbacks may arrive on a private handler after a screen is left. Only
 * bounded, anonymous numbers are retained. Dropped reports are not lost frames. */
internal class FrameWindow(capacity: Int = 1800) {
    private val times = LongArray(capacity)
    private var count = 0
    private var slow = 0
    private var missed = 0L
    private var peak = 0L
    private var estimates = 0

    @Synchronized
    fun record(ns: Long, deadline: Long, fallback: Long, dropped: Int, heap: Long) {
        missed += dropped.coerceAtLeast(0)
        val limit = if (deadline > 0) deadline else fallback
        if (ns <= 0 || limit <= 0) return
        times[count++ % times.size] = ns
        if (ns >= limit) slow++
        if (deadline <= 0) estimates++
        peak = maxOf(peak,heap)
    }

    @Synchronized
    fun summary(): FrameSummary? {
        if (count == 0) return null
        val sorted = times.copyOf(minOf(count,times.size)).apply { sort() }
        return FrameSummary(count,sorted.size,sorted[ceil(sorted.size*.95).toInt()-1]/1e6,slow,missed,peak,estimates)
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
        val listener = Window.OnFrameMetricsAvailableListener { _, metrics, dropped ->
            if (SystemClock.elapsedRealtime() < end && session.until == end) {
                val deadline = if (Build.VERSION.SDK_INT >= 31) metrics.getMetric(FrameMetrics.DEADLINE) else 0L
                val fallback = if (deadline > 0) 0L else display?.refreshRate
                    ?.takeIf { it.isFinite() && it > 0 }?.let { (1e9 / it).roundToLong() } ?: 0L
                buffer.record(metrics.getMetric(FrameMetrics.TOTAL_DURATION),deadline,fallback,dropped,
                    runtime.totalMemory() - runtime.freeMemory())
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
            Sub("P95 menunjukkan batas waktu untuk 95% bingkai terakhir. Laporan yang terlewat tidak dihitung sebagai bingkai lambat. Heap Java hanya sebagian dari RAM aplikasi.")
            Link("Simpan hasil tampilan tanpa lokasi") {
                val report = rows.joinToString("\n\n") { (name,s) -> name+"\n"+s.describe() }
                v.export("Haula-tampilan.txt") { it.write(report.toByteArray()) }
            }
        }
        if (meter != null && !running) Link("Bersihkan hasil tampilan") { v.meter = null }
    }
}
