package id.haula.trail

import kotlin.math.*

/** All gradients are in ground metres, independent of camera tilt, zoom and vertical exaggeration. */
internal data class FieldSlope(val degrees: Double, val downhill: Double?, val spacing: Double)

internal fun groundSlope(east: Double, south: Double, spacing: Double): FieldSlope? {
    if (!east.isFinite() || !south.isFinite() || !spacing.isFinite() || spacing <= 0) return null
    val degrees = atan(hypot(east,south))/RAD
    return FieldSlope(degrees, if (degrees < 1.0) null else azimuth(atan2(-east,south)/RAD),spacing)
}

internal fun Terrain.slopeAt(at: Geo): FieldSlope? {
    if (!at.valid() || surfaceHeight(at) == null) return null
    val delta = if (has(12,tileX(at.lon,12).toInt(),tileY(at.lat,12).toInt())) 38.0 else 153.0
    fun height(angle: Double) = projectPoint(at,angle,delta)?.let { surfaceHeight(it) }
    val east = ((height(90.0) ?: return null)-(height(270.0) ?: return null))/(2*delta)
    val south = ((height(180.0) ?: return null)-(height(0.0) ?: return null))/(2*delta)
    return groundSlope(east,south,delta)
}

internal val slopeStops = intArrayOf(0, 10, 20, 30, 40, 50)
internal val slopeTones = intArrayOf(
    0xff397898.toInt(), 0xff58bda9.toInt(), 0xffd6dd83.toInt(),
    0xffffb84c.toInt(), 0xffe46646.toInt(), 0xff922f64.toInt(),
)

internal val heightTones = intArrayOf(
    0xff176566.toInt(),0xff428861.toInt(),0xff83af6f.toInt(),0xffc5cf80.toInt(),
    0xffedce91.toInt(),0xffc5825d.toInt(),0xff96665c.toInt(),0xffebe4d7.toInt(),
)

// Hypsometric tint. The colours describe elevation, not surveyed land cover.
internal val landscapeTones = intArrayOf(
    0xff1f5858.toInt(),0xff326c50.toInt(),0xff4d8152.toInt(),0xff6f9659.toInt(),
    0xff99ac69.toInt(),0xffc1b37e.toInt(),0xffb29d89.toInt(),0xffe4ded4.toInt(),
)
