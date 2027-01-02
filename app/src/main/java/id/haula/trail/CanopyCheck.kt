package id.haula.trail

import kotlinx.serialization.Serializable
import kotlin.math.*

@Serializable
data class FieldReading(
    val secondsWithFix: Int, val receivedSeconds: Int, val longestGap: Int,
    val medianAccuracy: Double?, val scatter90: Double?, val errorMedian: Double?,
    val cameraFloor: Int?, val firstMs: Long?, val date: Long,
)

internal val testSurroundings = listOf("Terbuka", "Vegetasi rapat", "Lembah")

/** One slot per second of receiver time. A burst of fixes must not mask an
 * outage. The reference, samples and estimated centre never leave memory. */
internal class CanopyCheck(val condition: Int, val start: Long, private val reference: Geo?) {
    private data class Fix(val point: Geo, val accuracy: Double, val stamp: Long)
    private val slots = arrayOfNulls<Fix>(60)
    private val received = BooleanArray(60)
    private var first: Long? = null
    val end get() = start + 60_000L

    fun add(p: Geo, accuracy: Double, stamp: Long, now: Long) {
        if (stamp !in start until end || now >= end || now-stamp !in 0..12_000L ||
            !p.valid() || !accuracy.isFinite() || accuracy <= 0) return
        val slot = ((stamp-start)/1000).toInt()
        received[slot] = true
        if (accuracy > 48 || slots[slot] != null) return
        slots[slot] = Fix(p, accuracy, stamp)
        if (first == null) first = now-start
    }

    fun result(elapsed: Long, date: Long): FieldReading? {
        if (elapsed < end) return null
        val valid = slots.filterNotNull()
        var missing = 0
        var gap = 0
        for (fix in slots) {
            missing = if (fix == null) missing+1 else 0
            gap = max(gap,missing)
        }
        fun List<Double>.median(): Double {
            val a = sorted()
            return (a[(size-1)/2]+a[size/2])/2
        }
        fun center(group: List<Fix>) = Geo(group.map { it.point.lat }.median(),group.map { it.point.lon }.median())
        val usable = valid.takeIf { it.isNotEmpty() }
        val accuracy = usable?.map { it.accuracy }?.median()
        val error = reference?.takeIf { it.valid() }?.let { ref -> usable?.map { distance(it.point,ref) }?.median() }
        val scatter = if (valid.size < 5) null else {
            val middle = center(valid)
            valid.map { distance(it.point,middle) }.sorted()[ceil(valid.size*.90).toInt()-1]
        }
        // Conservative opt-in tolerance applies only to the camera. Require a
        // well-distributed trial and reject a moving or badly wandering receiver.
        val floor = if (valid.size >= 20 && valid.last().stamp-valid.first().stamp >= 40_000 &&
            gap <= 12 && scatter != null && scatter <= 20 && (error == null || error <= 30) &&
            distance(center(valid.take(8)),center(valid.takeLast(8))) <= 10)
            ceil(scatter).toInt().coerceIn(2,10) else null
        return FieldReading(valid.size,received.count { it },gap,accuracy,scatter,error,floor,first,date)
    }
}
