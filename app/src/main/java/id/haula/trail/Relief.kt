package id.haula.trail

import android.graphics.*
import kotlin.math.*
import org.mapsforge.core.model.Point

/** Draw a translucent shaded relief and vector contour lines on Mapsforge's layer thread. */
class Relief(private val dem: Terrain, private val density: Float) {
    private class Block(
        val shade: Bitmap,
        val minor: FloatArray,
        val major: FloatArray,
        val labels: List<Triple<Float, Float, Int>>,
    )

    // At zoom 10 a tall phone can display 32 terrain tiles at once.
    private val cache =
        object : LinkedHashMap<Int, Block>(40, .75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Block>?) = size > 40
        }
    private val brush = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    private class Lines {
        private var values = FloatArray(1024)
        private var size = 0

        fun line(x: Float, y: Float, x1: Float, y1: Float) {
            if (size == values.size) values = values.copyOf(values.size * 2)
            values[size++] = x
            values[size++] = y
            values[size++] = x1
            values[size++] = y1
        }

        fun result() = values.copyOf(size)
    }

    private fun build(z: Int, tx: Int, ty: Int): Block? {
        val h = dem.tile(z, tx, ty) ?: return null
        val right = dem.tile(z, tx + 1, ty)
        val below = dem.tile(z, tx, ty + 1)
        val diag = dem.tile(z, tx + 1, ty + 1)
        fun original(x: Int, y: Int): Int =
            when {
                x == 256 && y == 256 -> (diag?.get(0) ?: h.last()).toInt()
                x == 256 -> (right?.get(y * 256) ?: h[y * 256 + 255]).toInt()
                y == 256 -> (below?.get(x) ?: h[255 * 256 + x]).toInt()
                else -> h[y * 256 + x].toInt()
            }
        // Reuse the normal 2D contour lattice. Compute each enhanced node
        // once, including shared east/south borders, off the UI thread.
        val patches = dem.corridors.takeIf { z == 12 }
        val rows = arrayOfNulls<ShortArray>(257)
        if (patches != null) {
            val west = (tx*256+.5)*360.0/1048576 - 180
            val unit = 360.0/1048576
            for (y in 0..256) {
                val lat = atan(sinh(PI*(1-2*(ty*256+y+.5)/1048576)))/RAD
                if (!patches.intersects(lat,west,west+256*unit)) continue
                rows[y] = ShortArray(257) { x ->
                    patches.enhance(lat,west+x*unit,original(x,y).toDouble()).roundToInt().toShort()
                }
            }
        }
        fun get(x: Int,y: Int) = rows[y]?.get(x)?.toInt() ?: original(x,y)
        val major = Lines()
        val minor = Lines()
        val step = if (z == 10) 100 else 25
        val colors = IntArray(65536)
        val labels = ArrayList<Triple<Float, Float, Int>>()
        val cells = BooleanArray(1024)
        val xLine = FloatArray(4)
        val yLine = FloatArray(4)
        var n = 0
        fun hit(x: Float, y: Float) {
            xLine[n] = x
            yLine[n++] = y
        }
        for (y in 0..255) for (x in 0..255) {
            val a = get(x, y)
            val b = get(x + 1, y)
            val c = get(x + 1, y + 1)
            val d = get(x, y + 1)
            if (a + b + c + d == 0) continue
            val l = ((a - c) * (if (z == 10) .97 else 2.8)).roundToInt().coerceIn(-86, 94)
            colors[y * 256 + x] =
                if (l > 0) Color.argb(l, 250, 242, 191) else Color.argb(-l, 17, 58, 48)
            val hi = max(max(a, b), max(c, d))
            var level = (min(min(a, b), min(c, d)) / step + 1) * step
            while (level <= hi) {
                n = 0
                if ((a < level) != (b < level))
                    hit(x + (level - a).toFloat() / (b - a), y.toFloat())
                if ((b < level) != (c < level)) hit(x + 1f, y + (level - b).toFloat() / (c - b))
                if ((c < level) != (d < level)) hit(x + (level - d).toFloat() / (c - d), y + 1f)
                if ((d < level) != (a < level))
                    hit(x.toFloat(), y + (level - a).toFloat() / (d - a))
                val big = level % (step * 5) == 0
                val lines = if (big) major else minor
                if (n == 4 && ((a + b + c + d < level * 4) == (a < level))) {
                    lines.line(xLine[0], yLine[0], xLine[1], yLine[1])
                    lines.line(xLine[2], yLine[2], xLine[3], yLine[3])
                } else if (n == 4) {
                    lines.line(xLine[0], yLine[0], xLine[3], yLine[3])
                    lines.line(xLine[1], yLine[1], xLine[2], yLine[2])
                } else if (n == 2) lines.line(xLine[0], yLine[0], xLine[1], yLine[1])
                val id = (y / 8) * 32 + x / 8
                if (n > 0 && big && !cells[id]) {
                    cells[id] = true
                    labels.add(Triple(xLine[0], yLine[0], level))
                }
                level += step
            }
        }
        return Block(
            Bitmap.createBitmap(colors, 256, 256, Bitmap.Config.ARGB_8888),
            minor.result(),
            major.result(),
            labels,
        )
    }

    internal fun draw(
        canvas: Canvas,
        zoom: Int,
        tileSize: Int,
        origin: Point,
        shade: Boolean,
        contours: Boolean,
        layout: MapLabels,
        dark: Boolean,
    ) {
        if (zoom < 10 || !(shade || contours)) return
        val scale = (1 shl (zoom - 10)) * tileSize.toDouble()
        val used = HashSet<Long>()
        fun paint(z: Int, x: Int, y: Int) {
            val code = (z shl 26) + (x shl 13) + y
            val sz = scale / (if (z == 10) 1 else 4)
            val left = (x * sz - origin.x).toFloat()
            val top = (y * sz - origin.y).toFloat()
            if (left > canvas.width || top > canvas.height || left + sz < 0 || top + sz < 0) return
            val tile = cache[code] ?: build(z, x, y)?.also { cache[code] = it } ?: return
            val unit = sz.toFloat() / 256
            brush.style = Paint.Style.FILL
            brush.alpha = 255
            if (shade)
                canvas.drawBitmap(
                    tile.shade,
                    null,
                    RectF(left, top, left + sz.toFloat(), top + sz.toFloat()),
                    brush,
                )
            if (!contours || zoom < 11) return
            canvas.save()
            canvas.translate(left + unit * .5f, top + unit * .5f)
            canvas.scale(unit, unit)
            if (zoom >= 12) {
                brush.color = if (dark) 0x52d9cda9 else 0x49695127
                brush.strokeWidth = .55f * density / unit
                canvas.drawLines(tile.minor, brush)
            }
            brush.color = if (dark) 0x94ebcc90.toInt() else 0x85684821.toInt()
            brush.strokeWidth = .9f * density / unit
            canvas.drawLines(tile.major, brush)
            canvas.restore()
            if (zoom >= 12) {
                brush.textSize = 9.5f * density
                for ((i, j, h) in tile.labels) {
                    val cx = left + (i + .5f) * unit
                    val cy = top + (j + .5f) * unit
                    if (cx !in 0f..canvas.width.toFloat() || cy !in 0f..canvas.height.toFloat())
                        continue
                    val key =
                        (cx / (114 * density)).toLong() * 50000 + (cy / (80 * density)).toLong()
                    if (key in used || !layout.contour(cx - 4*density, cy - 12*density, 33*density, 17*density)) continue
                    used.add(key)
                    brush.color = if (dark) 0xdf112c2a.toInt() else 0xdffaf6dc.toInt()
                    brush.style = Paint.Style.STROKE
                    brush.strokeWidth = 2 * density
                    canvas.drawText(h.toString(), cx, cy, brush)
                    brush.color = if (dark) 0xffecd7b0.toInt() else 0xff76552e.toInt()
                    brush.style = Paint.Style.FILL
                    canvas.drawText(h.toString(), cx, cy, brush)
                }
            }
        }
        for (x in
            floor(origin.x / scale).toInt()..floor((origin.x + canvas.width) / scale)
                    .toInt()) for (y in
            floor(origin.y / scale).toInt()..floor((origin.y + canvas.height) / scale).toInt()) {
            if (zoom < 13) paint(10, x, y)
            else
                for (i in 0..3) for (j in 0..3) {
                    val tx = x * 4 + i
                    val ty = y * 4 + j
                    val left = (tx * scale / 4 - origin.x).toFloat()
                    val top = (ty * scale / 4 - origin.y).toFloat()
                    if (
                        left > canvas.width ||
                            top > canvas.height ||
                            left + scale / 4 < 0 ||
                            top + scale / 4 < 0
                    )
                        continue
                    if (dem.has(12, tx, ty)) paint(12, tx, ty)
                    else {
                        canvas.save()
                        canvas.clipRect(
                            left,
                            top,
                            left + (scale / 4).toFloat(),
                            top + (scale / 4).toFloat(),
                        )
                        paint(10, x, y)
                        canvas.restore()
                    }
                }
        }
    }
}
