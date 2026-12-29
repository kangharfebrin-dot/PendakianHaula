package id.haula.trail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable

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
