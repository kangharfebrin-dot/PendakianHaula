package id.haula.trail

import kotlin.math.*

/** Immutable normalized Mercator coordinates, scoped to one map's reference
 * track. Block bounds include the incoming edge, including at a block boundary.
 * The original points are never resampled or decimated. */
internal class ProjectedTrack(val source: List<Geo>) {
    val x = DoubleArray(source.size)
    val y = DoubleArray(source.size)
    val meters = DoubleArray(source.size)
    val grade = ByteArray(source.size) { -1 }
    private val block = 128
    private val count = (source.size + block-1)/block
    private val west = DoubleArray(count) { Double.POSITIVE_INFINITY }
    private val east = DoubleArray(count) { Double.NEGATIVE_INFINITY }
    private val top = DoubleArray(count) { Double.POSITIVE_INFINITY }
    private val bottom = DoubleArray(count) { Double.NEGATIVE_INFINITY }
    init {
        fun include(b: Int,i: Int) {
            west[b] = min(west[b],x[i])
            east[b] = max(east[b],x[i])
            top[b] = min(top[b],y[i])
            bottom[b] = max(bottom[b],y[i])
        }
        for (i in source.indices) {
            val p = source[i]
            x[i] = tileX(p.lon,0)
            y[i] = tileY(p.lat,0)
            val b = i / block
            include(b,i)
            if (i == 0) continue
            meters[i] = meters[i-1]
            if (p.start) continue
            if (i % block == 0) include(b,i-1)
            val prev = source[i-1]
            val length = distance(prev,p)
            meters[i] += length
            if (length >= 1 && p.ele != null && prev.ele != null)
                grade[i] = gradeBand((p.ele-prev.ele)/length).toByte()
        }
    }

    fun visible(scale: Double, left: Double, up: Double, width: Int, height: Int,
        emit: (Int,Int)->Unit) {
        val w = left/scale
        val e = (left+width)/scale
        val t = up/scale
        val s = (up+height)/scale
        for (b in 0 until count) {
            if (west[b] > e || east[b] < w || top[b] > s || bottom[b] < t) continue
            emit(b*block, min((b+1)*block,source.size))
        }
    }

    /** A distance marker at every full step and an arrow at half steps.
     * Iterate only over the visible fraction of long edges, so a single
     * sparse GPX leg cannot produce thousands of off-screen marks. */
    fun guides(scale: Double, left: Double, up: Double, width: Int, height: Int, step: Int,
        emit: (TrackGuide) -> Unit) {
        require(step >= 2 && step%2 == 0)
        val unit = step/2
        var remaining = 400
        visible(scale,left,up,width,height) { a,b ->
            for (i in max(1,a) until b) {
                if (remaining == 0) break
                val len = meters[i] - meters[i-1]
                if (source[i].start || len <= 0) continue
                val ax = x[i-1]*scale-left
                val ay = y[i-1]*scale-up
                val bx = x[i]*scale-left
                val by = y[i]*scale-up
                if (max(ax,bx) < 0 || min(ax,bx) > width || max(ay,by) < 0 || min(ay,by) > height) continue
                val dx = bx-ax
                val dy = by-ay
                val l = hypot(dx,dy)
                if (l < .0001) continue
                // Clip to the longer axis first. Then at most a screenful of
                // candidates needs to be checked on the shorter axis.
                val horizontal = abs(dx) >= abs(dy)
                val u = if (horizontal) -ax/dx else -ay/dy
                val v = if (horizontal) (width-ax)/dx else (height-ay)/dy
                val low = meters[i-1] + len*max(0.0,min(u,v))
                val high = meters[i-1] + len*min(1.0,max(u,v))
                val first = max(floor(meters[i-1]/unit).toLong()+1,ceil(low/unit).toLong())
                val last = min(floor(high/unit).toLong(), first+400)
                for (n in first..last) {
                    if (remaining == 0) break
                    val pos = n*unit
                    if (pos >= meters.last()-.01) continue
                    val f = (pos-meters[i-1])/len
                    val px = ax+dx*f
                    val py = ay+dy*f
                    if (px < 0 || py < 0 || px > width || py > height) continue
                    emit(TrackGuide(px.toFloat(),py.toFloat(),(dx/l).toFloat(),(dy/l).toFloat(),
                        if (n % 2L == 0L) pos else 0L))
                    remaining--
                }
            }
        }
    }
}

internal data class TrackGuide(val x: Float, val y: Float, val ux: Float, val uy: Float, val distance: Long)

internal fun guideStep(level: Int): Int = when {
    level >= 17 -> 100
    level >= 15 -> 250
    level >= 14 -> 500
    level >= 12 -> 1000
    level >= 11 -> 2000
    level >= 10 -> 5000
    else -> 20000
}
