package id.haula.trail

import kotlin.math.*

/** Logical pose is resolution-independent. Shifts are fractions of the shorter side. */
internal data class TerrainPose(
    val angle: Float = -26f,
    val tilt: Float = 39f,
    val zoom: Float = 1f,
    val x: Float = 0f,
    val y: Float = 0f,
) {
    fun orbit(dx: Float, dy: Float) = copy(
        angle = signedAngle(angle + dx * 180.0).toFloat(),
        tilt = (tilt - 100 * dy).coerceIn(12f, 86f),
    )

    /** Transform about the focal point, allowing a simultaneous pan, twist and pinch.
     * The rotation pivot is on the reference plane of the relief. */
    fun move(fx: Float, fy: Float, dx: Float, dy: Float, factor: Float, turn: Float): TerrainPose {
        if (!factor.isFinite() || factor <= 0 || !turn.isFinite() ||
            !fx.isFinite() || !fy.isFinite() || !dx.isFinite() || !dy.isFinite()) return this
        val z = (zoom * factor).coerceIn(.6f, 8f)
        val foreshorten = sin(tilt * RAD).toFloat()
        val u = (x-fx) * z/zoom
        val v = (y-fy) * z/zoom / foreshorten
        val c = cos(turn * RAD).toFloat()
        val s = sin(turn * RAD).toFloat()
        val limit = .48f * z
        return copy(
            angle = signedAngle((angle + turn).toDouble()).toFloat(), zoom = z,
            x = (fx + dx + u*c - v*s).coerceIn(-limit,limit),
            y = (fy + dy + (u*s + v*c)*foreshorten).coerceIn(-limit,limit),
        )
    }

    fun zoomBy(factor: Float) = move(0f,0f,0f,0f,factor,0f)
}

internal data class TerrainRaster(val width: Int, val height: Int, val preview: Boolean = false) {
    companion object {
        // Bound both the long side and the number of pixels on tall phones and tablets.
        fun fit(width: Int, height: Int, preview: Boolean, zoom: Float, extraDetail: Boolean = false): TerrainRaster {
            val w = width.coerceAtLeast(1)
            val h = height.coerceAtLeast(1)
            // Spend the extra pixels only when looking close up on a dense
            // display. Interactive frames always keep the same small budget.
            val close = !preview && extraDetail && zoom >= 2.5f && max(w,h) >= 1440
            val target = if (preview) 528.0 else
                max(1160.0, max(w,h) * (1.15 + min(zoom,4f) * .1)).coerceAtMost(if (close) 2560.0 else 2048.0)
            val maxPixels = if (preview) 245_000.0 else if (close) 3_300_000.0 else 2_560_000.0
            val scale = min(target / max(w,h), sqrt(maxPixels / (w.toDouble()*h)))
            return TerrainRaster(max(1,(w*scale).toInt()),max(1,(h*scale).toInt()),preview)
        }
    }
}

/** Adjust only presentation. Never thin a GPX, alter the DEM or lower the
 * recording rate. Hysteresis prevents one GC pause changing every frame. */
internal class RenderBudget {
    var level = 0
        private set
    private var slow = 0
    private var fast = 0

    fun observe(nanos: Long) {
        if (nanos <= 0L) return
        slow = if (nanos > 36_000_000L) slow+1 else 0
        fast = if (nanos < 21_000_000L) fast+1 else 0
        if (slow >= 3 || fast >= 12) {
            level = (level + if (slow >= 3) 1 else -1).coerceIn(0,2)
            slow = 0
            fast = 0
        }
    }

    fun choose(w: Int,h: Int,preview: Boolean,zoom: Float,heapMb: Long,freeMb: Long,
               lowRam: Boolean,saving: Boolean): TerrainRaster {
        val lean = lowRam || heapMb < 192 || freeMb < 48
        val normal = TerrainRaster.fit(w,h,preview,zoom,!lowRam && heapMb>=256 && freeMb>=72)
        val tier = if (preview) maxOf(level, if (lean) 2 else if (saving) 1 else 0) else 0
        val scale = when {
            preview -> when (tier) { 2 -> .68; 1 -> .84; else -> 1.0 }
            lean -> min(1.0, sqrt((if (freeMb < 24) 520_000.0 else 1_240_000.0) /
                (normal.width.toDouble()*normal.height)))
            else -> 1.0
        }
        if (scale == 1.0) return normal
        return TerrainRaster(max(1,(normal.width*scale).roundToInt()),
            max(1,(normal.height*scale).roundToInt()),preview)
    }
}

internal fun contourInterval(radius: Double, zoom: Float, detailed: Boolean): Int {
    val visible = radius / zoom
    return when {
        visible >= 14_000 -> 200
        visible >= 5_000 || !detailed && visible >= 2_000 -> 100
        visible >= 2_000 || !detailed -> 50
        visible >= 800 -> 25
        else -> 10
    }
}
