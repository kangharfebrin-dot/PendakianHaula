package id.haula.trail

import kotlin.math.*

/** Width needed to turn the visible map through any bearing. The view
 * keeps the same pair of surfaces through the first pinch and rotation. */
internal fun turnSpan(w: Int, h: Int) = ceil(hypot(w.toDouble(), h.toDouble()) * 1.02).toInt()

/** Mapsforge centres the bitmap at (view - buffer) / 2. Choose each axis
 * independently so an integral zoom at north-up never starts on half a
 * pixel, which would filter out the solid centre of narrow footpaths. */
internal fun turnExtent(pixels: Int, diagonal: Int, overdraw: Double): Int {
    val n = max(diagonal, (pixels * overdraw).toInt())
    return n + ((n - pixels) and 1)
}

internal fun canReserveTurn(w: Int, h: Int, maxBytes: Long, spareBytes: Long): Boolean {
    if (w <= 0 || h <= 0) return false
    val side = turnSpan(w, h).toLong() + 1L
    if (side > 8192) return false
    // Include room for both surfaces, tile references and work in flight.
    val estimate = side * side * 8L
    return estimate <= maxBytes / 4 && spareBytes - estimate > (84L shl 20)
}

/** All distances here are physical screen pixels relative to the *visible* centre.
 * Preserve doubles up to the final subtraction, especially at street-level zoom. */
internal const val MIN_ZOOM = 3.0
internal const val MAX_ZOOM = 20.0
internal fun signedAngle(degrees: Double): Double {
    val d = degrees % 360.0
    return when {
        d > 180 -> d - 360
        d < -180 -> d + 360
        else -> d
    }
}

internal data class MapPlane(val center: Geo, val zoom: Double, val angle: Double, val tile: Int) {
    // The last level magnifies the native archive. It never requests nonexistent tiles.
    val level get() = zoom.toInt().coerceIn(3, 19)
    val scale = tile * 2.0.pow(zoom)
    val x = tileX(center.lon, 0)
    val y = tileY(center.lat, 0)
    val cosA = cos(angle * RAD)
    val sinA = sin(angle * RAD)
    fun metersPerPixel(at: Geo) = cos(at.lat * RAD) * (2 * PI * EARTH) / scale

    fun px(p: Geo) = ((tileX(p.lon, 0) - x) * cosA - (tileY(p.lat, 0) - y) * sinA) * scale
    fun py(p: Geo) = ((tileX(p.lon, 0) - x) * sinA + (tileY(p.lat, 0) - y) * cosA) * scale

    private fun geo(u: Double, v: Double) = Geo(
        (atan(sinh(PI * (1 - 2 * v.coerceIn(0.0, 1.0)))) / RAD).coerceIn(-85.0, 85.0),
        u.coerceIn(0.0, 1.0) * 360 - 180,
    )

    fun at(dx: Double, dy: Double) =
        geo(x + (dx * cosA + dy * sinA) / scale, y + (dy * cosA - dx * sinA) / scale)

    /** Solve for the centre that carries the old focal point onto the new one.
     * Use the clamped scale in the inverse, so panning still works at both limits. */
    fun transform(oldX: Double, oldY: Double, newX: Double, newY: Double,
                  toZoom: Double = zoom, toAngle: Double = angle): MapPlane {
        if (!toZoom.isFinite() || !toAngle.isFinite() ||
            !oldX.isFinite() || !oldY.isFinite() || !newX.isFinite() || !newY.isFinite()) return this
        val z = toZoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        val a = signedAngle(toAngle)
        val factor = tile * 2.0.pow(z)
        val c = cos(a * RAD)
        val s = sin(a * RAD)
        val u = (oldX * cosA + oldY * sinA) / scale - (newX * c + newY * s) / factor
        val v = (oldY * cosA - oldX * sinA) / scale - (newY * c - newX * s) / factor
        return MapPlane(if (u == 0.0 && v == 0.0) center else geo(x + u, y + v), z, a, tile)
    }

    fun pan(dx: Double, dy: Double) = transform(0.0, 0.0, dx, dy)

    /** Long journeys should show the destination immediately, not request
     * every tile between the previous region and the new GPS fix. Keep the
     * last part of the approach on screen, in the original travel direction. */
    fun landing(target:Geo,z:Double,w:Int,h:Int):MapPlane {
        val goal=copy(center=Geo(target.lat,target.lon),zoom=z)
        val dx=goal.px(center)
        val dy=goal.py(center)
        val amount=min(1.0,min(w,h).coerceAtLeast(0)*.14/hypot(dx,dy).coerceAtLeast(1.0))
        return goal.copy(center=goal.at(dx*amount,dy*amount))
    }

    /** Ease in projected space, keeping the user's zoom and bearing intact. */
    fun towards(target: Geo, fraction: Double): MapPlane {
        if (fraction <= 0.0) return this
        if (fraction >= 1.0) return copy(center = Geo(target.lat, target.lon))
        val t = fraction * fraction * (3 - 2 * fraction)
        return copy(center = geo(x + (tileX(target.lon, 0) - x) * t, y + (tileY(target.lat, 0) - y) * t))
    }

    /** Suppress camera jitter within a fraction of the reported uncertainty.
     * The live marker, distance calculations and recorder still use the fix. */
    fun needsGpsPan(p: Geo, accuracy: Double?, density: Float, calibrated: Int = 0): Boolean {
        val noise = accuracy?.takeIf { it.isFinite() && it > 0 }?.times(.32) ?: 3.0
        val visual = metersPerPixel(p) * density * 1.5
        val floor = if (accuracy != null && accuracy in 10.0..48.0) calibrated.coerceIn(0,10) else 0
        val threshold = maxOf(visual, noise, floor.toDouble()).coerceIn(2.0, 12.0)
        return distance(center,p) > threshold
    }

    /** Shift the optical centre in the outgoing GPX direction. The actual
     * marker stays at its real fix, inside the middle 60% at any rotation. */
    /** Keep the marker on screen and leave room to read the next turn.
     * Near the end of a leg the lead tends to zero without a cutoff. */
    fun tourTarget(p:Geo, next:Geo?, w:Int, h:Int):Geo {
        if (next==null || min(w,h)<=0) return p
        val located=copy(center=p)
        val dx=located.px(next)
        val dy=located.py(next)
        val scale=min(.70,min(w,h)*.15/hypot(dx,dy).coerceAtLeast(1.0))
        return located.at(dx*scale,dy*scale)
    }

    fun lead(p:Geo, next:Geo?,w:Int,h:Int): Geo {
        if (next==null || min(w,h)<=0 || distance(p,next)<4) return p
        val located=copy(center=p)
        val dx=located.px(next)
        val dy=located.py(next)
        val scale=min(min(w,h)*.18/hypot(dx,dy).coerceAtLeast(1.0),1.75)
        return located.at(dx*scale,dy*scale)
    }

    fun fits(p: Geo, w: Int, h: Int) =
        abs(px(p)) <= w * .34 && abs(py(p)) <= h * .27

    fun barLength(maxPixels: Float): Int {
        val span = maxPixels * metersPerPixel(center)
        val base = 10.0.pow(floor(log10(max(1.0, span))))
        return (base * when {
            span >= base * 5 -> 5
            span >= base * 2 -> 2
            else -> 1
        }).roundToInt()
    }
}
