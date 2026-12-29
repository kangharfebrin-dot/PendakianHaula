package id.haula.trail

import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.graphics.createBitmap
import kotlin.math.*

/** Georeferenced relief in metres east, south and up. Keep one immutable height
 * field for rotation, zoom, shading, draping and contours. No network requests. */
class TerrainScene(
    private val terrain: Terrain,
    val center: Geo,
    val radius: Double,
    points: List<Geo>,
    private val surroundings: Boolean = false,
    check: () -> Unit = {},
) {
    val detailed = terrain.has(12, tileX(center.lon,12).toInt(), tileY(center.lat,12).toInt())
    internal val n = 4 * ceil(2 * radius / (if (detailed) 34.0 else 100.0) / 4).toInt().coerceIn(26,80)
    // Keep the original density inside the focus square. Progressively space
    // samples farther apart out to the horizon, all from the same elevation archive.
    private val rim = if (surroundings) 56 else 0
    private val last = n + 2*rim
    private val row = last+1
    private val count = row * row
    private val samples = FloatArray(count)
    private val light = IntArray(count)
    private val natural = if (surroundings) IntArray(count) else light
    private val scale = 1.0 / (EARTH * RAD)
    private val longitude = scale / cos(center.lat * RAD)
    private val cell = 2 * radius / n
    private val offset = FloatArray(row) {
        val i = it-rim
        val beyond = max(-i,i-n).coerceAtLeast(0)
        val t = if (rim == 0) 0.0 else beyond.toDouble()/rim
        val extra = min(radius*6,100_000.0)*t*t
        (i*cell - radius + if (i < 0) -extra else extra).toFloat()
    }
    private val route: List<FloatArray>
    val low: Float
    val high: Float
    private val incline = IntArray(count)
    val colorCeiling get() = max(1600f,high)

    init {
        var lo = Float.POSITIVE_INFINITY
        var hi = Float.NEGATIVE_INFINITY
        var valid = 0
        // Traverse short strips so a wide route does not thrash the DEM page cache.
        for (left in 0..last step 32) for (y in 0..last) {
            if (y%16 == 0) check()
            for (x in left..min(left+31,last)) {
                val p = Geo(center.lat - offset[y]*scale, center.lon + offset[x]*longitude)
                val inner = x in rim..rim+n && y in rim..rim+n
                val far = !inner && max(abs(offset[x]),abs(offset[y])) > max(6500.0, radius*1.6)
                val z = terrain.surfaceHeight(p, distant = far)?.toFloat() ?: Float.NaN
                samples[y*row+x] = z
                if (inner && z.isFinite()) {
                    valid++
                    lo = min(lo,z)
                    hi = max(hi,z)
                }
            }
        }
        require(valid > (n+1)*(n+1)/2) { "Area ini di luar cakupan data medan." }
        low = lo
        high = hi
        for (i in samples.indices) {
            if (i%4096 == 0) check()
            val z = samples[i]
            if (!z.isFinite()) continue
            val x = i%row
            val y = i/row
            fun slope(step: Int, j: Int): Float {
                val a = if (j > 0) samples[i-step] else Float.NaN
                val b = if (j < last) samples[i+step] else Float.NaN
                return when {
                    a.isFinite() && b.isFinite() -> (b-a)/(offset[j+1]-offset[j-1])
                    a.isFinite() -> (z-a)/(offset[j]-offset[j-1])
                    b.isFinite() -> (b-z)/(offset[j+1]-offset[j])
                    else -> 0f
                }
            }
            val east = slope(1,x)
            val south = slope(row,y)
            val length = sqrt(1+east*east+south*south)
            val sun = (.64f + east*.72f + south*.58f) / length
            // A weaker secondary source retains detail on the shaded side of a ridge.
            val sky = (.52f - east*.42f + south*.16f) / length
            val shade = (.42f + .72f*sun + .22f*sky).coerceIn(.53f,1.17f)
            light[i] = if (z <= 0) 0xff368699.toInt()
                else color(heightTones, z / colorCeiling * heightTones.lastIndex, shade)
            if (surroundings) natural[i] = if (z <= 0) light[i] else
                color(landscapeTones,z / colorCeiling * landscapeTones.lastIndex,shade)
            val degrees = atan(sqrt(east*east+south*south)) / RAD.toFloat()
            incline[i] = color(slopeTones,degrees/10f,.54f + .46f*shade)
        }
        route = surface(points)
    }

    private fun color(tones: IntArray, level: Float, shade: Float): Int {
        val h = level.coerceIn(0f,tones.lastIndex-.001f)
        val a = tones[h.toInt()]
        val b = tones[h.toInt()+1]
        val r = h - h.toInt()
        fun mix(u: Int, v: Int) = ((u + r*(v-u)) * shade).toInt().coerceIn(0,255)
        return Color.rgb(mix(Color.red(a),Color.red(b)), mix(Color.green(a),Color.green(b)),
            mix(Color.blue(a),Color.blue(b)))
    }

    // Use the actual two triangles of each cell, not GPX altitudes or a line
    // drawn through the mountains. An absent cell is a break, never zero height.
    private fun heightAt(x: Double, y: Double): Float {
        fun coordinate(d: Double): Double {
            if (abs(d) <= radius) return (d+radius)/cell + rim
            val hit = offset.binarySearch(d.toFloat())
            if (hit >= 0) return hit.toDouble()
            val left = (-hit-2).coerceIn(0,last-1)
            return left + ((d-offset[left])/(offset[left+1]-offset[left])).coerceIn(0.0,1.0)
        }
        val u = coordinate(x)
        val v = coordinate(y)
        val ix = min(last-1,u.toInt())
        val iy = min(last-1,v.toInt())
        val i = iy*row+ix
        val fx = (u-ix).toFloat()
        val fy = (v-iy).toFloat()
        val a = samples[i]
        val c = samples[i+row+1]
        return if (fx >= fy) a*(1-fx) + samples[i+1]*(fx-fy) + c*fy
            else a*(1-fy) + samples[i+row]*(fy-fx) + c*fx
    }

    internal fun surface(points: List<Geo>, context: Boolean = false, limit: Int = Int.MAX_VALUE): List<FloatArray> {
        val coords = ArrayList<FloatArray>()
        val edge = if (context) min(radius*1.65,offset.last().toDouble()) else radius
        var fresh = true
        var prevX = 0.0
        var prevY = 0.0
        var havePrev = false
        var extra = 160_000
        fun put(x: Double, y: Double) {
            val z = heightAt(x,y)
            if (z.isFinite()) {
                coords.add(floatArrayOf(x.toFloat(),y.toFloat(),z,if (fresh) 1f else 0f))
                fresh = false
            } else fresh = true
        }
        for (p in points) {
            if (coords.size >= limit) break
            val x = (p.lon - center.lon) / longitude
            val y = (center.lat - p.lat) / scale
            val inside = abs(x) <= edge && abs(y) <= edge
            if (!havePrev || p.start) {
                fresh = true
                if (inside) put(x,y)
            } else {
                // Clip sparse GPX segments against the actual focus square. A
                // segment can cross it even if neither endpoint is inside.
                val dx = x-prevX
                val dy = y-prevY
                var from = 0.0
                var to = 1.0
                fun axis(a: Double, b: Double) {
                    if (b == 0.0) {
                        if (abs(a)>edge) to = -1.0
                    } else {
                        val u = (-edge-a)/b
                        val v = (edge-a)/b
                        from = max(from,min(u,v))
                        to = min(to,max(u,v))
                    }
                }
                if (fresh || !inside) { axis(prevX,dx); axis(prevY,dy) }
                if (from <= to) {
                    if (from > 0.0) { fresh = true; put(prevX+dx*from,prevY+dy*from) }
                    val steps = ceil(hypot(dx,dy)*(to-from)*2/cell).toInt().coerceIn(1,min(256,extra+1))
                    extra -= steps-1
                    for (j in 1..steps) {
                        if (coords.size >= limit) break
                        val t = from + (to-from)*j/steps
                        put(prevX+t*dx,prevY+t*dy)
                    }
                }
                if (!inside) fresh = true
            }
            prevX = x
            prevY = y
            havePrev = true
        }
        return coords
    }

    // The current frame's scratch buffers stay inside the scene. Only the output
    // bitmap escapes, so an in-flight draw never mutates an image on screen.
    private var rgb = IntArray(0)
    private var depth = FloatArray(0)
    private val px = FloatArray(count+2)
    private val py = FloatArray(count+2)
    private val pz = FloatArray(count+2)
    private val rec = FloatArray(count+2)
    private val clip = IntArray(count)
    private var previous: List<Geo>? = null
    private var recordedPath: List<FloatArray> = emptyList()

    fun render(angle: Float, tilt: Float, stretch: Float, zoom: Float,
               recorded: List<Geo> = emptyList(), fix: Geo? = null): Bitmap =
        render(TerrainPose(angle,tilt,zoom), stretch, TerrainRaster(800,760), recorded, fix, false)

    @Synchronized
    internal fun render(
        pose: TerrainPose, stretch: Float, raster: TerrainRaster,
        recorded: List<Geo> = emptyList(), fix: Geo? = null, contours: Boolean = true,
        slopeMap: Boolean = false, landscape: Boolean = false, details: TerrainDetails? = null,
        uiScale: Float = 0f,
        check: () -> Unit = {},
    ): Bitmap {
        check()
        val wide = landscape && surroundings
        val colors = if (slopeMap) incline else if (wide) natural else light
        val w = raster.width
        val h = raster.height
        val size = w*h
        if (size > rgb.size) {
            rgb = IntArray(size)
            depth = FloatArray(size)
        } else rgb.fill(0,0,size)
        depth.fill(Float.NEGATIVE_INFINITY,0,size)
        val co = cos(pose.angle*RAD).toFloat()
        val si = sin(pose.angle*RAD).toFloat()
        val ax = sin(pose.tilt*RAD).toFloat()
        val az = cos(pose.tilt*RAD).toFloat()
        val span = min(w,h).toFloat()
        val mult = (span*(if (wide) .408 else .344)/radius*pose.zoom).toFloat()
        val inverseDistance = if (wide) (1.0/(2.62*radius)).toFloat() else 0f
        val mid = (high+low)*.5f
        val cx = w*.5f + span*pose.x
        val cy = h*.5f + span*pose.y
        val width = max(.65f,span/800f)
        val interval = if (contours) contourInterval(radius,pose.zoom,detailed) else 0
        fun project(i: Int, x: Float, y: Float, z: Float) {
            val horizontal = x*co-y*si
            val front = x*si+y*co
            val elev = (z-mid)*stretch
            val toward = front*az+elev*ax
            val d = 1f - toward*inverseDistance
            // A near plane keeps points behind the viewer from mirroring into view.
            val f = if (d > .065f) 1f/d else 0f
            rec[i] = f
            px[i] = cx + horizontal*mult*f
            py[i] = cy + (front*ax-elev*az)*mult*f
            pz[i] = toward*mult*f
        }
        fun tri(a: Int, b: Int, c: Int, wall: Int = 0) {
            if (wide && (rec[a] == 0f || rec[b] == 0f || rec[c] == 0f)) return
            val x0 = min(px[a],min(px[b],px[c])).toInt().coerceAtLeast(0)
            val x1 = max(px[a],max(px[b],px[c])).toInt().coerceAtMost(w-1)
            val y0 = min(py[a],min(py[b],py[c])).toInt().coerceAtLeast(0)
            val y1 = max(py[a],max(py[b],py[c])).toInt().coerceAtMost(h-1)
            if (x0 > x1 || y0 > y1) return
            val dx1 = px[b] - px[a]
            val dx2 = px[c]-px[a]
            val dy1 = py[b]-py[a]
            val dy2 = py[c]-py[a]
            val det = dx1*dy2-dx2*dy1
            if (abs(det) < .00001f) return
            val ux = dy2/det
            val uy = -dx2/det
            val vx = -dy1/det
            val vy = dx1/det
            val dz1 = pz[b]-pz[a]
            val dz2 = pz[c]-pz[a]
            val wa = rec[a]
            val wb = rec[b]
            val wc = rec[c]
            val haze = if (wide && !slopeMap) ((.91f - (wa + wb + wc) / 3f) * .87f).coerceIn(0f,.62f) else 0f
            val ca = if (wall != 0) wall else colors[a]
            val cb = if (wall != 0) wall else colors[b]
            val cc = if (wall != 0) wall else colors[c]
            val ra = ca shr 16 and 255
            val ga = ca shr 8 and 255
            val ba = ca and 255
            val r1 = (cb shr 16 and 255)-ra
            val g1 = (cb shr 8 and 255)-ga
            val b1 = (cb and 255)-ba
            val r2 = (cc shr 16 and 255)-ra
            val g2 = (cc shr 8 and 255)-ga
            val b2 = (cc and 255)-ba
            val ha = if (wall == 0) samples[a] else 0f
            val h1 = if (wall == 0) samples[b]-ha else 0f
            val h2 = if (wall == 0) samples[c]-ha else 0f
            // Height gradient in screen space gives the contour a stable
            // antialiased width, even when the slope faces away from us.
            val slope = if (interval == 0 || wall != 0) 0f
                else hypot(h1*ux+h2*vx,h1*uy+h2*vy)
            // Fade crowded bands instead of abruptly cutting a contour at a triangle edge.
            val lines = slope > .00001f && slope*width < interval*1.5f
            val spacing = if (lines) interval/(slope*width) else 0f
            val secondary = ((spacing-2f)*.42f).coerceIn(0f,1f)
            val primary = (spacing*2f-1.32f).coerceIn(0f,1f)
            for (y in y0..y1) {
                val yy = y-py[a]
                val u0 = yy*uy
                val v0 = yy*vy
                var pos = y*w+x0-1
                for (x in x0..x1) {
                    pos++
                    val xx = x-px[a]
                    val u = xx*ux + u0
                    val v = xx*vx + v0
                    if (u < -.0001f || v < -.0001f || u+v > 1.0001f) continue
                    val z = pz[a] + u*dz1 + v*dz2
                    if (z <= depth[pos]) continue
                    depth[pos] = z
                    if (wall != 0) { rgb[pos] = wall; continue }
                    var dim = 1f
                    if (lines) {
                        val elevation = if (wide && !raster.preview) ha + (h1*u*wb + h2*v*wc) /
                            ((1f-u-v)*wa + u*wb + v*wc) else ha + h1*u + h2*v
                        val band = (elevation/interval).roundToInt()
                        val major = band%5 == 0
                        if (elevation > 0 && (major || secondary > 0f)) {
                            val distance = abs(elevation - band*interval)/slope
                            val sizePx = if (major) .94f else .48f
                            val alpha = (.5f + sizePx*width - distance).coerceIn(0f,1f)
                            dim -= alpha * if (major) .49f*primary else .31f*secondary
                        }
                    }
                    dim *= 1f-haze
                    val r = ((ra + r1*u + r2*v)*dim + 193*haze).toInt()
                    val g = ((ga + g1*u + g2*v)*dim + 217*haze).toInt()
                    val blue = ((ba + b1*u + b2*v)*dim + 224*haze).toInt()
                    rgb[pos] = -0x1000000 or (r shl 16) or (g shl 8) or blue
                }
            }
        }
        val stride = when {
            !raster.preview || pose.zoom >= 4 -> 1
            wide && n >= 152 && pose.zoom < 2.1 -> 4
            n >= 220 && pose.zoom < 1.7 -> 4
            else -> 2
        }
        val start = if (wide) 0 else rim
        val end = last-start
        for (y in start..end step stride) {
            check()
            for (x in start..end step stride) {
                val index = y*row+x
                project(index,offset[x],offset[y],samples[index])
                // Reject whole cells only when all four corners lie outside
                // the same edge. A crossing cell can have no visible corner.
                val sx = px[index]
                val sy = py[index]
                clip[index] = (if (sx < 0f) 1 else if (sx >= w) 2 else 0) or
                    (if (sy < 0f) 4 else if (sy >= h) 8 else 0)
            }
        }
        fun wall(i: Int, j: Int, color: Int) {
            val floor = low - (radius*.12 / stretch).toFloat()
            project(count,offset[i%row],offset[i/row],floor)
            project(count+1,offset[j%row],offset[j/row],floor)
            tri(count,i,j,color)
            tri(count,j,count+1,color)
        }
        for (y in start until end step stride) {
            check()
            for (x in start until end step stride) {
                val i = y*row+x
                val j = i+row*stride
                if (light[i] == 0 || light[i+stride] == 0 || light[j] == 0 || light[j+stride] == 0) continue
                if ((clip[i] and clip[i+stride] and clip[j] and clip[j+stride]) == 0) {
                    tri(i,i+stride,j+stride)
                    tri(i,j+stride,j)
                }
                // A side can still extend into the viewport below an invisible summit.
                if (wide) continue
                if (x == start) wall(i,j,0xff446554.toInt())
                if (x+stride == end) wall(i+stride,j+stride,0xff2f5348.toInt())
                if (y == start) wall(i,i+stride,0xff274a3f.toInt())
                if (y+stride == end) wall(j,j+stride,0xff395b50.toInt())
            }
        }
        check()
        val result = createBitmap(w,h)
        result.setPixels(rgb,0,w,0,0,w,h)
        val out = android.graphics.Canvas(result)
        val brush = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            strokeCap = android.graphics.Paint.Cap.ROUND
            strokeJoin = android.graphics.Paint.Join.ROUND
        }
        // Depth is in projected pixels. Do not let a coarse, far-away frame
        // hide the line behind the nearest ridge or paint through the mountain.
        val bias = if (wide) max(3.5f,6f*width) + if (raster.preview) (stride*cell*mult*.45f).toFloat() else 0f
            else max(8f, 1.7f/mult) + if (raster.preview) (stride*cell*.4f).toFloat() else 0f
        fun visible(x: Float,y: Float,z: Float) = x >= 0f && y >= 0f && x <= w-1f && y <= h-1f &&
            z + bias >= depth[y.roundToInt()*w + x.roundToInt()]
        fun drawLine(line: List<FloatArray>, color: Int, context: Boolean = false) {
            if (line.isEmpty()) return
            val path = android.graphics.Path()
            var pen = false
            var lastX = 0f
            var lastY = 0f
            var lastZ = 0f
            var behind = false
            val simplify = raster.preview && context
            for ((index,pt) in line.withIndex()) {
                if (index%1024 == 0) check()
                project(count,pt[0],pt[1],pt[2])
                val x = px[count]
                val y = py[count]
                val z = pz[count]
                // A stream can have thousands of subpixel edges. Keep every
                // endpoint and break, simplify only the live preview in pixels.
                if (simplify && !behind && rec[count] > 0f && index > 0 && index < line.lastIndex &&
                    pt[3] == 0f && line[index+1][3] == 0f &&
                    abs(x-lastX) < 1.7f && abs(y-lastY) < 1.7f) continue
                if (index == 0 || rec[count] == 0f || behind || pt[3] != 0f || min(x,lastX) > w || max(x,lastX) < 0 ||
                    min(y,lastY) > h || max(y,lastY) < 0) pen = false
                else {
                    val dx = x-lastX
                    val dy = y-lastY
                    val steps = ceil(max(abs(dx),abs(dy))).toInt().coerceIn(1,max(w,h)*2)
                    // Retain the depth test at pixel spacing but emit only visibility transitions.
                    var lastVisible = false
                    var lastU = 0f
                    var lastV = 0f
                    for (k in 0..steps) {
                        val t = k.toFloat()/steps
                        val u = lastX+t*dx
                        val v = lastY+t*dy
                        if (visible(u,v,lastZ+t*(z-lastZ))) {
                            if (!pen) path.moveTo(u,v)
                            lastU = u
                            lastV = v
                            lastVisible = true
                            pen = true
                        } else {
                            if (lastVisible) path.lineTo(lastU,lastV)
                            lastVisible = false
                            pen = false
                        }
                    }
                    if (lastVisible) path.lineTo(lastU,lastV)
                }
                behind = rec[count] == 0f
                lastX=x
                lastY=y
                lastZ=z
            }
            brush.style = android.graphics.Paint.Style.STROKE
            if (context) {
                brush.strokeWidth = 3.6f*width
                brush.color = 0x8ffbfff4.toInt()
                out.drawPath(path,brush)
                brush.strokeWidth = 1.85f*width
                brush.color = color
                out.drawPath(path,brush)
                return
            }
            brush.strokeWidth = 11f*width
            brush.color = 0xb5233939.toInt()
            out.drawPath(path,brush)
            brush.strokeWidth = 9f*width
            brush.color = Color.WHITE
            out.drawPath(path,brush)
            brush.strokeWidth = 5f*width
            brush.color = color
            out.drawPath(path,brush)
        }
        if (wide && details != null) {
            drawLine(details.streams,0xea157cba.toInt(),context=true)
            drawLine(details.paths,0xe962422a.toInt(),context=true)
        }
        drawLine(route,if (slopeMap) 0xff332e91.toInt() else 0xffed5118.toInt())
        if (recorded.isNotEmpty()) {
            if (recorded !== previous) {
                recordedPath = surface(recorded)
                previous = recorded
            }
            drawLine(recordedPath,0xff00875e.toInt())
        }
        if (wide && details != null) {
            val occupied = ArrayList<android.graphics.RectF>()
            brush.typeface = android.graphics.Typeface.DEFAULT_BOLD
            val labelScale = if (uiScale > 0f) .50f*uiScale else width
            brush.textSize = 22f*labelScale
            if (uiScale > 0f) {
                // Reserve the controls, attribution, gesture hint and slope key.
                occupied.add(android.graphics.RectF(w-68*uiScale,0f,w.toFloat(),h.toFloat()))
                occupied.add(android.graphics.RectF(0f,0f,168*uiScale,(if (slopeMap) 160 else 130)*uiScale))
                occupied.add(android.graphics.RectF(0f,h-(if (slopeMap) 124 else 82)*uiScale,
                    (if (slopeMap) 320 else 178)*uiScale,h.toFloat()))
            }
            brush.style = android.graphics.Paint.Style.FILL
            for ((title,pt) in details.names) {
                project(count,pt[0],pt[1],pt[2])
                val x = px[count]
                val y = py[count]
                if (rec[count] <= 0f || !visible(x,y,pz[count])) continue
                val half = brush.measureText(title)*.5f
                val pad = 10*labelScale
                val rectX = x.coerceIn(0f,w.toFloat())
                fun box(mid: Float, bottom: Float) = android.graphics.RectF(
                    mid-half-pad,bottom-37*labelScale,mid+half+pad,bottom)
                val r = listOf(box(rectX,y-14*labelScale),box(rectX-half-26*labelScale,y+18*labelScale),
                    box(rectX+half+26*labelScale,y+18*labelScale),box(rectX,y+51*labelScale)).firstOrNull { slot ->
                    slot.left >= pad && slot.right < w-pad && slot.top >= pad && slot.bottom < h-pad &&
                        occupied.none { android.graphics.RectF.intersects(it,slot) }
                } ?: continue
                brush.color = 0xeef9fbf3.toInt()
                out.drawRoundRect(r,10f*width,10f*width,brush)
                out.drawCircle(x,y,7f*width,brush)
                brush.color = 0xff163b35.toInt()
                out.drawCircle(x,y,4f*width,brush)
                out.drawText(title,r.centerX()-half,r.bottom-11f*labelScale,brush)
                r.inset(-8*width,-12*width)
                occupied.add(r)
                if (occupied.size >= (if (uiScale > 0f) 9 else 6)) break
            }
        }
        if (fix != null) surface(listOf(fix)).firstOrNull()?.let { pt ->
            project(count,pt[0],pt[1],pt[2])
            if (rec[count] <= 0f || !visible(px[count],py[count],pz[count])) return@let
            brush.style = android.graphics.Paint.Style.FILL
            brush.color = Color.WHITE
            out.drawCircle(px[count],py[count],15f*width,brush)
            brush.color = 0xff1465de.toInt()
            out.drawCircle(px[count],py[count],10f*width,brush)
        }
        return result
    }
}
