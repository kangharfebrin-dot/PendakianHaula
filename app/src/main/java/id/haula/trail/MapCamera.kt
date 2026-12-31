package id.haula.trail

import androidx.compose.runtime.Composable
import androidx.core.content.edit
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable

/** Last viewport of the main map only. It deliberately stores no fix,
 * timestamp, name, track or pin. History remains in memory. */
internal fun readViewport(context:android.content.Context):MapPlane? {
    val p=context.getSharedPreferences("mainViewport",0)
    return runCatching {
        val a=p.getString("view",null)?.split(',')?.map { it.toDouble() } ?: return null
        if (a.size!=4 || a.any { !it.isFinite() }) return null
        val at=Geo(a[0],a[1])
        if (!at.valid() || a[2] !in MIN_ZOOM..MAX_ZOOM) return null
        MapPlane(at,a[2],signedAngle(a[3]),256)
    }.getOrNull()
}

internal fun saveViewport(context:android.content.Context, plane:MapPlane?) {
    val s=plane?.let { "${it.center.lat},${it.center.lon},${it.zoom},${it.angle}" }
    context.getSharedPreferences("mainViewport",0).edit { putString("view",s) }
}

/** Only the camera pose survives navigation. Never retain a View in the saved state. */
class MapCamera(private var pose: DoubleArray? = null) {
    private var attached: HaulaMap? = null

    private fun current(): DoubleArray? {
        val map = attached ?: return pose
        val at = map.centerPoint
        return doubleArrayOf(at.lat, at.lon, map.plane.zoom, map.plane.angle)
    }

    internal fun attach(map: HaulaMap): Boolean {
        attached = map
        val saved = pose ?: return false
        val center = Geo(saved[0],saved[1])
        if (!center.valid()) return false
        map.restoredView = true
        map.restore(center, saved[2], saved.getOrElse(3) { 0.0 })
        return true
    }

    internal fun detach(map: HaulaMap) {
        if (map !== attached) return
        pose = current()
        attached = null
    }

    companion object {
        val state = Saver<MapCamera,DoubleArray>(save = { it.current() }, restore = { MapCamera(it) })
    }
}

@Composable
fun rememberMapCamera() = rememberSaveable(saver = MapCamera.state) { MapCamera() }
