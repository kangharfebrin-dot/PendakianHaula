package id.haula.trail

import kotlin.math.*

/** Outgoing and incoming accuracy both matter. Missing measurements are never "good". */
internal fun accuracyBand(a: Double, b: Double): Int {
    if (!a.isFinite() || !b.isFinite() || min(a,b) <= 0) return 3
    return when (max(a,b)) {
        in 0.0..10.0 -> 0
        in 10.0..25.0 -> 1
        else -> 2
    }
}

internal val qualityColors = intArrayOf(0xff007661.toInt(),0xff1665b5.toInt(),0xffc64024.toInt(),0xff695c79.toInt())
internal val qualityLabels = listOf("≤10 m","10–25 m",">25 m","Tanpa akurasi")
internal val gradeColors = intArrayOf(0xff1468bd.toInt(),0xff00775e.toInt(),0xffa45000.toInt(),0xffc32943.toInt())
internal val gradeNight = intArrayOf(0xff79c3ff.toInt(),0xff65e8ae.toInt(),0xffffc45c.toInt(),0xffff8596.toInt())

class QualityTrace(samples: List<Sample>) {
    val bands = ByteArray(samples.size) { -1 }
    val lengths = DoubleArray(4)
    var gaps = 0
        private set
    init {
        for (i in 1 until samples.size) {
            val a = samples[i-1]
            val b = samples[i]
            if (b.start || b.time <= a.time || b.time-a.time > 120_000L) {
                gaps++
                continue
            }
            val band = accuracyBand(a.accuracy,b.accuracy)
            bands[i] = band.toByte()
            lengths[band] += distance(a.geo(),b.geo())
        }
    }
}

/** A split never spans two GPX segments, even at a repeated chainage. */
internal fun RouteIndex.automaticParts(stops: List<Milestone>, bySlope: Boolean, check: () -> Unit = {}): List<RoutePart> {
    val byLeg = if (bySlope) emptyMap() else stops.groupBy { it.leg }
    return buildList {
        for (leg in 0 until segments) {
            check()
            val whole = segment(leg)
            var start = whole.start
            fun split(p: RouteSample) {
                if (p.along-start.along >= 1.0 && p.along <= whole.end.along) {
                    add(RoutePart(start,p))
                    start = p
                }
            }
            if (bySlope) {
                // Confirm a change over two successive 40 m windows. Bound work even
                // on sparse GPXs with very long edges.
                val step = max(40.0, distance/100_000)
                var last = -1
                var candidate = -1
                var cursor = start.along
                var k = 0
                while (cursor + step <= whole.end.along) {
                    if (++k % 256 == 0) check()
                    val grade = slope(at(cursor + step*.5,leg))
                    val band = grade?.let { gradeBand(it/100) } ?: 4
                    if (last == -1) last = band
                    if (band != last && candidate == band) {
                        split(at(cursor-step,leg))
                        last = band
                    }
                    candidate = band
                    cursor += step
                }
            } else {
                byLeg[leg].orEmpty().sortedBy { it.along }.forEach {
                    if (it.along > start.along && it.along < whole.end.along-1.0) split(at(it.along,leg))
                }
            }
            if (whole.end.index > start.index || start == whole.start) add(RoutePart(start,whole.end))
        }
    }
}
