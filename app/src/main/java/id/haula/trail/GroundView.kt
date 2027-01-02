package id.haula.trail

import kotlin.math.*

/** Continuous inverse of the view used by the published terrain image.
 * Only immutable inputs cross the worker/UI boundary, never a live depth buffer. */
internal class GroundView(
    val scene:TerrainScene,private val width:Int,private val height:Int,
    private val cx:Float,private val cy:Float,private val co:Float,private val si:Float,
    private val ax:Float,private val az:Float,private val mult:Float,private val inverse:Float,
    private val east:Float,private val south:Float,private val mid:Float,private val stretch:Float,
    private val focal:Float,private val eye:Boolean,private val extent:Double,
) {
    /** First intersection wins. Sky, missing DEM cells and clipped terrain give no hit. */
    fun hit(u:Float,v:Float):Geo? {
        if(u !in 0f..1f || v !in 0f..1f) return null
        val dx=(u*width-cx).toDouble()
        val dy=(v*height-cy).toDouble()
        val zMax=scene.high+max(1800.0,extent*.35)
        val reach=extent*1.5+zMax*stretch+hypot(east,south)
        val start=when {
            eye -> -.55
            inverse>0 -> min(reach,.934/inverse)
            else -> reach
        }
        // Parametrise the viewing ray by depth, clipping to the square before marching.
        val k=if(eye) 0.0 else 1.0/mult
        val slope=if(eye) -1.0/focal else -inverse.toDouble()/mult
        val x0=east+(dx*co+dy*ax*si)*k
        val y0=south+(-dx*si+dy*ax*co)*k
        val z0=mid-dy*az*k/stretch
        val vx=(dx*co+dy*ax*si)*slope+si*az
        val vy=(-dx*si+dy*ax*co)*slope+co*az
        val vz=(ax-dy*az*slope)/stretch
        var front=start
        var back=-reach
        fun clip(origin:Double,velocity:Double,min:Double,max:Double) {
            if(abs(velocity)<1e-12) { if(origin<min || origin>max) front=back-1; return }
            val a=(min-origin)/velocity
            val b=(max-origin)/velocity
            front=minOf(front,maxOf(a,b)); back=maxOf(back,minOf(a,b))
        }
        clip(x0,vx,-extent,extent); clip(y0,vy,-extent,extent)
        clip(z0,vz,-1500.0,zMax)
        if(front<back) return null
        fun clearance(t:Double)=z0+vz*t-scene.meshHeight(x0+vx*t,y0+vy*t)
        val stride=scene.sampleStep*.36/max(.1,hypot(vx,vy))
        val n=ceil((front-back)/stride).toInt().coerceIn(2,12000)
        var previous=front
        var last=clearance(front)
        for(i in 1..n) {
            val t=front+(back-front)*i/n
            val d=clearance(t)
            if(last.isFinite() && d.isFinite() && last>=0 && d<=0) {
                var a=previous
                var b=t
                repeat(18) {
                    val q=(a+b)*.5
                    val c=clearance(q)
                    if(!c.isFinite()) return null
                    if(c>0) a=q else b=q
                }
                return scene.geoAt(x0+vx*b,y0+vy*b)
            }
            last=d; previous=t
        }
        return null
    }
}

internal val extraCameras=listOf("Helikopter","Chase","Samping","Puncak")
internal val terrainCameras=listOf("Bebas","Terbang","Sudut mata","Sinematik","Ikuti","Seluruh GPX")+extraCameras
internal fun followView(mode:Int)=mode in 1..4 || mode in 6..9

/** Bring additional grid lines in from the focal point as the camera
 * approaches a resolution threshold. The source grid never changes. */
internal fun detailFront(zoom:Float,limit:Float):Float {
    val t=((zoom/limit-.69f)/.31f).coerceIn(0f,1f)
    return t*t*(3-2*t)
}

/** Both neighbouring faces use identical axis indices. A stride cannot jump
 * over a ridge that exceeds the projected error, the GPX, or the near field. */
internal fun detailAxis(out:IntArray,start:Int,end:Int,offset:FloatArray,
    error:FloatArray,mask:BooleanArray,pivot:Float,focus:Double,step:Int,
    pixelsPerMeter:Float,hd:Boolean,grow4:Float=0f,grow2:Float=0f):Int {
    val reach=max(abs(offset[start]-pivot),abs(offset[end]-pivot))
    var i=start
    var used=0
    val threshold=if(hd) .78f else 1.35f
    while(i<end) {
        out[used++]=i
        var jump=step
        while(jump>1) {
            var fine=i+jump>end || i%jump!=0
            if(!fine) for(k in i..i+jump) {
                val near=abs(offset[k]-pivot)
                if(mask[k] || near<focus || near<reach*(if(jump==4) grow4 else grow2) || (error[k]*pixelsPerMeter*jump*.5f>threshold &&
                        near<focus*3.6) || (jump>2 && near<focus*1.65)) { fine=true; break }
            }
            if(!fine) break
            jump/=2
        }
        i+=jump
    }
    out[used++]=end
    return used
}

internal fun aspectTone(east:Float,south:Float,shade:Float):Int {
    // Four fixed compass hues, with smooth intervals. Flat areas are neutral.
    val hue=azimuth(atan2(-east,south)/RAD)/90
    val u=hue.toInt().coerceIn(0,3)
    val a=compassPalette[u]
    val b=compassPalette[u+1]
    val fade=(hypot(east,south)*2.3f).coerceIn(.0f,1f)
    fun channel(shift:Int):Int {
        val from=a ushr shift and 255
        val value=from+((b ushr shift and 255)-from)*(hue-u)
        return ((170+(value-170)*fade)*shade).roundToInt().coerceIn(0,255)
    }
    return -0x1000000 or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
}
private val compassPalette=intArrayOf(0x478be1,0xe4bb58,0xd76545,0x3fa685,0x478be1)

/** The foreground location service never shares the raster workers.
 * Keep one lane on narrow surfaces, and use a third disjoint pixel span
 * only on a large frame with enough cores for the UI and other services. */
internal fun terrainBands(width:Int,size:Int,enabled:Boolean,cores:Int,pool:Int):Int = when {
    !enabled || cores<4 || pool<2 || width<192 || size<98_304 -> 1
    cores>=6 && pool>=3 && width>=300 && size>=210_000 -> 3
    else -> 2
}

internal fun depthEdges(pixels:IntArray,depth:FloatArray,w:Int,h:Int,limit:Float,check:()->Unit) {
    // Subpixel contrast at internal silhouettes without filling sky, blurring
    // the route, changing any depth sample or overwriting the hidden face.
    for(y in 1 until h-1) {
        if(y%64==0) check()
        for(x in 1 until w-1) {
            val i=y*w+x
            val z=depth[i]
            if(!z.isFinite()) continue
            val near=minOf(depth[i-1],depth[i+1],depth[i-w],depth[i+w])
            if(near.isFinite() && z-near>limit) {
                val c=pixels[i]
                pixels[i]=(c and -0x1000000) or ((((c and 0xfefefe) ushr 1)+
                    ((c and 0xfcfcfc) ushr 2)+((c and 0xf8f8f8) ushr 3)) and 0xffffff)
            }
        }
    }
}
