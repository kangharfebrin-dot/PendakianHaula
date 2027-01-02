package id.haula.trail

import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withRotation
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ForkJoinPool
import java.util.concurrent.atomic.AtomicBoolean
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
    internal val originDensity = terrain.densityAt(center)
    val detailed = originDensity?.let { it.metres <= 38 } == true
    internal val n = 4 * ceil(2 * radius / (if (originDensity?.metres == 31) 25.0 else if (detailed) 34.0 else 100.0) / 4).toInt().coerceIn(26,80)
    // Keep the original density inside the focus square. Progressively space
    // samples farther apart out to the horizon, all from the same elevation archive.
    private val rim = if (surroundings) 56 else 0
    private val last = n + 2*rim
    private val row = last+1
    private val count = row * row
    private val samples = FloatArray(count)
    private val light = IntArray(count)
    private val baseShade = FloatArray(count)
    private val sunShade = FloatArray(count)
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
    private val corridorX = BooleanArray(row)
    private val corridorY = BooleanArray(row)
    private val bendX=FloatArray(row)
    private val bendY=FloatArray(row)
    private val normalEast=FloatArray(count)
    private val normalSouth=FloatArray(count)
    private val diffuse=FloatArray(count)
    private val aspect by lazy { IntArray(count) { i ->
        if(!samples[i].isFinite() || samples[i]<=0f) light[i]
        else aspectTone(normalEast[i],normalSouth[i],.42f+.58f*baseShade[i])
    } }
    private val columns = IntArray(row)
    private val rows = IntArray(row)
    private val unlit by lazy { IntArray(count) }
    private var lastFlat:Boolean?=null

    private fun flat(wide:Boolean):IntArray {
        if(lastFlat==wide)return unlit
        val tones=if(wide) landscapeTones else heightTones
        for(i in samples.indices) {
            val z=samples[i]
            unlit[i]=if(!z.isFinite() || z<=0f) light[i] else color(tones,z/colorCeiling*tones.lastIndex,.94f)
        }
        lastFlat=wide
        return unlit
    }
    private data class LightKey(val sun:SunRay,val wide:Boolean,val gradient:Boolean,val shadow:Int)
    private var cachedLight:LightKey?=null
    private var lighting:IntArray?=null

    // Shade the actual unexaggerated surface. Rotation and flight reuse this palette.
    private fun relight(sun:SunRay,wide:Boolean,gradient:Boolean,shadow:Int,check:()->Unit):IntArray {
        val key=LightKey(sun,wide,gradient,shadow)
        lighting?.takeIf { cachedLight==key }?.let { return it }
        // A cancelled scan may already have written part of the shade
        // buffer. Only publish a matching key after both arrays are valid.
        cachedLight=null
        val sky=sin(sun.elevation*RAD)
        val east=sin(sun.bearing*RAD)
        val south=-cos(sun.bearing*RAD)
        val horizontal=cos(sun.elevation*RAD)
        val rise=tan(sun.elevation*RAD)
        val palette=if (wide) landscapeTones else heightTones
        val lit=lighting ?: IntArray(count)
        val extent=offset.last()
        for (y in 0..last) {
            if (y%4==0) check()
            for (x in 0..last) {
                val i=y*row+x
                val z=samples[i]
                if (!z.isFinite()) continue
                val a=normalEast[i]
                val b=normalSouth[i]
                val cosine=((sky-horizontal*(a*east+b*south))/sqrt(1+a*a+b*b)).coerceIn(0.0,1.0)
                var dim=when {
                    sky<=0 -> .33
                    shadow==0 -> .57+.48*sky
                    else -> .57+.64*cosine
                }
                if (shadow==2 && sky>0 && cosine>0 && rise<1.25) {
                    var d=cell
                    while (d<extent && z+rise*d<high+1000) {
                        val u=offset[x]+d*east
                        val v=offset[y]+d*south
                        if (abs(u)>extent || abs(v)>extent) break
                        val margin=heightAt(u,v)-z-1.7-d*rise-d*d/(2*EARTH)
                        if (margin>0) {
                            // Blend the penumbra over a fraction of a cell.
                            val shade=(margin/max(1.0,cell*.22)).coerceIn(0.0,1.0)
                            dim=min(dim,.53+(.04+.64*cosine)*(1.0-shade))
                            if (shade>=1.0) break
                        }
                        d+=max(cell,d*.22)
                    }
                }
                if(shadow>0) dim*=diffuse[i]
                sunShade[i]=dim.toFloat()
                lit[i]=when {
                    gradient -> color(slopeTones,atan(hypot(a,b))/(RAD.toFloat()*10),(.62+.38*dim).toFloat())
                    z<=0 -> if (sky>0) light[i] else 0xff193447.toInt()
                    else -> color(palette,z/colorCeiling*palette.lastIndex,dim.toFloat())
                }
            }
        }
        lighting=lit
        cachedLight=key
        return lit
    }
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
            normalEast[i]=east
            normalSouth[i]=south
            fun bend(step:Int,j:Int):Float {
                if(j==0 || j==last || !samples[i-step].isFinite() || !samples[i+step].isFinite()) return 0f
                return (samples[i-step]+samples[i+step])*.5f-z
            }
            val hx=bend(1,x)
            val hy=bend(row,y)
            bendX[x]=max(bendX[x],abs(hx))
            bendY[y]=max(bendY[y],abs(hy))
            // Less open sky at concave terrain. Use real derivatives, not
            // the stretched display slope or the current camera direction.
            diffuse[i]=(1.02f-.38f*max(0f,hx+hy)/cell.toFloat()-.08f*min(1f,hypot(east,south))).coerceIn(.80f,1.02f)
            val length = sqrt(1+east*east+south*south)
            val sun = (.64f + east*.72f + south*.58f) / length
            // A weaker secondary source retains detail on the shaded side of a ridge.
            val sky = (.52f - east*.42f + south*.16f) / length
            val shade = ((.42f + .72f*sun + .22f*sky)*diffuse[i]).coerceIn(.51f,1.17f)
            baseShade[i]=shade
            light[i] = if (z <= 0) 0xff368699.toInt()
                else color(heightTones, z / colorCeiling * heightTones.lastIndex, shade)
            if (surroundings) natural[i] = if (z <= 0) light[i] else
                color(landscapeTones,z / colorCeiling * landscapeTones.lastIndex,shade)
            val degrees = atan(sqrt(east*east+south*south)) / RAD.toFloat()
            incline[i] = color(slopeTones,degrees/10f,.54f + .46f*shade)
        }
        route = surface(points)
        for(p in route) {
            val x=(p[0]/cell+n*.5+rim).roundToInt()
            val y=(p[1]/cell+n*.5+rim).roundToInt()
            for(i in -2..2) {
                if (x+i in 0..last) corridorX[x+i]=true
                if (y+i in 0..last) corridorY[y+i]=true
            }
        }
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

    internal val sampleStep get()=cell
    internal fun meshHeight(east:Double,south:Double):Double {
        if(abs(east)>offset.last() || abs(south)>offset.last()) return Double.NaN
        return heightAt(east,south).toDouble()
    }
    internal fun geoAt(east:Double,south:Double):Geo? {
        val z=meshHeight(east,south)
        if(!z.isFinite()) return null
        return Geo(center.lat-south*scale,center.lon+east*longitude,z).takeIf { it.valid() }
    }
    internal fun inspect(at:Geo):Pair<Geo,FieldSlope?>? {
        val h=terrain.surfaceHeight(at) ?: return null
        return at.copy(ele=h) to terrain.slopeAt(at)
    }
    internal fun aim(at:Geo,cam:TourCamera):TourCamera {
        if(!cam.walking) return cam
        val x=(at.lon-center.lon)/longitude
        val y=(center.lat-at.lat)/scale
        val start=meshHeight(x,y)
        if(!start.isFinite()) return cam
        val bearing=-cam.angle*RAD
        var rise=0.0
        var weight=0.0
        for(i in 1..3) {
            val d=max(10.0,min(cell,38.0))*i
            val z=meshHeight(x+d*sin(bearing),y-d*cos(bearing))
            if(!z.isFinite()) continue
            val w=1.0/i
            rise+=atan2(z-start,d)/RAD*w
            weight+=w
        }
        return if(weight==0.0) cam else cam.copy(tilt=(cam.tilt*.28+(4-rise/weight)*.72).toFloat().coerceIn(-27f,33f))
    }
    internal val summit:Geo? by lazy {
        var best=-1
        for(y in rim..rim+n) for(x in rim..rim+n) {
            val i=y*row+x
            if(samples[i].isFinite() && (best<0 || samples[i]>samples[best])) best=i
        }
        if(best<0) null else geoAt(offset[best%row].toDouble(),offset[best/row].toDouble())
    }

    internal fun surface(points: List<Geo>, context: Boolean = false, limit: Int = Int.MAX_VALUE): List<FloatArray> {
        val coords = ArrayList<FloatArray>()
        val edge = if (context) min(radius*1.65,offset.last().toDouble()) else radius
        var fresh = true
        var prevX = 0.0
        var prevY = 0.0
        var havePrev = false
        var extra = 240_000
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
                    val steps = ceil(hypot(dx,dy)*(to-from)*(if(context)2 else 3)/cell).toInt().coerceIn(1,min(if(context)256 else 1024,extra+1))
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
    private val cutZ=FloatArray(2)
    private val cutColor=IntArray(2)
    private val clippedX=FloatArray(2)
    private val clippedY=FloatArray(2)
    private val clippedLight=FloatArray(2)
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
        uiScale: Float = 0f, flight: FlightMarker? = null,
        sun:SunRay?=null, walking:Boolean=false, drape:EarthDrape?=null,
        overlay:android.graphics.Picture?=null, shadow:Int=1, hd:Boolean=false, staleFix:Boolean=false,
        parallel:Boolean=false, draft:DraftImage?=null,aspectMap:Boolean=false,
        compare:Float=-1f,lens:((GroundView)->Unit)?=null,check: () -> Unit = {},
    ): Bitmap {
        check()
        val wide = landscape && surroundings
        val colors = when {
            aspectMap -> aspect
            sun!=null -> relight(sun,wide,slopeMap,shadow,check)
            shadow==0 && !slopeMap -> flat(wide)
            slopeMap -> incline
            wide -> natural
            else -> light
        }
        val w = raster.width
        val h = raster.height
        val size = w*h
        if (size > rgb.size || (raster.preview && rgb.size > 1_500_000 && Runtime.getRuntime().let { it.maxMemory()-it.totalMemory()+it.freeMemory() } < (40L shl 20))) {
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
        // Move the projection origin in ground metres. Both the terrain and
        // overlay geometry use this transform, including perspective depth.
        val anchor = flight?.let { surface(listOf(it.pivot)).firstOrNull() }
        val eye=walking && anchor!=null
        val focal=span*.81f*sqrt(pose.zoom.coerceIn(.6f,4f))
        val near=.55f
        val east = anchor?.get(0) ?: 0f
        val south = anchor?.get(1) ?: 0f
        val mid = (anchor?.get(2) ?: ((high+low)*.5f)) + if (eye) 1.7f else 0f
        val cx = w*.5f + span*pose.x
        val cy = h*.5f + span*pose.y
        val width = if (overlay!=null && uiScale>0) (.36f*uiScale).coerceAtLeast(.32f) else max(.65f,span/800f)
        val curtain=if(compare in .15f.. .85f) (w*compare).toInt() else -1
        val reliefStart=if(curtain>=0) curtain+(w-curtain)/2 else -1
        val interval = when { !contours && curtain<0->0; eye->if (detailed) 5 else 10; else->contourInterval(radius,pose.zoom,detailed) }
        fun project(i: Int, x: Float, y: Float, z: Float) {
            val horizontal = (x-east)*co-(y-south)*si
            val front = (x-east)*si+(y-south)*co
            val elev = (z-mid)*stretch
            val toward = front*az+elev*ax
            if (eye) {
                val f=if (-toward>=near) focal/(-toward) else 0f
                rec[i]=f
                px[i]=cx+horizontal*f
                py[i]=cy+(front*ax-elev*az)*f
                pz[i]=f*50
                return
            }
            val d = 1f - toward*inverseDistance
            // A near plane keeps points behind the viewer from mirroring into view.
            val f = if (d > .065f) 1f/d else 0f
            rec[i] = f
            px[i] = cx + horizontal*mult*f
            py[i] = cy + (front*ax-elev*az)*mult*f
            pz[i] = toward*mult*f
        }
        lens?.invoke(GroundView(this,w,h,cx,cy,co,si,ax,az,mult,inverseDistance,east,south,mid,stretch,focal,eye,
            if(wide) offset.last().toDouble() else radius))
        val aerial=drape.takeIf { wide && !slopeMap && !aspectMap }
        val illumination=if(sun==null) baseShade else sunShade
        fun surfaceX(i:Int)=if(i<count) offset[i%row] else clippedX[i-count]
        fun surfaceY(i:Int)=if(i<count) offset[i/row] else clippedY[i-count]
        fun shade(i:Int)=if(i<count) illumination[i] else clippedLight[i-count]
        fun altitude(i:Int)=if (i<count) samples[i] else cutZ[i-count]
        fun tone(i:Int)=if (i<count) colors[i] else cutColor[i-count]
        // Pixel centres are integers. Many far-away triangles fit between
        // two centres. Keep a guard for the barycentric tolerance on both
        // edges, including faces cut by the near plane.
        fun lower(lo:Float,hi:Float,first:Int):Int {
            if(lo<=first) return first
            val floor=lo.toInt()
            return if(lo-floor>.002f+(hi-lo)*.00021f) floor+1 else floor
        }
        val oblique=hd && aerial!=null && (eye || pose.tilt<37f)
        fun tri(a: Int, b: Int, c: Int, wall: Int = 0, left:Int=0, right:Int=w-1) {
            if (wide && (rec[a] == 0f || rec[b] == 0f || rec[c] == 0f)) return
            val minX=min(px[a],min(px[b],px[c]))
            val maxX=max(px[a],max(px[b],px[c]))
            val x0=lower(minX,maxX,left)
            val x1=maxX.toInt().coerceAtMost(right)
            if(x0>x1) return
            val minY=min(py[a],min(py[b],py[c]))
            val maxY=max(py[a],max(py[b],py[c]))
            val y0=lower(minY,maxY,0)
            val y1=maxY.toInt().coerceAtMost(h-1)
            if(y0>y1) return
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
            val haze = if (eye) 0f else if (wide && !slopeMap) ((.91f - (wa + wb + wc) / 3f) * .87f).coerceIn(0f,.62f) else 0f
            val ca = if (wall != 0) wall else tone(a)
            val cb = if (wall != 0) wall else tone(b)
            val cc = if (wall != 0) wall else tone(c)
            val ra = ca shr 16 and 255
            val ga = ca shr 8 and 255
            val ba = ca and 255
            val r1 = (cb shr 16 and 255)-ra
            val g1 = (cb shr 8 and 255)-ga
            val b1 = (cb and 255)-ba
            val r2 = (cc shr 16 and 255)-ra
            val g2 = (cc shr 8 and 255)-ga
            val b2 = (cc and 255)-ba
            // Reproject the true-colour surface through the same depth buffer
            // as the GPX. The mesh and altitude always come from the DEM.
            val patch=if (aerial==null || wall!=0) null else aerial.best(
                (surfaceX(a)+surfaceX(b)+surfaceX(c))/3f,
                (surfaceY(a)+surfaceY(b)+surfaceY(c))/3f)
            val ua=patch?.u(surfaceX(a))?:0f
            val va=patch?.v(surfaceY(a))?:0f
            val ub=if(patch!=null) patch.u(surfaceX(b))-ua else 0f
            val vb=if(patch!=null) patch.v(surfaceY(b))-va else 0f
            val uc=if(patch!=null) patch.u(surfaceX(c))-ua else 0f
            val vc=if(patch!=null) patch.v(surfaceY(c))-va else 0f
            val la=if (patch!=null) shade(a) else 0f
            val lb=if (patch!=null) shade(b)-la else 0f
            val lc=if (patch!=null) shade(c)-la else 0f
            val perspective=eye || patch!=null || (wide && interval>0 && !raster.preview)
            // Choose the larger projected texture derivative including
            // horizontal foreshortening on a rotated slope.
            var sx=0f
            var sy=0f
            var filter=false
            if(oblique && patch!=null) {
                val txX=ub*ux+uc*vx; val tyX=vb*ux+vc*vx
                val txY=ub*uy+uc*vy; val tyY=vb*uy+vc*vy
                val alongX=txX*txX+tyX*tyX>txY*txY+tyY*tyY
                sx=(if(alongX) txX else txY).coerceIn(-2.8f,2.8f)*.29f
                sy=(if(alongX) tyX else tyY).coerceIn(-2.8f,2.8f)*.29f
                filter=!raster.preview || sx*sx+sy*sy>.18f
            }
            val ha = if (wall == 0) altitude(a) else 0f
            val h1 = if (wall == 0) altitude(b)-ha else 0f
            val h2 = if (wall == 0) altitude(c)-ha else 0f
            // Height gradient in screen space gives the contour a stable
            // antialiased width, even when the slope faces away from us.
            val slope = if (interval == 0 || wall != 0) 0f
                else hypot(h1*ux+h2*vx,h1*uy+h2*vy)
            // Fade crowded bands instead of abruptly cutting a contour at a triangle edge.
            val lines = slope > .00001f && (eye || slope*width < interval*1.5f)
            val varying=lines && (eye || (wide && !raster.preview))
            val qx=if (varying) (wb-wa)*ux+(wc-wa)*vx else 0f
            val qy=if (varying) (wb-wa)*uy+(wc-wa)*vy else 0f
            val zx=if (varying) h1*wb*ux+h2*wc*vx else 0f
            val zy=if (varying) h1*wb*uy+h2*wc*vy else 0f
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
                    val denom=if (perspective) ((1-u-v)*wa+u*wb+v*wc).coerceAtLeast(.000001f) else 1f
                    val fu=if (perspective) u*wb/denom else u
                    val fv=if (perspective) v*wc/denom else v
                    var dim = 1f
                    if (lines && (curtain<0 || x in curtain until reliefStart)) {
                    val elevation = if (perspective) ha+h1*fu+h2*fv else ha+h1*u+h2*v
                        val band = (elevation/interval).roundToInt()
                        val major = band%5 == 0
                        // At walking height both depth and the projected height
                        // gradient change rapidly even inside a single triangle.
                        val localSlope=if (!varying) slope else {
                            val dh=elevation-ha
                            val sx=zx-dh*qx
                            val sy=zy-dh*qy
                            (sqrt(sx*sx+sy*sy)/denom).coerceAtLeast(.00001f)
                        }
                        val pitch=if (varying) interval/(localSlope*width) else spacing
                        if (elevation > 0 && (major || pitch>2f)) {
                            val distance = abs(elevation - band*interval)/localSlope
                            val sizePx = if (major) .94f else .48f
                            val alpha = (.5f + sizePx*width - distance).coerceIn(0f,1f)
                            val strength=if (!varying) (if (major) primary else secondary) else
                                (if (major) pitch*2f-1.32f else (pitch-2f)*.42f).coerceIn(0f,1f)
                            dim -= alpha * strength * if (major) .49f else .31f
                        }
                    }
                    // Use actual depth for aerial perspective. No synthetic
                    // texture, object or change to the elevation surface.
                    val mist=if (eye && !slopeMap) {
                        val forward=focal/denom
                        dim*=.75f+.25f*forward/(forward+6f)
                        .46f*forward/(forward+130f)
                    } else haze
                    dim *= 1f-mist
                    var red=ra + r1*fu + r2*fv
                    var green=ga + g1*fu + g2*fv
                    var cyan=ba + b1*fu + b2*fv
                    if (patch!=null && (curtain<0 || x<curtain)) {
                        val tx=ua+fu*ub+fv*uc
                        val ty=va+fu*vb+fv*vc
                        val image=patch.pixels
                        val margin=min(min(tx,ty),min(image.w-1-tx,image.h-1-ty))
                        val fade=(margin/(image.w*.055f)).coerceIn(0f,1f)
                        // Two taps on the long texture axis tame shimmer at grazing angles.
                        val tone=if(filter) {
                        mixEarth(image.sample(tx-sx,ty-sy),image.sample(tx+sx,ty+sy),128)
                        } else image.sample(tx,ty)
                        val lux=if(shadow==0 && sun==null) .84f else la+lb*fu+lc*fv
                        val strength=fade*(if (sun==null) .30f+lux*.84f else .13f+lux*.96f)
                        red=red*(1-fade)+(tone ushr 16 and 255)*strength
                        green=green*(1-fade)+(tone ushr 8 and 255)*strength
                        cyan=cyan*(1-fade)+(tone and 255)*strength
                    }
                    val r = (red*dim + 193*mist).toInt().coerceIn(0,255)
                    val g = (green*dim + 217*mist).toInt().coerceIn(0,255)
                    val blue = (cyan*dim + 224*mist).toInt().coerceIn(0,255)
                    rgb[pos] = -0x1000000 or (r shl 16) or (g shl 8) or blue
                }
            }
        }
        fun forward(x:Float,y:Float,z:Float) =
            -((x-east)*si+(y-south)*co)*az-(z-mid)*stretch*ax
        // Cut triangles which straddle the eye plane to avoid missing ground.
        fun cut(a:Int,b:Int,slot:Int):Int {
            val xa=offset[a%row]; val ya=offset[a/row]
            val xb=offset[b%row]; val yb=offset[b/row]
            val u=forward(xa,ya,samples[a])
            val v=forward(xb,yb,samples[b])
            val t=((near+.005f-u)/(v-u)).coerceIn(0f,1f)
            val z=samples[a]+(samples[b]-samples[a])*t
            cutZ[slot]=z
            clippedX[slot]=xa+(xb-xa)*t
            clippedY[slot]=ya+(yb-ya)*t
            clippedLight[slot]=illumination[a]+(illumination[b]-illumination[a])*t
            // Interpolate the clipped vertex too. Copying the front colour
            // flattens most of the near surface when the camera is low.
            val left=colors[a]
            val right=colors[b]
            fun mix(shift:Int):Int {
                val l=left ushr shift and 255
                val r=right ushr shift and 255
                return (l+(r-l)*t).roundToInt().coerceIn(0,255)
            }
            cutColor[slot]=Color.rgb(mix(16),mix(8),mix(0))
            project(count+slot,xa+(xb-xa)*t,ya+(yb-ya)*t,z)
            return count+slot
        }
        fun clipped(a:Int,b:Int,c:Int) {
            val u=cut(a,b,0)
            if (rec[c]>0f) {
                val v=cut(a,c,1)
                tri(u,b,c)
                tri(u,c,v)
            } else tri(u,b,cut(c,b,1))
        }
        fun face(a:Int,b:Int,c:Int,left:Int,right:Int) {
            if (!eye || rec[a]>0f && rec[b]>0f && rec[c]>0f) { tri(a,b,c,0,left,right);return }
            when {
                rec[a]==0f && rec[b]>0f -> clipped(a,b,c)
                rec[b]==0f && rec[c]>0f -> clipped(b,c,a)
                rec[c]==0f && rec[a]>0f -> clipped(c,a,b)
            }
        }
        val denseAt=if(hd) 2.4f else 4f
        val mediumAt=when {
            wide && n>=152 -> 2.1f
            n>=220 -> 1.7f
            else -> 0f
        }
        val stride=when {
            eye || !raster.preview || pose.zoom>=denseAt -> 1
            pose.zoom<mediumAt -> 4
            else -> 2
        }
        val grow4=if(stride==4) detailFront(pose.zoom,mediumAt) else 0f
        val grow2=if(stride>1) detailFront(pose.zoom,denseAt) else 0f
        val start = if (wide) 0 else rim
        val end = last-start
        // Non-uniform rows share all edges. Keep the original grid through the
        // corridor and the camera neighbourhood, decimate only the outer spans.
        val focus=radius*(if(hd) .37 else .25)/max(1.0,sqrt(pose.zoom.toDouble())*.8)
        val pxPerM=mult*stretch*(.32f+abs(az)*.68f)
        // Only the aerial view has an immutable projected grid during rasterization.
        // First-person clipping and diagram walls need the shared scratch vertices.
        val canShare=parallel && wide && !eye
        val bands=if(canShare) terrainBands(w,size,true,Runtime.getRuntime().availableProcessors(),
            ForkJoinPool.getCommonPoolParallelism()) else 1
        val split=bands>1
        val middle=w/bands
        val second=w*2/bands
        val nx=detailAxis(columns,start,end,offset,bendX,corridorX,east,focus,stride,pxPerM,hd,grow4,grow2)
        val ny=detailAxis(rows,start,end,offset,bendY,corridorY,south,focus,stride,pxPerM,hd,grow4,grow2)
        for (iy in 0 until ny) {
            check()
            val y=rows[iy]
            for (ix in 0 until nx) {
                val x=columns[ix]
                val index = y*row+x
                project(index,offset[x],offset[y],samples[index])
                // Reject whole cells only when all four corners lie outside
                // the same edge. A crossing cell can have no visible corner.
                val sx = px[index]
                val sy = py[index]
                clip[index] = (if (sx < 0f) 1 else if (sx >= w) 2 else 0) or
                    (if (sy < 0f) 4 else if (sy >= h) 8 else 0) or
                    (if (!split) 0 else if (sx < middle) 16 else 32) or
                    (if (bands<3) 0 else if (sx < second) 64 else 128)
            }
        }
        fun wall(i: Int, j: Int, color: Int) {
            val floor = low - (radius*.12 / stretch).toFloat()
            project(count,offset[i%row],offset[i/row],floor)
            project(count+1,offset[j%row],offset[j/row],floor)
            tri(count,i,j,color)
            tri(count,j,count+1,color)
        }
        val abort=if(split) AtomicBoolean() else null
        fun cells(left:Int,right:Int,worker:Boolean) {
            val reject=15 or (if (left==0) 0 else if(left==middle) 16 else 64) or
                (if(right==w-1) 0 else if(right==middle-1) 32 else 128)
            for (iy in 0 until ny-1) {
                if (worker) { if (abort?.get()==true) return } else check()
                val y=rows[iy]
                for (ix in 0 until nx-1) {
                    val x=columns[ix]
                    val dx=columns[ix+1]-x
                    val i=y*row+x
                    val j=rows[iy+1]*row+x
                    if (light[i]==0 || light[i+dx]==0 || light[j]==0 || light[j+dx]==0) continue
                    if ((clip[i] and clip[i+dx] and clip[j] and clip[j+dx] and reject)==0) {
                        face(i,i+dx,j+dx,left,right)
                        face(i,j+dx,j,left,right)
                    }
                    if (wide) continue
                    if (x==start) wall(i,j,0xff446554.toInt())
                    if (x+dx==end) wall(i+dx,j+dx,0xff2f5348.toInt())
                    if (y==start) wall(i,i+dx,0xff274a3f.toInt())
                    if (rows[iy+1]==end) wall(j,j+dx,0xff395b50.toInt())
                }
            }
        }
        if (!split) cells(0,w-1,false)
        else {
            // The caller owns the left columns. Every worker sees exactly
            // the same primitive order as the single-threaded version.
            val other=CompletableFuture.runAsync { cells(middle,if(bands==3)second-1 else w-1,true) }
            var lastBand:CompletableFuture<Void>?=null
            try {
                if(bands==3) lastBand=CompletableFuture.runAsync { cells(second,w-1,true) }
                cells(0,middle-1,false)
            } catch(failure:Throwable) {
                abort?.set(true)
                throw failure
            } finally {
                // Cancellation or a failure cannot leave either worker
                // holding the next frame's colour or depth buffer.
                try { other.join() } finally { lastBand?.join() }
            }
        }
        check()
        if(hd && wide && !raster.preview && w>2 && h>2)
            depthEdges(rgb,depth,w,h,if(eye) 2.5f else max(9f,mult*cell.toFloat()*2.4f),check)
        if (wide && h>2) {
            // Blend just the first covered pixel against the transparent sky.
            // Leave depth untouched so this never uncovers hidden trails.
            for (x in 0 until w) {
                if (x%128==0) check()
                var i=x
                while (i<size && rgb[i]==0) i+=w
                if (i<w || i>=size) continue
                val tone=rgb[i] and 0xffffff
                val a=if ((x>0 && !depth[i-1].isFinite()) || (x<w-1 && !depth[i+1].isFinite())) 68 else 36
                rgb[i]=((255-a) shl 24) or tone
                rgb[i-w]=(a shl 24) or tone
            }
        }
        check()
        val result = draft?.take(w,h) ?: createBitmap(w,h)
        result.setPixels(rgb,0,w,0,0,w,h)
        // Keep depth tests in raster space. A recorded vector layer replays at display
        // resolution together with its matching surface, never on a different camera.
        val out = overlay?.beginRecording(w,h) ?: android.graphics.Canvas(result)
        try {
            val brush = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                strokeCap = android.graphics.Paint.Cap.ROUND
                strokeJoin = android.graphics.Paint.Join.ROUND
            }
            // Depth is in projected pixels. Do not let a coarse, far-away frame
            // hide the line behind the nearest ridge or paint through the mountain.
            val bias = if (wide) max(3.5f,6f*width) + if (raster.preview) (stride*cell*mult*.45f).toFloat() else 0f
                else max(8f, 1.7f/mult) + if (raster.preview) (stride*cell*.4f).toFloat() else 0f
            fun visible(x: Float,y: Float,z: Float) = x >= 0f && y >= 0f && x <= w-1f && y <= h-1f &&
                z + (if (eye) max(.01f,z*.03f) else bias) >= depth[y.roundToInt()*w + x.roundToInt()]
            fun drawLine(input: List<FloatArray>, color: Int, context: Boolean = false) {
                if (input.isEmpty()) return
                val line=if (!eye || context) input else buildList {
                    var before:FloatArray?=null
                    for (q in input) {
                        val prev=before
                        if (q[3]==0f && prev!=null) {
                            val u=forward(prev[0],prev[1],prev[2])
                            val v=forward(q[0],q[1],q[2])
                            if ((u<near)!=(v<near)) {
                                val t=((near+.01f-u)/(v-u)).coerceIn(0f,1f)
                                add(floatArrayOf(prev[0]+(q[0]-prev[0])*t,prev[1]+(q[1]-prev[1])*t,
                                    prev[2]+(q[2]-prev[2])*t,0f))
                            }
                        }
                        add(q)
                        before=q
                    }
                }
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
                brush.strokeWidth = (if(hd) 12f else 11f)*width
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
            if (wide && details != null || interval>0 && !raster.preview && !eye) {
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
                for ((title,pt) in (if (wide) details?.names.orEmpty() else emptyList())) {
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
                if (interval>0 && !raster.preview && !eye) {
                    // Interpolate the contour crossing, not a rounded vertex.
                    brush.textSize=20f*labelScale
                    val used=hashSetOf<Int>()
                    val major=interval*5
                    val pad=6*labelScale
                    outer@for (y in rim+1 until last-rim step 3) for (x in rim+1 until last-rim) {
                        val i=y*row+x
                        if (!samples[i].isFinite() || !samples[i+1].isFinite() || samples[i]==samples[i+1]) continue
                        val band=ceil(min(samples[i],samples[i+1])/major).toInt()*major
                        if (band<=0 || band in used || band>max(samples[i],samples[i+1])) continue
                        val f=(band-samples[i])/(samples[i+1]-samples[i])
                        project(count,offset[x]+f*(offset[x+1]-offset[x]),offset[y],band.toFloat())
                        val sx=px[count];val sy=py[count]
                        if (rec[count]<=0 || !visible(sx,sy,pz[count])) continue
                        val title="$band m"
                        val half=brush.measureText(title)*.5f
                        val r=android.graphics.RectF(sx-half-pad,sy-2.3f*pad,sx+half+pad,sy+2.3f*pad)
                        if (r.left<w*.08 || r.right>w*.85 || r.top<h*.12 || r.bottom>h*.76 ||
                            occupied.any { android.graphics.RectF.intersects(it,r) }) continue
                        brush.color=0xdffdf5df.toInt()
                        out.drawRoundRect(r,pad,pad,brush)
                        brush.color=0xff473622.toInt()
                        out.drawText(title,sx-half,sy+pad,brush)
                        r.inset(-3*pad,-5*pad)
                        occupied.add(r)
                        used.add(band)
                        if (used.size>=5) break@outer
                    }
                }
            }
            if (fix != null) surface(listOf(fix)).firstOrNull()?.let { pt ->
                project(count,pt[0],pt[1],pt[2])
                if (rec[count] <= 0f || !visible(px[count],py[count],pz[count])) return@let
                brush.style = android.graphics.Paint.Style.FILL
                brush.color = Color.WHITE
                out.drawCircle(px[count],py[count],15f*width,brush)
                brush.color = if(staleFix) 0xffb76606.toInt() else 0xff1465de.toInt()
                out.drawCircle(px[count],py[count],10f*width,brush)
                if (staleFix) {
                    brush.color=Color.WHITE
                    out.drawCircle(px[count],py[count],5f*width,brush)
                }
            }
            if (!eye && flight != null) surface(listOf(flight.at)).firstOrNull()?.let { pt ->
                project(count,pt[0],pt[1],pt[2])
                val x = px[count]
                val y = py[count]
                if (rec[count] <= 0f || x !in 0f..w.toFloat() || y !in 0f..h.toFloat()) return@let
                val size = max(6f,if (uiScale > 0f) 12f*uiScale else 16f*width)
                val exposed = visible(x,y,pz[count])
                // A hollow reticle still identifies the simulated location if a
                // ridge intervenes. Never paint the track itself through a ridge.
                brush.style = android.graphics.Paint.Style.STROKE
                brush.strokeWidth = size*.40f
                brush.color = 0xe51a253b.toInt()
                out.drawCircle(x,y,size,brush)
                brush.strokeWidth = size*.24f
                brush.color = Color.WHITE
                out.drawCircle(x,y,size,brush)
                if (exposed) {
                    brush.style = android.graphics.Paint.Style.FILL
                    brush.color = 0xff6130ba.toInt()
                    out.drawCircle(x,y,size*.89f,brush)
                    brush.color = Color.WHITE
                    val heading = flight.heading
                    if (heading == null) out.drawCircle(x,y,size*.36f,brush)
                    else {
                        val angle = (heading+pose.angle)*RAD
                        val turn = atan2(sin(angle),cos(angle)*ax)/RAD
                        out.withRotation(turn.toFloat(),x,y) {
                            val arrow = android.graphics.Path()
                            arrow.moveTo(x,y-.72f*size)
                            arrow.lineTo(x+.55f*size,y+.53f*size)
                            arrow.lineTo(x,y+.30f*size)
                            arrow.lineTo(x-.55f*size,y+.53f*size)
                            arrow.close()
                            out.drawPath(arrow,brush)
                        }
                    }
                }
            }
        } finally { overlay?.endRecording() }
        return result
    }
}
