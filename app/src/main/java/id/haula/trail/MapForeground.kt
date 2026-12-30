package id.haula.trail

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import androidx.core.graphics.withTranslation
import androidx.core.graphics.withSave
import kotlin.math.*

/** Display-rate drawing only. Never rebuild the tile layer for a moving playback dot. */
internal class MapForeground(private val dp: Float) {
    var left = 12 * dp
    var bottom = 32 * dp
    var first: Geo? = null
    var second: Geo? = null
    var sample: RouteSample? = null
    var heading: Double? = null
    private val area = Path()
    private val pointer = Path().apply {
        moveTo(-6.5f*dp,-5f*dp)
        lineTo(0f,-17f*dp)
        lineTo(6.5f*dp,-5f*dp)
        close()
    }
    private val ringDash = android.graphics.DashPathEffect(floatArrayOf(5*dp,4*dp),0f)
    private var lastRing = 0
    private val ringText = arrayOf("", "")
    private fun format(meters: Int) = if (meters % 1000 == 0) "${meters/1000} km" else "$meters m"

    fun rings(canvas: Canvas, plane: MapPlane, cx: Float, cy: Float, span: Int) {
        if (plane.level < 11 || span <= 0) return
        val step = plane.barLength(span * .21f)
        if (step != lastRing) {
            lastRing = step
            for (i in 0..1) ringText[i] = format(step * (i+1))
        }
        val radius = (step / plane.metersPerPixel(plane.center)).toFloat()
        for (pass in 0..1) {
            pen.color = if (pass == 0) 0xeaffffff.toInt() else 0xff204664.toInt()
            pen.style = Paint.Style.STROKE
            pen.strokeWidth = dp * if (pass == 0) 3.5f else 1.3f
            pen.pathEffect = ringDash
            canvas.drawCircle(cx,cy,radius,pen)
            canvas.drawCircle(cx,cy,2*radius,pen)
            pen.pathEffect = null
            canvas.drawCircle(cx, cy, 3*dp, pen)
            if (pass == 1) pen.style = Paint.Style.FILL
            for (i in 0..1) {
                val label = ringText[i]
                canvas.drawText(label,cx-pen.measureText(label)*.5f,cy+(i+1)*radius+3.5f*dp,pen)
            }
        }
    }
    var replay: List<Geo>? = null
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        typeface = Typeface.DEFAULT_BOLD
        textSize = 10.5f * dp
    }
    private var label = ""
    private var lastMeters = 0

    // Project the actual fix, never a value smoothed for the camera. Both the
    // halo and the centre use the current rotation and fractional zoom.
    private fun position(canvas: Canvas, plane: MapPlane, cx: Float, cy: Float, s: Scene) {
        val p = s.position?.takeIf { it.valid() } ?: return
        val x = cx + plane.px(p).toFloat()
        val y = cy + plane.py(p).toFloat()
        val color = when {
            s.lastKnown -> 0xffb76606.toInt()
            s.off -> 0xffcf292c.toInt()
            else -> 0xff166be2.toInt()
        }
        pen.style = Paint.Style.FILL
        s.accuracy?.takeIf { it.isFinite() && it > 0 }?.let { acc ->
            val radius = (acc / plane.metersPerPixel(p)).toFloat().coerceIn(0f, 6000f)
            pen.color = (color and 0xffffff) or 0x26000000
            canvas.drawCircle(x, y, radius, pen)
            pen.color = (color and 0xffffff) or 0x66000000
            pen.strokeWidth = dp
            pen.style = Paint.Style.STROKE
            canvas.drawCircle(x, y, radius, pen)
            pen.style = Paint.Style.FILL
        }
        pen.color = -1
        canvas.drawCircle(x, y, 10*dp, pen)
        pen.color = color
        canvas.drawCircle(x, y, 8*dp, pen)
        if (s.lastKnown) {
            pen.color = -1
            canvas.drawCircle(x, y, 4*dp, pen)
        }
    }

    // Opposing callouts leave both positions legible on a shared track.
    private fun badge(c: Canvas, plane: MapPlane, cx: Float, cy: Float, p: Geo, a: Boolean) {
        val x = cx + plane.px(p).toFloat()
        val y = cy + plane.py(p).toFloat()
        val tx = (x + (if (a) -15 else 15)*dp).coerceIn(11*dp,max(11*dp,2*cx-11*dp))
        val ty = y + if (y < 35*dp) 21*dp else -21*dp
        if (x !in 0f..(2*cx) || y !in 0f..(2*cy)) return
        pen.style = Paint.Style.FILL
        repeat(2) { pass ->
            val margin = if (pass==0) 1.7f else 0f
            pen.color = if (pass==0) -1 else if (a) 0xff006948.toInt() else 0xff7434a5.toInt()
            pen.strokeWidth = (2+2*margin)*dp
            c.drawLine(x,y,tx,ty,pen)
            c.drawCircle(x,y,(4+margin)*dp,pen)
            c.drawCircle(tx,ty,(9+margin)*dp,pen)
        }
        pen.color = -1
        val label = if (a) "A" else "B"
        c.drawText(label,tx-pen.measureText(label)*.5f,ty+3.5f*dp,pen)
    }

    fun draw(canvas: Canvas, plane: MapPlane, w: Int, h: Int, scene: Scene) {
        val cx = w * .5f
        val cy = h * .5f
        if (scene.codeBox.size == 4 || scene.zones.isNotEmpty()) {
            area.rewind()
            if (scene.codeBox.size==4) {
                scene.codeBox.forEachIndexed { i,p ->
                    val x = cx+plane.px(p).toFloat()
                    val y = cy+plane.py(p).toFloat()
                    if (i==0) area.moveTo(x,y) else area.lineTo(x,y)
                }
                area.close()
            }
            for (p in scene.zones) {
                val r=(scene.zoneRadius/plane.metersPerPixel(p)).toFloat()
                area.addCircle(cx+plane.px(p).toFloat(),cy+plane.py(p).toFloat(),r,Path.Direction.CW)
            }
            val color = if (scene.zones.isEmpty()) 0xff1262de.toInt() else 0xffba2550.toInt()
            pen.style = Paint.Style.FILL
            pen.color = (color and 0xffffff) or 0x35000000
            canvas.drawPath(area,pen)
            pen.style = Paint.Style.STROKE
            pen.color = -1
            pen.strokeWidth = 4f*dp
            canvas.drawPath(area,pen)
            pen.color = color
            pen.strokeWidth = 2f*dp
            canvas.drawPath(area,pen)
        }
        scene.companion?.let { p->
            val x=cx+plane.px(p).toFloat()
            val y=cy+plane.py(p).toFloat()
            pen.style=Paint.Style.STROKE
            pen.strokeWidth=5f*dp
            pen.color=-1
            canvas.drawCircle(x,y,12f*dp,pen)
            pen.strokeWidth=3f*dp
            pen.color=0xff8e29ba.toInt()
            canvas.drawCircle(x,y,12f*dp,pen)
        }
        position(canvas,plane,cx,cy,scene)
        sample?.let { point ->
            val x = cx + plane.px(point.at).toFloat()
            val y = cy + plane.py(point.at).toFloat()
            replay?.let { trail ->
                trace(canvas, plane, trail, point, cx, cy, x, y)
            }
            val color = if (replay == null) 0xffad2952.toInt() else 0xff1262de.toInt()
            pen.style = Paint.Style.FILL
            pen.color = color and 0x00ffffff or 0x32000000
            canvas.drawCircle(x, y, dp * 14, pen)
            heading?.let { direction ->
                canvas.withSave {
                    canvas.translate(x,y)
                    canvas.rotate((direction + plane.angle).toFloat())
                    pen.style = Paint.Style.STROKE
                    pen.strokeWidth = 3.6f*dp
                    pen.color = -1
                    canvas.drawPath(pointer,pen)
                    pen.style = Paint.Style.FILL
                    pen.color = color
                    canvas.drawPath(pointer,pen)
                }
            }
            pen.color = -1
            canvas.drawCircle(x, y, dp * 9, pen)
            pen.color = color
            canvas.drawCircle(x, y, dp * 7, pen)
            pen.color = -1
            canvas.drawCircle(x, y, dp * 2, pen)
        }
        first?.let { badge(canvas,plane,cx,cy,it,true) }
        second?.let { badge(canvas,plane,cx,cy,it,false) }
        // Keep the ruler horizontal and use the true fractional zoom.
        val y = h - bottom - 3 * dp
        val meters = plane.barLength(94f * dp)
        if (meters != lastMeters) {
            lastMeters = meters
            label = format(meters)
        }
        val right = left + (meters / plane.metersPerPixel(plane.center)).toFloat()
        for (pass in 0..1) {
            pen.color = if (pass == 0) 0xf7ffffff.toInt() else 0xff12372e.toInt()
            pen.strokeWidth = dp * if (pass == 0) 4f else 1.8f
            pen.style = if (pass == 0) Paint.Style.STROKE else Paint.Style.FILL
            canvas.drawLine(left, y, right, y, pen)
            canvas.drawLine(left, y, left, y-4*dp, pen)
            canvas.drawLine(right, y, right, y-4*dp, pen)
            canvas.drawText(label, left+3*dp, y-4*dp, pen)
        }
    }

    private val path = Path()
    private var source: List<Geo>? = null
    private var origin: MapPlane? = null
    private var added = -1
    private var endX = 0f
    private var endY = 0f

    // Extend only by newly crossed vertices. Panning translates this local path.
    private fun trace(canvas: Canvas, plane: MapPlane, trail: List<Geo>, point: RouteSample,
                      cx: Float, cy: Float, x: Float, y: Float) {
        val last = point.index.toInt().coerceAtMost(trail.lastIndex)
        val old = origin
        if (source !== trail || added > last || old == null ||
            old.zoom != plane.zoom || old.angle != plane.angle) {
            origin = plane
            source = trail
            added = -1
            path.rewind()
        }
        val local = origin ?: return
        while (added < last) {
            val p = trail[++added]
            endX = local.px(p).toFloat()
            endY = local.py(p).toFloat()
            if (added == 0 || p.start) path.moveTo(endX, endY) else path.lineTo(endX, endY)
        }
        val dx = cx + plane.px(local.center).toFloat()
        val dy = cy + plane.py(local.center).toFloat()
        canvas.withTranslation(dx, dy) {
            pen.style = Paint.Style.STROKE
            for (pass in 0..1) {
                pen.color = if (pass == 0) -1 else 0xff00875e.toInt()
                pen.strokeWidth = dp * if (pass == 0) 5.3f else 3.7f
                canvas.drawPath(path, pen)
                if (point.index > last && trail.getOrNull(last + 1)?.start == false)
                    canvas.drawLine(endX, endY, x-dx, y-dy, pen)
            }
        }
    }
}
