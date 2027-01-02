package id.haula.trail

import kotlin.math.*

internal data class OrbitSize(val width:Int,val height:Int)
internal fun orbitSize(w:Int,h:Int,preview:Boolean,small:Boolean,quality:Int=-1,pose:OrbitCamera?=null,boost:Boolean=false):OrbitSize {
    val budget=when {
        preview && small -> 82_000
        preview && quality<0 -> 170_000
        preview -> when(quality) {1->135_000;2->215_000;3->360_000;4->510_000;else->255_000}
        small -> 720_000
        quality<0 -> 1_720_000
        else -> when(quality) {1->940_000;3->2_340_000;4->3_200_000;else->1_850_000}
    }
    val total=max(1.0,w.toDouble()*h)
    val disc=pose?.radius(min(w,h).toDouble())
    val fill=if(disc==null) 1.0 else (PI*disc*disc/total).coerceIn(.25,1.0)
    val useful=if(preview && !small && boost && quality!=1) 1.34 else 1.0
    val factor=min(1.0,sqrt(budget*useful/(total*(.54+.46*fill))))
    return OrbitSize(max(1,(w*factor).toInt()),max(1,(h*factor).toInt()))
}

private class OrbitSurface(atlas:EarthAtlas,pose:OrbitCamera,short:Int,wide:Int,preview:Boolean,check:()->Unit) {
    val global:EarthPixels?
    private val region=arrayOfNulls<EarthPixels>(8)
    private val local=ArrayList<EarthPixels>()
    private val coarser=ArrayList<EarthPixels?>()
    private var fineBlend=256
    private val regionalEdge=(70.0+(pose.level-1.35).coerceIn(0.0,2.0)*70.0)
    private val regionalFade=((pose.level-.65)*365).roundToInt().coerceIn(0,256)
    private val summitFade=((pose.level-6.45)*160).roundToInt().coerceIn(0,256)
    init {
        val half=wide*.5/pose.radius(short.toDouble())*(if(pose.lean>0) 3.2 else 1.0)
        val lat=pose.lat
        val lon=pose.lon
        val angle=if(half>0.61) 360.0 else asin(half*1.415)/RAD
        val lonHalf=if(abs(lat)+angle>=89) 360.0 else angle/cos((abs(lat)+angle)*RAD)
        val full=lon-lonHalf>92 && lon+lonHalf<144 && lat-angle> -13 && lat+angle<9
        global=if(full && regionalFade==256) null else atlas.read(atlas.world,if(preview)2 else 1)
        fun inside(t:EarthTile) = t.overlaps(lon-lonHalf,lat-angle,lon+lonHalf,lat+angle) ||
            (lon+lonHalf>180 && t.west<lon+lonHalf-360) || (lon-lonHalf< -180 && t.east>lon-lonHalf+360)
        if(regionalFade>0) {
            val visible=atlas.region.filter(::inside)
            val preferred=min(orbitStep(pose.level,short,preview),when { pose.level<1.7 && short<=450->8;pose.level<2.9->4;pose.level<4.3->2;else->1 })
            val step=max(preferred,when {visible.size>4->4;visible.size>2->2;else->1})
            for (t in visible) {
                check()
                region[-1-t.id]=atlas.read(t,step)
            }
        }
        if(summitFade>0) {
            val tiles=atlas.areas.filter(::inside).sortedBy {distance(it.center,pose.center)}.take(10)
            val step=when {pose.level<7.6->4;pose.level<9 || tiles.size>5->2;else->1}
            if(!preview && step<4 && tiles.size<=5) {
                val from=if(step==1) 9.0 else 7.6
                fineBlend=(256*easeTap((pose.level-from)/.32)).roundToInt()
            }
            for(t in tiles) {
                check()
                local.add(atlas.read(t,step))
                coarser.add(if(fineBlend<256) atlas.read(t,step*2) else null)
            }
        }
    }
    fun pixel(lon:Double,lat:Double):Int {
        val rx=((lon-92)/13).toInt().coerceIn(0,3)
        val ry=((9-lat)/11).toInt().coerceIn(0,1)
        val part=if(lon in 92.0..144.0 && lat in -13.0..9.0)region[rx+ry*4] else null
        var c=if (part==null) global?.at(lon,lat)?:0xff103457.toInt() else {
            val detail=part.at(lon,lat)
            val edge=min(min(lon-92,144-lon),min(9-lat,lat+13))
            val a=if (global==null)256 else min(regionalFade,(edge*regionalEdge).toInt())
            if(a==256)detail else mixEarth(global?.at(lon,lat)?:detail,detail,a)
        }
        for(i in local.indices.reversed()) {
            val im=local[i]
            val u=((lon-im.tile.west)*im.xScale).toFloat()
            if(u<0 || u>im.w)continue
            val v=((im.tile.north-lat)*im.yScale).toFloat()
            if(v<0 || v>im.h)continue
            val d=min(min(u,im.w-u),min(v,im.h-v))
            val native=im.sample(u-.5f,v-.5f)
            val tone=coarser[i]?.let { mixEarth(it.at(lon,lat),native,fineBlend) } ?: native
            c=mixEarth(c,tone,min(summitFade,(d*4900/im.w).toInt()))
        }
        return c
    }
}

/** Orthographic ray/sphere intersection. Evaluate the inverse projection
 * at short spans, refining at the horizon, the poles and the date line. */
internal class OrbitRaster {
    private var rgba=IntArray(0)
    fun pixels(atlas:EarthAtlas,camera:OrbitCamera,size:OrbitSize,fast:Boolean,sun:OrbitLight?=null,check:()->Unit={}):IntArray{
        val w=size.width
        val h=size.height
        val short=min(w,h)
        val proj=OrbitProjection(camera,short.toDouble())
        val r=proj.radius
        val surface=OrbitSurface(atlas,camera,short,max(w,h),fast,check)
        val a=DoubleArray(2)
        val b=DoubleArray(2)
        val n=w*h
        if(rgba.size<n) rgba=IntArray(n) else rgba.fill(0,0,n)
        val length=if (camera.level>4.0)32 else if(fast)14 else 8
        val glow=((3-camera.level)*.5).coerceIn(0.0,1.0)
        for (y in 0 until h) {
            if(y%8==0) check()
            val fy=(y+.5-h*.5)/r
            if (abs(fy)>1)continue
            val side=sqrt(max(0.0,1-fy*fy))
            var x=max(0,ceil(w*.5-r*side-.5).toInt())
            val last=min(w-1,floor(w*.5+r*side-.5).toInt())
            fun sample(at:Int,p:DoubleArray) {
                val u=(at+.5-w*.5)/r
                proj.inverse(u,fy,sqrt(max(0.0,1.0-fy*fy-u*u)),p)
            }
            sample(x,a)
            while(x<=last) {
                val step=when {
                    abs(a[1])>84->1
                    glow>0 && (abs(x+.5-w*.5)>side*r-22 || last-x<22)->2
                    else->length
                }
                // Keep the crosshair exactly georeferenced even between spans.
                val end=if (x<w/2 && last>=w/2) min(x+step,w/2) else min(x+step,last)
                sample(end,b)
                val len=max(1,end-x)
                val du=signedAngle(b[0]-a[0])/len
                val dv=(b[1]-a[1])/len
                var lon=a[0]
                var lat=a[1]
                val limit=if(end==last)last+1 else end
                while(x<limit) {
                    val lng=when{ lon>180->lon-360;lon< -180->lon+360;else->lon}
                    var c=surface.pixel(lng,lat)
                    if (glow>0){
                        val dx=(x+.5-w*.5)/r
                        val z=sqrt(max(0.0,1-fy*fy-dx*dx))
                        val gain=if(sun==null) (.26+.90*z-.24*dx-.21*fy).coerceIn(.28,1.14)
                        else (.58+.56*(dx*sun.x+fy*sun.y+z*sun.z)).coerceIn(.34,1.14)
                    val shade=1+glow*(gain-1)
                        val air=(1-z)*(1-z)*glow
                        val red=(((c ushr 16 and 255)*shade+32*air).toInt()).coerceAtMost(255)
                        val green=(((c ushr 8 and 255)*shade+115*air).toInt()).coerceAtMost(255)
                        val blue=(((c and 255)*shade+184*air).toInt()).coerceAtMost(255)
                        c=-16777216 or (red shl 16) or (green shl 8) or blue
                    }
                    rgba[w*y+x]=c
                    x++
                    lon+=du;lat+=dv
                }
                a[0]=b[0];a[1]=b[1]
            }
        }
        return rgba
    }
}
