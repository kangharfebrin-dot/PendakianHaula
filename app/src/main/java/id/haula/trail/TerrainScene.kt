package id.haula.trail

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.*

/**
 * Local orthographic mesh. Coordinates are metres east, south, and up. A depth buffer keeps both
 * ridges and the draped track occluded on the far side.
 */
class TerrainScene(
    private val terrain: Terrain,
    val center: Geo,
    val radius: Double,
    points: List<Geo>,
) {
    private val n = 104
    private val samples = FloatArray((n + 1) * (n + 1))
    private val scale = 1.0 / (EARTH * RAD)
    private val longitude = scale / cos(center.lat * RAD)
    private val cell = 2 * radius / n
    private val route = ArrayList<FloatArray>()
    val low: Float
    val high: Float
    val detailed: Boolean
    private val tones =
        listOf(
            0xff2e7461,
            0xff529566,
            0xff8db56c,
            0xffc1ca81,
            0xffe7ce8e,
            0xffc1956d,
            0xffa47862,
            0xffe0d6be,
        )

    init {
        detailed = terrain.has(12, tileX(center.lon, 12).toInt(), tileY(center.lat, 12).toInt())
        for (y in 0..n) for (x in 0..n) {
            val p =
                Geo(
                    center.lat + (radius - cell * y) * scale,
                    center.lon + (cell * x - radius) * longitude,
                )
            samples[y * (n + 1) + x] = terrain.elevation(p)?.toFloat() ?: Float.NaN
        }
        require(samples.count { !it.isNaN() } > n * n / 2) {
            "Area ini di luar cakupan data medan."
        }
        high = samples.filterNot { it.isNaN() }.maxOrNull() ?: 0f
        low = samples.filterNot { it.isNaN() }.minOrNull() ?: 0f
        route.addAll(surface(points))
    }

    private fun surface(points: List<Geo>): List<FloatArray> {
        val coords = ArrayList<FloatArray>()
        var fresh = true
        for (p in points) {
            val x = (p.lon - center.lon) / longitude
            val y = (center.lat - p.lat) / scale
            if (abs(x) > radius || abs(y) > radius) {
                fresh = true
                continue
            }
            val h = terrain.elevation(p)?.toFloat() ?: continue
            coords.add(floatArrayOf(x.toFloat(), y.toFloat(), h, if (fresh || p.start) 1f else 0f))
            fresh = false
        }
        return coords
    }

    private fun color(level: Float, shade: Float): Int {
        if (level <= 0) return 0xff50989b.toInt()
        val h = (level / max(1600f, high) * tones.lastIndex).coerceIn(0f, tones.lastIndex - .001f)
        val a = tones[h.toInt()].toInt()
        val b = tones[h.toInt() + 1].toInt()
        val r = h - h.toInt()
        fun mix(u: Int, v: Int) = ((u * (1 - r) + v * r) * shade).toInt().coerceIn(0, 255)
        return Color.rgb(
            mix(Color.red(a), Color.red(b)),
            mix(Color.green(a), Color.green(b)),
            mix(Color.blue(a), Color.blue(b)),
        )
    }

    fun render(angle: Float, tilt: Float, stretch: Float, zoom: Float, recorded: List<Geo> = emptyList(), fix: Geo? = null): Bitmap {
        val w = 800
        val h = 760
        val rgb = IntArray(w * h)
        val depth = FloatArray(w * h) { Float.NEGATIVE_INFINITY }
        val co = cos(angle * RAD).toFloat()
        val si = sin(angle * RAD).toFloat()
        val ax = sin(tilt * RAD).toFloat()
        val az = cos(tilt * RAD).toFloat()
        val mult = (w * .31 / radius * zoom).toFloat()
        val mid = (high + low) * .5f
        fun project(x: Float, y: Float, z: Float): FloatArray {
            val horizontal = x * co - y * si
            val front = x * si + y * co
            val elev = (z - mid) * stretch
            return floatArrayOf(
                w * .5f + horizontal * mult,
                h * .49f + (front * ax - elev * az) * mult,
                (front * az + elev * ax) * mult,
            )
        }
        fun tri(a: FloatArray, b: FloatArray, c: FloatArray, shade: Int) {
            val dx1 = b[0] - a[0]
            val dx2 = c[0] - a[0]
            val dy1 = b[1] - a[1]
            val dy2 = c[1] - a[1]
            val determinant = dx1 * dy2 - dx2 * dy1
            if (abs(determinant) < .00001f) return
            val x0 = min(a[0], min(b[0], c[0])).toInt().coerceAtLeast(0)
            val x1 = max(a[0], max(b[0], c[0])).toInt().coerceAtMost(w - 1)
            val y0 = min(a[1], min(b[1], c[1])).toInt().coerceAtLeast(0)
            val y1 = max(a[1], max(b[1], c[1])).toInt().coerceAtMost(h - 1)
            for (y in y0..y1) {
                val yy = y - a[1]
                for (x in x0..x1) {
                    val xx = x - a[0]
                    val u = (xx * dy2 - yy * dx2) / determinant
                    val v = (yy * dx1 - xx * dy1) / determinant
                    if (u < -.0001f || v < -.0001f || u + v > 1.0001f) continue
                    val pos = y * w + x
                    val z = a[2] + u * (b[2] - a[2]) + v * (c[2] - a[2])
                    if (z > depth[pos]) {
                        depth[pos] = z
                        rgb[pos] = shade
                    }
                }
            }
        }
        val mesh =
            Array(samples.size) { i ->
                project(
                    ((i % (n + 1)) * cell - radius).toFloat(),
                    ((i / (n + 1)) * cell - radius).toFloat(),
                    samples[i],
                )
            }
        fun wall(i: Int, j: Int, color: Int) {
            fun base(k: Int) =
                project(
                    ((k % (n + 1)) * cell - radius).toFloat(),
                    ((k / (n + 1)) * cell - radius).toFloat(),
                    low - (radius * .12 / stretch).toFloat(),
                )
            val a = base(i)
            val b = base(j)
            tri(a, mesh[i], mesh[j], color)
            tri(a, mesh[j], b, color)
        }
        for (y in 0 until n) for (x in 0 until n) {
            val i = y * (n + 1) + x
            val j = i + n + 1
            val a = samples[i]
            val b = samples[i + 1]
            val c = samples[j + 1]
            val d = samples[j]
            val e = (a + b + c + d) * .25f
            if (e.isNaN()) continue
            val east = ((b - a + c - d) * .5 / cell).toFloat()
            val south = ((d - a + c - b) * .5 / cell).toFloat()
            val sun = (.64f + east * .72f + south * .58f) / sqrt(1 + east * east + south * south)
            val shade = (.48f + sun * .82f).coerceIn(.35f, 1.26f)
            val fill = color(e, shade)
            tri(mesh[i], mesh[i + 1], mesh[j + 1], fill)
            tri(mesh[i], mesh[j + 1], mesh[j], fill)
            if (x == 0) wall(i, j, 0xff446554.toInt())
            if (x == n - 1) wall(i + 1, j + 1, 0xff2f5348.toInt())
            if (y == 0) wall(i, i + 1, 0xff274a3f.toInt())
            if (y == n - 1) wall(j, j + 1, 0xff395b50.toInt())
        }
        val canvas = Bitmap.createBitmap(rgb, w, h, Bitmap.Config.ARGB_8888)
        fun visiblePath(line: List<FloatArray>): android.graphics.Path {
        val path = android.graphics.Path()
        var last: FloatArray? = null
        var pen = false
        for (pt in line) {
            val b = project(pt[0], pt[1], pt[2])
            val a = last
            if (a != null && pt[3] == 0f) {
                val steps = max(1, hypot(a[0] - b[0], a[1] - b[1]).toInt())
                for (i in 0..steps) {
                    val t = i.toFloat() / steps
                    val u = a[0] + t * (b[0] - a[0])
                    val v = a[1] + t * (b[1] - a[1])
                    val z = a[2] + t * (b[2] - a[2])
                    if (
                        u in 0f..w - 1f &&
                            v in 0f..h - 1f &&
                            z + 9 >= depth[v.toInt() * w + u.toInt()]
                    ) {
                        if (pen) path.lineTo(u, v) else path.moveTo(u, v)
                        pen = true
                    } else pen = false
                }
            } else pen = false
            last = b
        }
        return path
        }
        val path = visiblePath(route)
        val mutable = canvas.copy(Bitmap.Config.ARGB_8888, true)
        canvas.recycle()
        val out = android.graphics.Canvas(mutable)
        val brush =
            android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                strokeCap = android.graphics.Paint.Cap.ROUND
                strokeJoin = android.graphics.Paint.Join.ROUND
                style = android.graphics.Paint.Style.STROKE
                strokeWidth = 9f
                color = Color.WHITE
            }
        out.drawPath(path, brush)
        brush.strokeWidth = 5f
        brush.color = 0xffeb4d18.toInt()
        out.drawPath(path, brush)
        if (recorded.isNotEmpty()) {
            val trail = visiblePath(surface(recorded))
            brush.strokeWidth = 8f
            brush.color = Color.WHITE
            out.drawPath(trail,brush)
            brush.strokeWidth = 5f
            brush.color = 0xff00875e.toInt()
            out.drawPath(trail,brush)
        }
        if (fix != null) surface(listOf(fix)).firstOrNull()?.let { pt ->
            val q = project(pt[0],pt[1],pt[2])
            brush.style = android.graphics.Paint.Style.FILL
            brush.color = Color.WHITE
            out.drawCircle(q[0],q[1],15f,brush)
            brush.color = 0xff1465de.toInt()
            out.drawCircle(q[0],q[1],10f,brush)
        }
        return mutable
    }
}
