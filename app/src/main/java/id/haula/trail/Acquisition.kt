package id.haula.trail

/** Reacquire quickly, without changing which positions count as recorded points. */
internal class Acquisition {
    private var started = 0L
    private var lastGood: Long? = null
    private var weakSince: Long? = null

    fun reset(now: Long) {
        started = now
        lastGood = null
        weakSince = null
    }

    fun sample(now: Long, accepted: Boolean, accuracy: Double) {
        if (accepted) lastGood = now
        weakSince = if (accepted && accuracy <= 20.0) null else weakSince ?: now
    }

    fun seconds(now: Long, normal: Int, lowBattery: Boolean, cn: Float?=null, used:Int?=null): Int {
        val gap = maxOf(20_000L, normal * 2000L)
        val before = lastGood
        val weak = weakSince
        val searchSince = when {
            before == null -> started
            weak != null -> weak
            now - before >= gap -> before + gap
            else -> return normal
        }
        // Give a weak fix a short retry window. Long searches return to the
        // selected power budget instead of polling at 1 Hz indefinitely.
        val duration = when {
            lowBattery -> 30_000L
            cn!=null && cn<19f && used==0 -> 60_000L
            cn!=null && cn>=27f && used!=null && used in 1..3 -> 105_000L
            else -> 90_000L
        }
        return if (now - searchSince in 0 until duration) 1 else normal
    }
}

internal fun usablePreview(ageMs: Long, accuracy: Float): Boolean =
    ageMs in 0L..300_000L && accuracy > 0f && accuracy <= 150f

internal fun freshSatelliteFix(ageMs: Long, accuracy: Float): Boolean =
    ageMs in 0L..12_000L && accuracy > 0f && accuracy <= 48f
