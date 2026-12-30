package id.haula.trail

import kotlin.math.*

internal data class AverageMark(val at: Geo, val spread: Double, val count: Int, val ageSeconds: Long)

/** A short window of current GPS measurements, entirely in memory. The scatter
 * measures repeatability at rest, not the absolute accuracy of the result. */
internal class ReceiverCheck {
    private data class Fix(val at: Geo, val stamp: Long)
    private val recent = ArrayDeque<Fix>()
    var field: CanopyCheck? = null
    private var last = -1L
    var started = -1L
        private set
    var total = 0
        private set
    var good = 0
        private set
    var first = -1L
        private set
    var late = 0
        private set
    var weak = 0
        private set
    var invalid = 0
        private set

    fun begin(elapsed: Long) {
        field=null
        started=elapsed
        last=-1
        first=-1
        total=0
        good=0
        late=0
        weak=0
        invalid=0
        recent.clear()
    }
    fun receive(p: Geo, accuracy: Double, stamp: Long, elapsed: Long) {
        total++
        field?.add(p,accuracy,stamp,elapsed)
        when {
            !p.valid() || !accuracy.isFinite() || accuracy<=0 -> invalid++
            stamp < started || stamp <= last || elapsed-stamp !in 0..12000L -> late++
            accuracy > 48.0 -> weak++
            else -> {
                if (first < 0) first=elapsed-started
                last=stamp
                good++
                if (accuracy<=25) {
                    recent.addLast(Fix(p,stamp))
                    while (recent.size>30) recent.removeFirst()
                }
            }
        }
    }
    fun average(elapsed: Long): AverageMark? {
        val window = recent.filter { elapsed-it.stamp in 0..60000L }
        if (window.size<5 || elapsed-window.last().stamp>12000 || window.last().stamp-window.first().stamp<4000) return null
        val middle = window.size/2
        val center = Geo(window.map { it.at.lat }.sorted()[middle],window.map { it.at.lon }.sorted()[middle])
        val near = window.filter { distance(it.at,center)<=20.0 }
        if (near.size<5 || near.size*4<window.size*3 || elapsed-near.last().stamp>12000 ||
            near.last().stamp-near.first().stamp<4000) return null
        val mean = Geo(near.map { it.at.lat }.average(),near.map { it.at.lon }.average())
        val spread = near.maxOf { distance(mean,it.at) }
        return if (spread <= 15.0) AverageMark(mean,spread,near.size,(elapsed-near.last().stamp)/1000) else null
    }
    fun report(elapsed: Long,visible: Int?, used: Int?, ttff: Int?): String = listOf(
        "Haula • Uji GPS lokal",
        "Durasi (detik) " + max(0L,(elapsed-started)/1000),
        "Satelit terlihat " + (visible ?: "—") + " • dipakai " + (used ?: "—"),
        "Posisi awal penerima (ms) " + (ttff ?: "—"),
        "Posisi valid pertama (ms) " + first.takeIf { it>=0 }.let { it ?: "belum mendapat posisi" },
        "Bacaan Android $total • valid $good • lama atau berulang $late • akurasi >48 m $weak • tidak valid $invalid",
        "Uji terpisah dari perekaman. Tidak menyimpan titik."
    ).joinToString("\n")
}
