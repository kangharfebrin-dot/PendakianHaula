package id.haula.trail

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import androidx.core.graphics.withSave
import kotlin.math.*

/** Physical dimensions of the selected code cell, independent of rotation
 * and GPS accuracy. Use the south and west geodesic edges, not its screen box. */
internal fun codeBoxSize(points: List<Geo>): String {
    if (points.size != 4 || points.any { !it.valid() }) return ""
    val width = distance(points[0],points[1])
    val height = distance(points[0],points[3])
    if (width <= 0 || height <= 0) return ""
    val unit = if (min(width, height) < 0.1) 100 else 1
    return String.format(java.util.Locale.forLanguageTag("id-ID"),
        "Sel ≈ %.1f × %.1f %s", width*unit, height*unit, if (unit==1) "m" else "cm")
}

/** Ray intersection in screen space, after both fractional scale and rotation. */
internal fun edgeFraction(dx:Float, dy:Float, halfW:Float, halfH:Float):Float {
    if (!dx.isFinite() || !dy.isFinite() || halfW<=0f || halfH<=0f) return 1f
    return 1f / maxOf(1f,abs(dx)/halfW,abs(dy)/halfH)
}

internal fun edgeForControls(dx:Float,dy:Float,cx:Float,cy:Float,dp:Float,immersive:Boolean):Float {
    // Keep enough room for a 60 dp glove target and the arrow's 13 dp halo.
    // The short landscape toolbar extends inward on both sides.
    val wide=cy*2/dp < if(immersive)366f else 510f
    val marginX=min(cx*.64f,if(wide) 176*dp else 89*dp)
    val marginY=min(cy*.56f,if(immersive) 40*dp else 122*dp)
    return edgeFraction(dx,dy,cx-marginX,cy-marginY)
}

/** Display-rate drawing only. Never rebuild the tile layer for a moving playback dot. */
internal class MapForeground(private val dp: Float) {
    var left = 12 * dp
    var bottom = 32 * dp
    var first: Geo? = null
    var second: Geo? = null
    var sample: RouteSample? = null
    var heading: Double? = null
    var bearing: Float? = null
    var weakBearing = false
    var animating = false
        private set
    private var target: Geo? = null
    private var fixFrom: Geo? = null
    private var began = 0L

    // Animate only nearby fixes and only here. The recorder and map data keep raw fixes.
    private fun displayed(p: Geo, stale: Boolean): Geo {
        val now = android.os.SystemClock.uptimeMillis()
        if (target != p || stale) {
            fixFrom = target?.takeIf { !stale && distance(it,p) in .2..45.0 && p.time-it.time in 1L..8000L }
            began = now
            target = p
        }
        val a = fixFrom ?: return p
        val f = ((now-began)/320.0).coerceIn(0.0,1.0)
        if (f == 1.0) { fixFrom=null; return p }
        animating = true
        val u = f*f*(3-2*f)
        return Geo(a.lat+(p.lat-a.lat)*u,a.lon+(p.lon-a.lon)*u)
    }
    private val area = Path()
    private val cellBounds = android.graphics.RectF()
    private var lastCell: List<Geo> = emptyList()
    private var cellCaption = ""
    private var captionWidth = 0f
    private val road = Path()
    private val routePen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style=Paint.Style.STROKE
        strokeCap=Paint.Cap.ROUND
        strokeJoin=Paint.Join.ROUND
    }
    private val dash = android.graphics.DashPathEffect(floatArrayOf(dp*8,dp*4),0f)
    private var lastTrack:ProjectedTrack?=null
    private var lastPlane:MapPlane?=null
    private var spanW=0
    private var spanH=0

    fun route(c:Canvas,p:MapPlane,t:ProjectedTrack,w:Int,h:Int,s:Scene) {
        if (lastTrack!==t || lastPlane!=p || spanW!=w || spanH!=h) {
            road.rewind()
            val side = ceil(hypot(w.toDouble(),h.toDouble())+40*dp).toInt()
            val cx=w*.5; val cy=h*.5
            var end = -1
            t.visible(p.scale,p.x*p.scale-side*.5,p.y*p.scale-side*.5,side,side) { first,last ->
                for(i in first until last) {
                    val u=(t.x[i]-p.x)*p.scale
                    val v=(t.y[i]-p.y)*p.scale
                    val x=(cx+u*p.cosA-v*p.sinA).toFloat()
                    val y=(cy+u*p.sinA+v*p.cosA).toFloat()
                    if (i==0 || t.source[i].start) {
                        end=-1
                        if(i==t.source.lastIndex || t.source[i+1].start) {
                            road.moveTo(x,y); road.lineTo(x+.05f,y)
                        }
                        continue
                    }
                    val a=(t.x[i-1]-p.x)*p.scale
                    val b=(t.y[i-1]-p.y)*p.scale
                    val xx=(cx+a*p.cosA-b*p.sinA).toFloat()
                    val yy=(cy+a*p.sinA+b*p.cosA).toFloat()
                    if (max(xx,x)<-12*dp || min(xx,x)>w+12*dp || max(yy,y)<-12*dp || min(yy,y)>h+12*dp) continue
                    if (end!=i-1) road.moveTo(xx,yy)
                    road.lineTo(x,y)
                    end=i
                }
            }
            spanW=w; spanH=h; lastPlane=p; lastTrack=t
        }
        val contrast=s.dark || s.satellite
        val crisp=s.profile.field.graphics.crisp
        val width=(if(crisp) 3.85f else 3.35f)*lineWeight(p.metersPerPixel(p.center)*dp,p.zoom,dp)*dp
        routePen.isDither=crisp && (p.angle!=0.0 || p.zoom!=p.level.toDouble())
        routePen.color=if(contrast) 0xf5061b24.toInt() else 0xf9ffffff.toInt()
        routePen.strokeWidth=width+2*dp
        c.drawPath(road,routePen)
        routePen.strokeWidth=width
        routePen.color=if (contrast) 0xffffb767.toInt() else 0xffdc500c.toInt()
        routePen.pathEffect=dash
        c.drawPath(road,routePen)
        routePen.pathEffect=null
    }
    private val pointer = Path().apply {
        moveTo(-6.5f*dp,-5f*dp)
        lineTo(0f,-17f*dp)
        lineTo(6.5f*dp,-5f*dp)
        close()
    }
    private val ringDash = android.graphics.DashPathEffect(floatArrayOf(5*dp,4*dp),0f)
    var hint:StepHint?=null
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

    // Interpolate only this on-screen dot. Its centre and accuracy circle
    // share the current rotation and fractional zoom.
    private fun position(canvas: Canvas, plane: MapPlane, cx: Float, cy: Float, s: Scene) {
        animating = false
        val raw = s.position?.takeIf { it.valid() } ?: run { target=null; origin=null; return }
        val p = displayed(s.visual ?: raw,s.lastKnown)
        val dx = plane.px(p).toFloat()
        val dy = plane.py(p).toFloat()
        val x = cx + dx
        val y = cy + dy
        val color = when {
            s.lastKnown || s.suspect -> 0xffb76606.toInt()
            s.off -> 0xffcf292c.toInt()
            else -> 0xff166be2.toInt()
        }
        pen.style = Paint.Style.FILL
        val edge = if (abs(dx)>cx || abs(dy)>cy)
            edgeForControls(dx,dy,cx,cy,dp,s.immersive)
            else 1f
        if (edge < 1f) {
            canvas.withSave {
                canvas.translate(cx + dx*edge, cy + dy*edge)
                canvas.rotate(atan2(dy,dx)*180f/PI.toFloat()+90f)
                pen.color = -1
                canvas.drawCircle(0f,0f,13*dp,pen)
                pen.color = color
                canvas.drawCircle(0f,0f,11*dp,pen)
                canvas.translate(0f,10*dp)
                pen.color = -1
                canvas.drawPath(pointer,pen)
            }
            return
        }
        val px=cx+plane.px(raw).toFloat()
        val py=cy+plane.py(raw).toFloat()
        s.accuracy?.takeIf { it.isFinite() && it > 0 }?.let { acc ->
            val radius = (acc / plane.metersPerPixel(raw)).toFloat().coerceIn(0f, 6000f)
            pen.color = (color and 0xffffff) or 0x26000000
            canvas.drawCircle(px, py, radius, pen)
            pen.color = (color and 0xffffff) or 0x66000000
            pen.strokeWidth = dp
            pen.style = Paint.Style.STROKE
            canvas.drawCircle(px, py, radius, pen)
            pen.style = Paint.Style.FILL
            if(hypot(px-x,py-y)>11*dp) {
                pen.color=-1
                canvas.drawCircle(px,py,4*dp,pen)
                pen.color=color
                canvas.drawCircle(px,py,2.6f*dp,pen)
            }
        }
        if(s.lastKnown && s.stepSketch) hint?.let { sketch ->
            val ex=cx+plane.px(sketch.at).toFloat()
            val ey=cy+plane.py(sketch.at).toFloat()
            pen.strokeWidth=2*dp
            pen.pathEffect=ringDash
            pen.color=0xff8338bd.toInt()
            pen.style=Paint.Style.STROKE
            canvas.drawLine(cx+plane.px(sketch.anchor).toFloat(),cy+plane.py(sketch.anchor).toFloat(),ex,ey,pen)
            canvas.drawCircle(ex,ey,(sketch.error/plane.metersPerPixel(raw)).toFloat().coerceIn(7*dp,6000f),pen)
            pen.pathEffect=null
            canvas.drawCircle(ex,ey,5*dp,pen)
            pen.style=Paint.Style.FILL
        }
        if (!s.lastKnown) bearing?.let { direction ->
            canvas.withSave {
                canvas.translate(x,y)
                canvas.rotate(direction + plane.angle.toFloat())
                canvas.scale(1.45f,1.45f)
                pen.color=-1
                pen.style=Paint.Style.STROKE
                pen.strokeWidth=2.4f*dp
                canvas.drawPath(pointer,pen)
                pen.style=Paint.Style.FILL
                pen.color=if (weakBearing) 0xffb45a05.toInt() else color
                canvas.drawPath(pointer,pen)
            }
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
            if (scene.codeBox.size == 4 && scene.zones.isEmpty() && plane.level >= 17) {
                @Suppress("DEPRECATION")
                area.computeBounds(cellBounds, true)
                if (lastCell != scene.codeBox) {
                    lastCell = scene.codeBox
                    cellCaption = codeBoxSize(lastCell)
                    captionWidth = pen.measureText(cellCaption)
                }
                val x = cellBounds.centerX()
                val y = cellBounds.top - 20 * dp
                val half = captionWidth * .5f
                if (cellCaption.isNotEmpty() && x > half + 10*dp && x < w-half-10*dp &&
                    y > 84*dp && cellBounds.bottom < h-68*dp) {
                    pen.style = Paint.Style.FILL
                    pen.color = 0xf312436f.toInt()
                    canvas.drawRoundRect(x-half-9*dp,y-11*dp,x+half+9*dp,y+11*dp,9*dp,9*dp,pen)
                    pen.color = -1
                    canvas.drawText(cellCaption,x-half,y+3.5f*dp,pen)
                }
            }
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
                trace(canvas, plane, trail, point, cx, cy)
            }
            val color = if (replay == null) 0xffad2952.toInt() else 0xff6437b8.toInt()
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

    private val blocks=ArrayList<Path>()
    private val tail=Path()
    private var source:List<Geo>?=null
    private var origin:MapPlane?=null
    private var added=-1
    private var tailStart=-1

    /** The immutable prefix is reusable across zoom, rotation and reverse
     * playback. Only the partial final block changes. Vertices at segment
     * boundaries always start new subpaths, even at a block boundary. */
    private fun trace(canvas:Canvas,plane:MapPlane,trail:List<Geo>,point:RouteSample,cx:Float,cy:Float) {
        if(trail.isEmpty()) return
        val last=point.index.toInt().coerceIn(trail.indices)
        val old=origin
        if(source!==trail || old==null || abs(plane.zoom-old.zoom)>3.0 ||
            abs(plane.px(old.center))+abs(plane.py(old.center))>350000.0) {
            origin=plane.copy(angle=0.0)
            source=trail
            blocks.clear()
            tailStart=-1
        }
        val local=origin ?: return
        val block=384
        val n=last/block
        fun Path.append(i:Int,start:Boolean) {
            val vertex=trail[i]
            val x=local.px(vertex).toFloat()
            val y=local.py(vertex).toFloat()
            if(start || vertex.start) moveTo(x,y) else lineTo(x,y)
        }
        while(blocks.size<n) {
            val begin=blocks.size*block
            blocks+=Path().apply {
                for(i in begin..begin+block) append(i,i==begin)
            }
        }
        if(tailStart!=n*block || added>last) {
            tailStart=n*block
            added=tailStart-1
            tail.rewind()
        }
        while(added<last) {
            added++
            tail.append(added,added==tailStart)
        }
        val dx=cx+plane.px(local.center).toFloat()
        val dy=cy+plane.py(local.center).toFloat()
        val ratio=(plane.scale/local.scale).toFloat()
        val partial=point.index>last && trail.getOrNull(last+1)?.start==false
        canvas.withSave {
            translate(dx,dy)
            rotate(plane.angle.toFloat())
            scale(ratio,ratio)
            pen.style=Paint.Style.STROKE
            for(pass in 0..1) {
                pen.color=if(pass==0) -1 else 0xff00875e.toInt()
                pen.strokeWidth=dp*(if(pass==0) 5.3f else 3.7f)/ratio
                for(i in 0 until n) drawPath(blocks[i],pen)
                drawPath(tail,pen)
                if(partial) drawLine(local.px(trail[last]).toFloat(),local.py(trail[last]).toFloat(),
                    local.px(point.at).toFloat(),local.py(point.at).toFloat(),pen)
            }
        }
    }
}
