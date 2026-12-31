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

    fun reserveControls(s: Scene, w: Int, h: Int, viewportWidth: Int, viewportHeight: Int, clipped: Boolean, dp: Float) {
        if (viewportWidth > 0 && viewportHeight > 0) {
            val left = (w - viewportWidth) / 2f
            val top = (h - viewportHeight) / 2f
            // Mapsforge includes an off-screen buffer. Prefer a complete label in the viewport.
            avoid(0f, 0f, left + 2 * dp, h.toFloat())
            avoid(left + viewportWidth - 2 * dp, 0f, left + 2 * dp, h.toFloat())
            avoid(0f, 0f, w.toFloat(), top + 2 * dp)
            avoid(0f, top + viewportHeight - 2 * dp, w.toFloat(), top + 2 * dp)
            // Keep mountain names clear of the control strip and center target.
            if (s.mapTools) {
                if (!s.immersive) {
                    avoid(left, top, viewportWidth.toFloat(), 68 * dp)
                    avoid(left, top + viewportHeight - 75*dp, viewportWidth.toFloat(), 75 * dp)
                }
                val compact = viewportHeight / dp < (if (s.immersive) 366 else 510)
                if (compact) {
                    avoid(left, h / 2f - 28*dp, 174*dp, 56*dp)
                    avoid(left + viewportWidth - 116*dp, h / 2f - 28*dp, 116*dp, 56*dp)
                } else {
                    avoid(left, h / 2f - 112*dp, 66*dp, 224*dp)
                    val controls = (if (s.immersive) 182 else 254) * dp
                    avoid(left + viewportWidth - 65*dp, top, 65*dp, controls)
                    avoid(left + viewportWidth - 65*dp, top + viewportHeight - controls, 65*dp, controls)
                }
                val footer = top + viewportHeight - (if (s.immersive) 12 else 72) * dp
                avoid(left, footer - 26*dp, 204*dp, 32*dp)
                val scaleLeft = if (compact && viewportWidth / dp >= 500) 184*dp else 0f
                avoid(left + scaleLeft, footer - 54*dp, 134*dp, 30*dp)
            }
            if (s.previewTools || clipped) {
                val offset = if (clipped) 70 * dp else 0f
                if (clipped) {
                    avoid(left, top, viewportWidth.toFloat(), offset)
                    avoid(left,h / 2f - 25*dp,88*dp,50*dp)
                    marker(w / 2f,h / 2f,18*dp)
                }
                if (clipped && viewportHeight / dp < 294)
                    avoid(left + viewportWidth - 213*dp, top + offset, 213*dp, 51*dp)
                else avoid(left + viewportWidth - 65*dp, top + offset, 65*dp, 211*dp)
                avoid(left, top + viewportHeight - 35*dp, 207*dp, 35*dp)
                avoid(left, top + viewportHeight - 68*dp, 135*dp, 35*dp)
            }
            if (s.other.isNotEmpty() && clipped) {
                avoid(left + viewportWidth - 70*dp,h/2f - 90*dp,70*dp,180*dp)
            }
            if (s.ruler) {
                marker(w / 2f, h / 2f, 18 * dp)
                avoid(left + viewportWidth - 65 * dp, h / 2f - 81*dp, 65*dp, 162*dp)
            }
        }
    }

    private val anchors = LinkedHashMap<Long,Int>(96,.75f,true)
    fun place(x: Float, y: Float, w: Float, h: Float, gap: Float, key:Long=0L): Boolean {
        val preferred = if (key==0L) -1 else anchors[key] ?: -1
        for (n in -1..7) {
            if (n==preferred) continue
            val i = if (n==-1) preferred else n
            val left = when(i) {
                0,4,5 -> x + gap
                2,3 -> x - w*.5f
                else -> x - gap - w
            }
            val top = when(i) {
                0,1 -> y-h*.5f
                2,5,7 -> y-gap-h
                else -> y+gap
            }
            if (occupy(left,top,w,h)) {
                if (key!=0L) {
                    anchors[key]=i
                    if (anchors.size>512) anchors.remove(anchors.entries.first().key)
                }
                return true
            }
        }
        return false
    }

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
