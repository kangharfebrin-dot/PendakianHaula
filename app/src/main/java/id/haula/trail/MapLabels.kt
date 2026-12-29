package id.haula.trail

import kotlin.math.ceil
import kotlin.math.floor

/** The closest visible feature wins. Ties follow the drawing order, user pins first. */
internal fun nearestFeature(
    at: Geo, limit: Double, pins: List<Pin>, peaks: List<Peak>, place: Pin?,
): Pair<Pin?,Peak?> {
    var best = limit
    var pin: Pin? = null
    var peak: Peak? = null
    for (p in pins) {
        val d = distance(at, p.at)
        if (d < best) {
            best = d
            pin = p
        }
    }
    for (p in peaks) {
        if (kotlin.math.abs(p.at.lat - at.lat) > limit / 110000) continue
        val d = distance(at, p.at)
        if (d < best) {
            best = d
            pin = null
            peak = p
        }
    }
    if (place != null && distance(at, place.at) < best) return place to null
    return pin to peak
}

/** Coarse occupancy mask in screen pixels. Keep label boxes apart and off marker centers. */
internal class MapLabels {
    private var used = BooleanArray(0)
    private var stride = 0
    private var rows = 0
    private var cell = 1f
    private var width = 0f
    private var height = 0f
    var left = 0f
        private set
    var top = 0f
        private set

    fun reset(w: Int, h: Int, dp: Float) {
        width = w.toFloat()
        height = h.toFloat()
        cell = maxOf(1f, 4f * dp)
        stride = ceil(width / cell).toInt()
        rows = ceil(height / cell).toInt()
        if (used.size < rows * stride) used = BooleanArray(rows * stride)
        else used.fill(false, 0, rows * stride)
    }

    fun marker(x: Float, y: Float, radius: Float) {
        occupy(x - radius, y - radius, radius * 2, radius * 2, force = true)
    }

    fun avoid(x: Float, y: Float, w: Float, h: Float) {
        occupy(x, y, w, h, force = true)
    }

    fun contour(x: Float, y: Float, w: Float, h: Float) = occupy(x, y, w, h)

    fun place(x: Float, y: Float, w: Float, h: Float, gap: Float): Boolean =
        occupy(x + gap, y - h * .5f, w, h) ||
            occupy(x - gap - w, y - h * .5f, w, h) ||
            occupy(x - w * .5f, y - gap - h, w, h) ||
            occupy(x - w * .5f, y + gap, w, h) ||
            occupy(x + gap, y + gap, w, h) ||
            occupy(x + gap, y - gap - h, w, h) ||
            occupy(x - gap - w, y + gap, w, h) ||
            occupy(x - gap - w, y - gap - h, w, h)

    private fun occupy(x: Float, y: Float, w: Float, h: Float, force: Boolean = false): Boolean {
        if (!force && (x < 0 || y < 0 || x + w > width || y + h > height)) return false
        val x0 = maxOf(0, floor(x / cell).toInt())
        val y0 = maxOf(0, floor(y / cell).toInt())
        val x1 = minOf(stride, ceil((x + w) / cell).toInt())
        val y1 = minOf(rows, ceil((y + h) / cell).toInt())
        if (x0 >= x1 || y0 >= y1) return false
        if (!force) {
            for (j in y0 until y1) for (i in x0 until x1) if (used[j * stride + i]) return false
        }
        for (j in y0 until y1) used.fill(true, j * stride + x0, j * stride + x1)
        left = x
        top = y
        return true
    }
}
