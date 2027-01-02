package id.haula.trail

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.Path

/** Computed by the layer worker. No activity, receiver, bitmap or view is
 * retained here. Once the list is published only the UI thread reads it. */
internal class MapStamp(
    at: Geo, val x: Float, val y: Float, val symbol: MapSymbol, title: String?, val size: Float,
) {
    val u = tileX(at.lon, 0)
    val v = tileY(at.lat, 0)
    val identity = at.lat.toBits() xor java.lang.Long.rotateLeft(at.lon.toBits(), 19)
    val text = title?.take(36)
    val short = text?.takeIf { symbol == MapSymbol.Peak && " · " in it }
        ?.substringBefore(" · ")?.removePrefix("Gunung ")
    var width = 0f
        private set
    private var compactWidth = 0f

    fun measure(paint: Paint, dp: Float) {
        text?.let { width = paint.measureText(it) + dp * 5 }
        short?.let { compactWidth = paint.measureText(it) + dp * 5 }
    }

    fun place(labels: MapLabels, px: Float, py: Float, dp: Float): String? {
        if (text == null || width <= 0f) return null
        val gap = 12 * dp * size
        if (labels.place(px, py, width, 17 * dp, gap, identity)) return text
        if (short != null && labels.place(px, py, compactWidth, 17 * dp, gap, identity)) return short
        return null
    }
}

internal class GuideStamp(
    val u: Double, val v: Double, val ux: Float, val uy: Float, val name: String, val width: Float,
)

internal class ContourStamp(val u:Double,val v:Double,val text:String)
internal class MapLegend(
    val marks: List<MapStamp> = emptyList(),
    val guides: List<GuideStamp> = emptyList(),
    val route: List<Geo> = emptyList(),
    val contours: List<ContourStamp> = emptyList(),
)

/** A frame may be older than the user's current zoom or bearing. Keep
 * the symbols anchored in Mercator space and draw the text directly at
 * display resolution, just like the live route and position. */
internal class MapInk(private val dp: Float) {
    private val labels = MapLabels()
    private val symbols = MapSymbols()
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT_BOLD
        textSize = 11.5f * dp
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 3.4f * dp
    }
    private val heightPen=Paint(pen).apply {
        textAlign=Paint.Align.CENTER
        textSize=10f*dp
        strokeWidth=2.45f*dp
    }
    private var levelXY=FloatArray(32)
    private var stable=HashSet<Long>()
    private var placed=HashSet<Long>()
    private var xy = FloatArray(64)
    private var last: MapLegend? = null
    private val arrow = Path()
    private var guideXY = FloatArray(32)
    private var lastPlane: MapPlane? = null
    private var lastScene: Scene? = null
    private var lastW = 0
    private var lastH = 0
    private var lastViewportW = 0
    private var lastViewportH = 0
    private var lastClipped = false
    private var titles = arrayOfNulls<String>(16)

    fun draw(canvas: Canvas, legend: MapLegend, p: MapPlane, s: Scene,
             w: Int, h: Int, viewportW: Int, viewportH: Int, clipped: Boolean) {
        val stamps = legend.marks
        val guides = if (s.guides && s.reference === legend.route) legend.guides else emptyList()
        val levels=if(s.profile.showContours && p.level>=12) legend.contours else emptyList()
        if (stamps.isEmpty() && guides.isEmpty() && levels.isEmpty()) {
            last = null
            lastScene = null
            return
        }
        if (last !== legend || lastPlane !== p || lastScene !== s || lastW != w || lastH != h ||
            lastViewportW != viewportW || lastViewportH != viewportH || lastClipped != clipped) {
            val cx = w * .5f
            val cy = h * .5f
            labels.reset(w, h, dp)
            labels.reserveControls(s, w, h, viewportW, viewportH, clipped, dp)
            if (titles.size < stamps.size) {
                titles = arrayOfNulls(stamps.size + 8)
                xy = FloatArray(4 * titles.size)
            } else titles.fill(null)
            for (i in stamps.indices) {
                val f = stamps[i]
                val u = (f.u - p.x) * p.scale
                val v = (f.v - p.y) * p.scale
                val x = cx + (u * p.cosA - v * p.sinA).toFloat()
                val y = cy + (u * p.sinA + v * p.cosA).toFloat()
                val n = i * 4
                xy[n] = x
                xy[n + 1] = y
                labels.marker(x, y, 8f * dp * f.size)
            }
            fun reserve(at: Geo, radius: Float) {
                labels.marker(cx + p.px(at).toFloat(), cy + p.py(at).toFloat(), dp * radius)
            }
            s.position?.let { reserve(it, 13f) }
            s.visual?.let { reserve(it,13f) }
            s.target?.let { reserve(it, 10f) }
            val path = s.reference.ifEmpty { s.path }
            if (s.ruler) path.forEach { reserve(it, 8f) }
            else {
                path.firstOrNull()?.let { reserve(it, 8f) }
                path.lastOrNull()?.let { reserve(it, 8f) }
            }
            if (guideXY.size < guides.size * 2) guideXY = FloatArray(guides.size * 2 + 16)
            for (i in guides.indices) {
                val g = guides[i]
                val u = (g.u - p.x) * p.scale
                val v = (g.v - p.y) * p.scale
                val x = cx + (u * p.cosA - v * p.sinA).toFloat()
                val y = cy + (u * p.sinA + v * p.cosA).toFloat()
                val show = labels.contour(x - g.width * .5f, y - 9 * dp, g.width, 18 * dp)
                guideXY[i * 2] = if (show) x else Float.NaN
                guideXY[i * 2 + 1] = y
            }
            // Give still-visible names their previous slot first. New labels
            // yield at the border instead of displacing a label every frame.
            placed.clear()
            for(pass in 0..1) for (i in stamps.indices) {
                val id=stamps[i].identity
                if((id in stable)!=(pass==0)) continue
                val n = i * 4
                val x = xy[n]
                val y = xy[n + 1]
                if (x < 0 || y < 0 || x > w || y > h) continue
                titles[i] = stamps[i].place(labels, x, y, dp) ?: continue
                placed.add(id)
                xy[n + 2] = labels.left + dp * 2.5f
                xy[n + 3] = labels.top + dp * 12.5f
            }
            val swap=stable; stable=placed; placed=swap
            if(levelXY.size<levels.size*2) levelXY=FloatArray(levels.size*2+16)
            for(i in levels.indices) {
                val f=levels[i]
                val u=(f.u-p.x)*p.scale
                val v=(f.v-p.y)*p.scale
                val x=cx+(u*p.cosA-v*p.sinA).toFloat()
                val y=cy+(u*p.sinA+v*p.cosA).toFloat()
                val show=labels.contour(x-18*dp,y-9*dp,36*dp,18*dp)
                levelXY[2*i]=if(show) x else Float.NaN
                levelXY[2*i+1]=y+3.3f*dp
            }
            last = legend
            lastPlane = p
            lastScene = s
            lastW = w
            lastH = h
            lastViewportW = viewportW
            lastViewportH = viewportH
            lastClipped = clipped
        }

        val contrast=s.dark || s.satellite
        for(i in levels.indices) {
            val x=levelXY[2*i]
            if(!x.isFinite()) continue
            val y=levelXY[2*i+1]
            heightPen.style=Paint.Style.STROKE
            heightPen.color=if(contrast) 0xf5102826.toInt() else 0xfafffbe7.toInt()
            canvas.drawText(levels[i].text,x,y,heightPen)
            heightPen.style=Paint.Style.FILL
            heightPen.color=if(contrast) 0xffffdfa1.toInt() else 0xff664119.toInt()
            canvas.drawText(levels[i].text,x,y,heightPen)
        }
        if (guides.isNotEmpty()) drawGuides(canvas, p, contrast, guides)
        val pad = 12 * dp
        for (i in stamps.indices.reversed()) {
            val n = i * 4
            val x = xy[n]
            val y = xy[n + 1]
            if (x < -pad || y < -pad || x > w + pad || y > h + pad) continue
            val f = stamps[i]
            symbols.draw(canvas, x, y, dp * f.size, f.symbol, contrast)
        }
        for (i in stamps.indices) {
            val name = titles[i] ?: continue
            val mark = stamps[i].symbol
            val n = i * 4
            pen.style = Paint.Style.STROKE
            pen.color = if (contrast) 0xfa102625.toInt() else 0xfcfffef7.toInt()
            canvas.drawText(name, xy[n + 2], xy[n + 3], pen)
            pen.style = Paint.Style.FILL
            pen.color = if (contrast) mark.light else mark.color
            canvas.drawText(name, xy[n + 2], xy[n + 3], pen)
        }
    }

    private fun drawGuides(canvas: Canvas, p: MapPlane, dark: Boolean, guides: List<GuideStamp>) {
        val color = if (dark) 0xffcff59d.toInt() else 0xff123d39.toInt()
        val paper = if (dark) 0xff123d39.toInt() else 0xfffffff6.toInt()
        pen.textSize = 10.5f * dp
        for (i in guides.indices) {
            val x = guideXY[i * 2]
            if (x.isNaN()) continue
            val y = guideXY[i * 2 + 1]
            val g = guides[i]
            if (g.name.isEmpty()) {
                val u = (g.ux * p.cosA - g.uy * p.sinA).toFloat() * dp
                val v = (g.uy * p.cosA + g.ux * p.sinA).toFloat() * dp
                arrow.rewind()
                arrow.moveTo(x - 4*u - 4*v, y - 4*v + 4*u)
                arrow.lineTo(x + 3*u, y + 3*v)
                arrow.lineTo(x - 4*u + 4*v, y - 4*v - 4*u)
                pen.style = Paint.Style.STROKE
                pen.color = paper
                pen.strokeWidth = dp * 4.6f
                canvas.drawPath(arrow, pen)
                pen.color = color
                pen.strokeWidth = dp * 2.1f
                canvas.drawPath(arrow, pen)
            } else {
                val w = (g.width - 11 * dp) * .5f
                pen.style = Paint.Style.FILL
                pen.color = paper
                canvas.drawRoundRect(x-w-5*dp, y-9*dp, x+w+5*dp, y+9*dp, 6*dp, 6*dp, pen)
                pen.color = color
                canvas.drawRoundRect(x-w-4*dp, y-8*dp, x+w+4*dp, y+8*dp, 5*dp, 5*dp, pen)
                pen.color = paper
                canvas.drawText(g.name, x - w, y + 3.5f * dp, pen)
            }
        }
        pen.textSize = 11.5f * dp
        pen.strokeWidth = 3.4f * dp
    }

    fun endpoints(canvas: Canvas, p: MapPlane, s: Scene, w: Int, h: Int) {
        fun dot(at: Geo, color: Int, radius: Float) {
            val x = w * .5f + p.px(at).toFloat()
            val y = h * .5f + p.py(at).toFloat()
            if (x < -12 * dp || y < -12 * dp || x > w + 12 * dp || y > h + 12 * dp) return
            pen.style = Paint.Style.FILL
            pen.color = -1
            canvas.drawCircle(x, y, dp * (radius + 2), pen)
            pen.color = color
            canvas.drawCircle(x, y, dp * radius, pen)
        }
        val path = s.reference.ifEmpty { s.path }
        path.firstOrNull()?.let { dot(it, 0xff213e35.toInt(), 5f) }
        path.lastOrNull()?.let { dot(it, 0xffe15a1e.toInt(), 5f) }
        s.target?.let { dot(it, 0xffad3657.toInt(), 7f) }
    }
}
