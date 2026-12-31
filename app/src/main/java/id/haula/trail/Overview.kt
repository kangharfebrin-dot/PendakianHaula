package id.haula.trail

import android.content.res.AssetManager
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import androidx.core.graphics.withTranslation
import java.io.DataInputStream
import kotlin.math.*
import org.mapsforge.core.model.Point

/** Local small-scale cartography to avoid empty bands above/below the national extract. */
class Overview(assets: AssetManager) {
    private class Island(val path: Path, val local: Boolean, val box: android.graphics.RectF)

    private val land: List<Island> =
        DataInputStream(assets.open("overview.dat").buffered()).use { input ->
            List(input.readInt()) {
                val local = input.readByte().toInt() == 1
                val shape = Path()
                repeat(input.readInt()) { i ->
                    val x = input.readFloat() * 16384f
                    val y = input.readFloat() * 16384f
                    if (i == 0) shape.moveTo(x, y) else shape.lineTo(x, y)
                }
                shape.close()
                val box = android.graphics.RectF()
                @Suppress("DEPRECATION") shape.computeBounds(box, true)
                Island(shape, local, box)
            }
        }
    // The UI and the map worker can draw different edges concurrently.
    // Per-thread scratch must never refer to the view, a route, or a Context.
    private class LandBrush {
        val viewport=android.graphics.RectF()
        val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
    }

    private companion object {
        val brushes = ThreadLocal.withInitial { LandBrush() }
    }

    internal fun draw(c: Canvas, origin: Point, total: Double, dp: Float, z: Int, dark: Boolean, earth:EarthMap?=null, fraction:Double=0.0, labels:Boolean=true) {
        val brush=checkNotNull(brushes.get())
        val paint=brush.paint
        paint.style=Paint.Style.FILL
        val factor = (total / 16384).toFloat()
        c.drawColor((if (dark) 0xff0b2c34 else 0xffcce5e3).toInt())
        c.withTranslation(-origin.x.toFloat(), -origin.y.toFloat()) {
            c.scale(factor, factor)
            val viewport = brush.viewport
            viewport.set(
                (origin.x / factor).toFloat(),
                (origin.y / factor).toFloat(),
                ((origin.x + c.width) / factor).toFloat(),
                ((origin.y + c.height) / factor).toFloat(),
            )
            paint.color = if (dark) 0x0dffffff else 0x16155448
            paint.strokeWidth = .65f * dp / factor
            if (labels) for (i in -80..180 step if (z > 5) 2 else 5) {
                val x = (tileX(i.toDouble(), 0) * 16384).toFloat()
                val y = (tileY(i.toDouble(), 0) * 16384).toFloat()
                c.drawLine(x, viewport.top, x, viewport.bottom, paint)
                if (i <= 80) c.drawLine(viewport.left, y, viewport.right, y, paint)
            }
            paint.strokeJoin = Paint.Join.ROUND
            for (island in land) {
                if (!android.graphics.RectF.intersects(island.box, viewport)) continue
                if (island.local) {
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = dp * 4 / factor
                    paint.color = if (dark) 0x288dddb9 else 0x223b8883
                    c.drawPath(island.path, paint)
                }
                paint.style = Paint.Style.FILL_AND_STROKE
                paint.strokeWidth = .8f * dp / factor
                paint.color =
                    (if (island.local) {
                            if (dark) 0xff386454 else 0xff8db792
                        } else if (dark) 0xff243e3d else 0xffe0e7d6)
                        .toInt()
                c.drawPath(island.path, paint)
            }
        }
        if (!labels) return
        earth?.draw(c,origin,total,z,dark,fraction)
        val dim=dark || earth!=null
        fun label(
            name: String,
            lat: Double,
            lon: Double,
            local: Boolean = true,
            sea: Boolean = false,
        ) {
            val x = (tileX(lon, 0) * total - origin.x).toFloat()
            val y = (tileY(lat, 0) * total - origin.y).toFloat()
            if (x !in -80f..c.width + 80f || y !in 0f..c.height.toFloat()) return
            paint.textSize = (if (local) 11.6f else 10f) * dp
            paint.letterSpacing = if (local) .03f else .17f
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = dp * 2.6f
            paint.color = (if (dim) 0xcc0a3029 else 0xc8eff4e3).toInt()
            if (local) c.drawText(name, x, y, paint)
            paint.style = Paint.Style.FILL
            paint.color =
                (if (local && dim) 0xfff3eede
                    else if (dim) 0xe6d1e9f0
                    else if (local) 0xff154839 else if (sea) 0xff598892 else 0xff718578)
                    .toInt()
            c.drawText(name, x, y, paint)
        }
        label("Sumatra", -.9, 101.9)
        label("Jawa", -7.6, 109.5)
        label("Kalimantan", -.7, 113.9)
        label("Sulawesi", -2.1, 121.5)
        label("Maluku", -3.7, 129.0)
        label("Papua", -4.3, 137.8)
        label("Nusa Tenggara", -9.6, 121.0)
        if (z >= 5) {
            label("Bali", -8.1, 115.1)
            if (z >= 6) label("Lombok", -8.9, 116.5)
            label("Laut Jawa", -5.4, 112.9, false, true)
        }
        label("SAMUDRA HINDIA", -18.5, 109.0, false, true)
        label("LAUT FILIPINA", 13.2, 133.4, false, true)
        label("AUSTRALIA", -24.5, 133.0, false)
        label("FILIPINA", 13.5, 122.0, false)
        label("MALAYSIA", 4.2, 102.3, false)
        label("VIETNAM", 17.6, 107.0, false)
        label("THAILAND", 14.4, 100.0, false)
        label("TIONGKOK", 31.2, 109.0, false)
    }
}
