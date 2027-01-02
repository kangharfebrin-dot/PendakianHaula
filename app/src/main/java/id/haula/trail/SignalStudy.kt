package id.haula.trail

import kotlinx.serialization.Serializable
import kotlin.math.*

@Serializable
data class SkyChange(val time: Long, val cover: Int)

internal val skyLabels = listOf("Tanpa label","Terbuka","Tertutup")
internal fun Hike.withCover(cover: Int, time: Long): Hike {
    if (cover !in skyLabels.indices || time <= 0 || done || (skyChanges.lastOrNull()?.cover ?: 0) == cover) return this
    val entries = skyChanges.takeWhile { it.time < time }
    return copy(skyChanges = if ((entries.lastOrNull()?.cover ?: 0) == cover) entries else entries + SkyChange(time,cover))
}

internal data class ReceptionRow(
    val name: String, val total: Int, val usable: Int, val accuracy50: Double?, val accuracy90: Double?,
)

private class ReceptionBin {
    private var total = 0
    private var usable = 0
    private val accuracy = ArrayList<Double>()
    fun add(s: Sample) {
        total++
        if (!s.accuracy.isFinite() || s.accuracy <= 0) return
        accuracy.add(s.accuracy)
        if (usableObservation(s.reason) && s.accuracy <= 48) usable++
    }
    fun result(name: String): ReceptionRow {
        accuracy.sort()
        fun p(n: Double) = if (accuracy.isEmpty()) null else accuracy[ceil(accuracy.size*n).toInt()-1]
        return ReceptionRow(name,total,usable,p(.5),p(.9))
    }
}

/** Movement estimates and the user's sky labels are independent comparisons.
 * Include weak observations in the percentiles, and never equate rejection
 * for being stationary with loss of GNSS reception. */
internal fun receptionProfile(samples: List<Sample>, changes: List<SkyChange>): List<ReceptionRow> {
    val bins = List(5) { ReceptionBin() }
    val ordered = changes.sortedBy { it.time }
    for (s in samples) {
        val speed = s.speed
        val group = when {
            s.reason == "Diam" -> 0
            s.reason == SMALL_MOVE -> 1
            speed == null || !speed.isFinite() || speed < 0 -> 2
            speed < .35 -> 0
            speed <= 2.5 -> 1
            else -> 2
        }
        bins[group].add(s)
        if (s.time > 0 && ordered.isNotEmpty()) {
            val i = ordered.binarySearchBy(s.time) { it.time }
            val label = ordered.getOrNull(if (i >= 0) i else -i-2)?.cover
            if (label == 1 || label == 2) bins[label+2].add(s)
        }
    }
    return listOf("Diam","Berjalan","Lain atau tak diketahui","Terbuka","Tertutup")
        .mapIndexed { i,name -> bins[i].result(name) }
}

internal val signalLabels = listOf("≤10 m","10–25 m",">25 m","Tanpa posisi","Berganti")
internal fun Live.signalBand(now: Long): Int = when {
    fixRemainingMs(now) <= 0L -> 3
    accuracy!! <= 10 -> 0
    accuracy <= 25 -> 1
    else -> 2
}

@Serializable
data class DrawLog(
    val millis: Long = 0, val screenMs: Long = 0, val levelDrop: Int = 0,
    val counterMs: Long = 0, val microAh: Long = 0,
) {
    // A battery gauge may update only at whole percentages. Do not extrapolate
    // from one drop or treat coarse unchanged readings as zero consumption.
    fun rate(): String? = when {
        counterMs >= 600_000 && microAh >= 10_000 -> num(microAh*3600.0/counterMs,1)+" mAh/jam"
        millis >= 1_200_000 && levelDrop >= 3 -> num(levelDrop*3600000.0/millis,1)+" poin %/jam"
        else -> null
    }
}

internal data class BatterySample(
    val time: Long, val level: Int, val counter: Int, val plugged: Boolean,
    val screen: Boolean, val band: Int,
)

/** Integrate measured net discharge over short adjacent service ticks, never
 * spanning a manual pause, process restart, charging or a long callback gap. */
internal class EnergyStudy {
    private var last: BatterySample? = null
    private var mixed = false
    fun reset(sample: BatterySample) {
        last = sample
        mixed = false
    }
    fun mark(band: Int) {
        if (last?.band != band) mixed = true
    }
    fun update(log: Map<Int,DrawLog>, sample: BatterySample): Map<Int,DrawLog> {
        val before = last
        mark(sample.band)
        val key = if (mixed) 4 else sample.band
        reset(sample)
        if (before == null || before.plugged || sample.plugged) return log
        val ms = sample.time-before.time
        if (ms !in 1000L..30_000L || before.level !in 0..100 || sample.level !in 0..100) return log
        val levels = before.level-sample.level
        if (levels !in 0..1) return log
        val counters = before.counter > 0 && sample.counter > 0
        val change = if (counters) before.counter.toLong()-sample.counter else 0L
        if (change !in 0..100_000L) return log
        val old = log[key] ?: DrawLog()
        return log + (key to DrawLog(
            millis = old.millis+ms,
            screenMs = old.screenMs + if (before.screen && sample.screen) ms else 0,
            levelDrop = old.levelDrop+levels,
            counterMs = old.counterMs+if (counters) ms else 0,
            microAh = old.microAh+change,
        ))
    }
}
