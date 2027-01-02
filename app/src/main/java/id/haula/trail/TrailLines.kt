package id.haula.trail

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Tile
import org.mapsforge.map.datastore.MapReadResult
import org.mapsforge.map.datastore.Way
import kotlin.math.*

/**
 * Reuse ways that Mapsforge already read for a tile. No second map file,
 * extra tile jobs or redraw callbacks. Only the stroke style changes.
 * The archive retains the complete geometry irrespective of this layer.
 */
internal class TrailLines(private val dp: Float) {
    private class Lines {
        val stream = Path()
        val foot = Path()
        val track = Path()
        val stairs = Path()
        val bridges = Path()
        val details = ArrayList<DetailEdge>()
        var segments = 0
    }
    private val recent = LinkedHashMap<Tile, Lines>(64, .75f, true)
    private var total = 0
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val screenPaint=Paint(paint)
    fun screen(canvas:Canvas,p:MapPlane,w:Int,h:Int,dark:Boolean,crisp:Boolean) {
        val z=p.level
        val scale=(1 shl z).toDouble()*p.tile
        val factor=(p.scale/scale).toFloat()
        val spanX=(kotlin.math.abs(w*p.cosA)+kotlin.math.abs(h*p.sinA))/factor
        val spanY=(kotlin.math.abs(w*p.sinA)+kotlin.math.abs(h*p.cosA))/factor
        val before=canvas.save()
        try {
            canvas.translate(w*.5f,h*.5f)
            canvas.rotate(p.angle.toFloat())
            canvas.scale(factor,factor)
            canvas.translate(-spanX.toFloat()*.5f,-spanY.toFloat()*.5f)
            val origin=Point(p.x*scale-spanX*.5,p.y*scale-spanY*.5)
            val weight=lineWeight(p.metersPerPixel(p.center)*dp,p.zoom,dp)
            draw(canvas,z,p.tile,origin,dark,p.zoom-z,crisp,screenPaint,spanX,spanY,weight,factor)
        } finally { canvas.restoreToCount(before) }
    }

    private val treads = DashPathEffect(floatArrayOf(1.35f*dp, 3.5f*dp), 0f)
    private val dashes = DashPathEffect(floatArrayOf(dp*4,dp*3), 0f)

    // A zoom gesture changes the scale continuously. Reuse the same
    // effects for all tiles of one scale instead of allocating per stroke.
    private val dashCache=ThreadLocal.withInitial { arrayOfNulls<Pattern>(3) }
    private class Pattern(val unit:Float) {
        val dashes=DashPathEffect(floatArrayOf(unit*4,unit*3),0f)
        val treads=DashPathEffect(floatArrayOf(unit*1.35f,unit*3.5f),0f)
    }
    private fun style(dp:Float):Pattern {
        val patterns=dashCache.get()!!
        for(p in patterns) if(p?.unit==dp) return p
        patterns[2]=patterns[1]
        patterns[1]=patterns[0]
        return Pattern(dp).also {patterns[0]=it}
    }
    private fun screenDashes(dp:Float)=style(dp).dashes
    private fun screenTreads(dp:Float)=style(dp).treads

    private fun detail(way: Way): TrailDetail? {
        var access: String? = null
        var highway: String? = null
        var bridge = false
        for (tag in way.tags) when (tag.key) {
            "highway" -> highway = tag.value
            "bridge" -> bridge = tag.value == "yes"
            "access", "foot" -> if (tag.value == "no" || tag.value == "private" ||
                (access == null && tag.value == "destination")) access = tag.value
            "area" -> if (tag.value == "yes") return null
        }
        return trailDetail(highway, bridge, access)
    }

    // A clipped hit test in the same pixel coordinates as the tile drawing.
    // Search adjacent tiles too when the tap falls on a seam.
    fun nearest(at: Geo, plane: MapPlane): TrailDetail? {
        val z = plane.level
        if (z < 16) return null
        val size = plane.tile
        val x = tileX(at.lon, z) * size
        val y = tileY(at.lat, z) * size
        val radius = dp * 16 * (1 shl z) * size.toDouble() / plane.scale
        var best = radius
        var answer: TrailDetail? = null
        val last = (1 shl z) - 1
        for (i in max(0, floor((x-radius)/size).toInt())..min(last, floor((x+radius)/size).toInt())) {
            for (j in max(0, floor((y-radius)/size).toInt())..min(last, floor((y+radius)/size).toInt())) {
                val tile = Tile(i, j, z.toByte(), size)
                val data = synchronized(recent) { recent[tile] } ?: continue
                for (edge in data.details) {
                    val d = edge.distanceTo(x-i*size, y-j*size)
                    if (d < best) { best = d; answer = edge.kind }
                }
            }
        }
        return answer
    }

    private fun path(way: Way, z: Int, lines: Lines): Path? {
        var result: Path? = null
        for (tag in way.tags) {
            when (tag.key) {
                "highway" -> when (tag.value) {
                    "path","steps","bridleway" -> result = lines.foot
                    "footway" -> if (z >= 15) result = lines.foot
                    "track" -> if (z >= 14) result = lines.track
                }
                "waterway" -> if (tag.value == "stream") result = lines.stream
                "access","foot" -> if (tag.value == "private" || tag.value == "no") return null
                "area" -> if (tag.value == "yes") return null
            }
        }
        return result
    }

    // Called on Mapsforge workers. Publish finished paths as a single unit.
    fun collect(tile: Tile, data: MapReadResult) {
        val zoom = tile.zoomLevel.toInt()
        if (zoom < 13) return
        val lines = Lines()
        val size = tile.tileSize
        val min = -5f * dp
        val max = size + 5f * dp
        for (way in data.ways) {
            val line = path(way, zoom, lines)
            val detail = if (zoom >= 16) detail(way) else null
            if (line == null && detail == null) continue
            for (part in way.latLongs) {
                var connected = false
                var u = 0f
                var v = 0f
                for (i in part.indices) {
                    val p = part[i]
                    val x = ((tileX(p.longitude,zoom) - tile.tileX)*size).toFloat()
                    val y = ((tileY(p.latitude,zoom) - tile.tileY)*size).toFloat()
                    if (i == 0 || (x < min && u < min) || (y < min && v < min) ||
                        (x > max && u > max) || (y > max && v > max)) connected = false
                    else {
                        if (!connected) line?.moveTo(u,v)
                        line?.lineTo(x,y)
                        if (detail != null) {
                            lines.details.add(DetailEdge(detail, u, v, x, y))
                            val overlay = when (detail) {
                                TrailDetail.Stairs -> lines.stairs
                                TrailDetail.Bridge -> lines.bridges
                                else -> null
                            }
                            if (overlay != null) {
                                if (!connected) overlay.moveTo(u,v)
                                overlay.lineTo(x,y)
                            }
                        }
                        connected = true
                        lines.segments++
                    }
                    u = x
                    v = y
                }
            }
        }
        synchronized(recent) {
            total -= recent.remove(tile)?.segments ?: 0
            recent[tile] = lines
            total += lines.segments
            while (recent.size > 96 || total > 180_000) {
                total -= recent.remove(recent.keys.first())!!.segments
            }
        }
    }

    fun draw(canvas: Canvas, z: Int, size: Int, origin: Point, dark: Boolean, fraction:Double=0.0, crisp:Boolean=true,
        paint:Paint=this.paint,spanX:Double=canvas.width.toDouble(),spanY:Double=canvas.height.toDouble(),
        multiplier:Float=1f, factor:Float=1f) {
        if (z < 13) return
        val n = 1 shl z
        val firstX = floor(origin.x/size).toInt().coerceAtLeast(0)
        val firstY = floor(origin.y/size).toInt().coerceAtLeast(0)
        val lastX = floor((origin.x+spanX)/size).toInt().coerceAtMost(n-1)
        val lastY = floor((origin.y+spanY)/size).toInt().coerceAtMost(n-1)
        paint.isAntiAlias=true
        paint.isDither=crisp && (factor!=1f || dark)
        val weight = multiplier*((if (crisp) 1f else .94f) *
            (.94f + (z+fraction-12).toFloat().coerceIn(0f,7f)*.036f))
        fun stroke(path: Path, color: Int, width: Float, dp:Float,dashed: Boolean = false) {
            if (path.isEmpty) return
            paint.color = if (dark) 0xe40b2023.toInt() else 0xe6fffff3.toInt()
            val fringe=if(crisp && (fraction>.05 || dark)) 1.83f else 1.5f
            paint.strokeWidth = maxOf(dp/this.dp,(width*weight+fringe) * dp)
            canvas.drawPath(path,paint)
            paint.color = color
            paint.strokeWidth = width * weight * dp
            if (dashed) paint.pathEffect = if(dp==this.dp) dashes else screenDashes(dp)
            canvas.drawPath(path,paint)
            paint.pathEffect = null
        }
        for (x in firstX..lastX) for (y in firstY..lastY) {
            val tile = Tile(x,y,z.toByte(),size)
            // Use vector geometry from the previous scale only while the
            // target is unknown. Even a native *empty* tile supersedes it.
            var parent=0
            val lines = synchronized(recent) {
                var cached=recent[tile]
                while(cached==null && parent<2 && z-parent>13) {
                    parent++
                    cached=recent[Tile(x shr parent,y shr parent,(z-parent).toByte(),size)]
                }
                cached
            } ?: continue
            if (lines.segments == 0) continue
            val before = canvas.save()
            try {
                canvas.translate((x*size - origin.x).toFloat(),(y*size - origin.y).toFloat())
                if(!canvas.clipRect(0,0,size,size)) continue
                val multiple=1 shl parent
                val dp=this.dp/(factor*multiple)
                if(parent>0) {
                    canvas.translate((-(x%multiple)*size).toFloat(),(-(y%multiple)*size).toFloat())
                    canvas.scale(multiple.toFloat(),multiple.toFloat())
                }
                stroke(lines.stream, if (dark) 0xff6cddff.toInt() else 0xff1784b1.toInt(), 1.35f,dp)
                stroke(lines.track, if (dark) 0xffeecb91.toInt() else 0xff704521.toInt(), 1.65f,dp,true)
                stroke(lines.foot, if (dark) 0xffffbb83.toInt() else 0xff8b321f.toInt(), 1.7f+.4f*(z+fraction-14).toFloat().coerceIn(0f,1f),dp)
                if (!lines.bridges.isEmpty || !lines.stairs.isEmpty) {
                    paint.strokeCap = Paint.Cap.BUTT
                    if (!lines.bridges.isEmpty) {
                        stroke(lines.bridges, if (dark) 0xffaee5ef.toInt() else 0xff25495f.toInt(), 6.2f,dp)
                        paint.color = if (dark) 0xff1c3546.toInt() else 0xfffff6d9.toInt()
                        paint.strokeWidth = 3.3f*dp
                        canvas.drawPath(lines.bridges, paint)
                    }
                    if (!lines.stairs.isEmpty) {
                        paint.color = if (dark) 0xffffd899.toInt() else 0xff712e16.toInt()
                        paint.strokeWidth = dp*6
                        paint.pathEffect = if(dp==this.dp) treads else screenTreads(dp)
                        canvas.drawPath(lines.stairs, paint)
                        paint.pathEffect = null
                    }
                    paint.strokeCap = Paint.Cap.ROUND
                }
            } finally { canvas.restoreToCount(before) }
        }
    }
}
