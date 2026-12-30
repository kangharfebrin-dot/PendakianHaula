package id.haula.trail

import android.content.res.AssetManager
import android.graphics.BitmapFactory
import android.graphics.Bitmap
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import kotlin.math.*

/** West/east and south/north are the exact pixel edges in WGS 84. */
internal data class EarthTile(
    val id:Int, val name:String, val west:Double, val south:Double, val east:Double,
    val north:Double, val years:Int, val flagged:Int, val size:Int, val offset:Long=0,
) {
    val summit get() = id>0
    val center get() = Geo((south+north)*.5,(west+east)*.5)
    val yearsLabel get() = if (summit) (0..2).filter { years and (1 shl it)!=0 }.joinToString(", ") { (2023+it).toString() } else "2004"
    fun contains(p:Geo) = p.lat in south..north && p.lon in west..east
    fun overlaps(l:Double,b:Double,r:Double,t:Double)=west<r && north>b && east>l && south<t
    fun coverage(p:Geo):Double {
        val x=(p.lon-west)/(east-west)
        val y=(p.lat-south)/(north-south)
        return min(min(x,1-x),min(y,1-y))
    }
}

internal object AtlasHeader {
    fun read(source:ByteArray,length:Long):List<EarthTile> {
        val bytes=ByteArrayInputStream(source)
        val d=DataInputStream(bytes)
        require(d.readInt()==0x48454131)
        val count=d.readInt()
        require(count in 10..80)
        val tiles=List(count) {
            val t=EarthTile(d.readInt(),d.readUTF(),d.readDouble(),d.readDouble(),d.readDouble(),
                d.readDouble(),d.readInt(),d.readInt(),d.readInt())
            require(t.name.isNotBlank() && t.size in 100..1_048_576)
            require(t.west>=-180 && t.east<=180 && t.east>t.west && t.south>=-90 && t.north<=90 && t.north>t.south)
            require(!t.summit || (t.years in 1..7 && t.flagged in 0..1200))
            t
        }
        require(tiles.first().id==0 && tiles.map { it.id }.distinct().size==count)
        var start=(source.size-bytes.available()).toLong()
        val list=tiles.map { it.copy(offset=start).also { start+=it.size } }
        require(start==length)
        return list
    }
}

// Fixed point interpolation avoids allocating a Color/Pair per fragment.
internal fun mixEarth(a:Int,b:Int,f:Int):Int {
    val rb=(a and 0x00ff00ff)*(256-f)+(b and 0x00ff00ff)*f
    val g=(a and 0x0000ff00)*(256-f)+(b and 0x0000ff00)*f
    return -0x1000000 or ((rb ushr 8) and 0x00ff00ff) or ((g ushr 8) and 65280)
}

internal class EarthPixels(val tile:EarthTile,val w:Int,val h:Int,val data:IntArray) {
    val xScale=w/(tile.east-tile.west)
    val yScale=h/(tile.north-tile.south)
    fun at(lon:Double,lat:Double) = sample(((lon-tile.west)*xScale-.5).toFloat(),((tile.north-lat)*yScale-.5).toFloat())
    fun sample(x:Float,y:Float):Int {
        val a=x.coerceIn(0f,w-1f)
        val b=y.coerceIn(0f,h-1f)
        val xx=a.toInt()
        val yy=b.toInt()
        val l=yy*w+xx
        val r=if (xx==w-1) l else l+1
        val dy=if (yy==h-1) 0 else w
        val dx=((a-xx)*256f).toInt()
        return mixEarth(mixEarth(data[l],data[r],dx),mixEarth(data[l+dy],data[r+dy],dx),((b-yy)*256f).toInt())
    }
    fun bitmap():Bitmap=Bitmap.createBitmap(data,w,h,Bitmap.Config.ARGB_8888)
}

/** Decode just the required JPEG blocks from the signed APK. Pixel buffers
 * are immutable once published. Eviction never recycles a frame being drawn. */
internal class EarthAtlas(private val asset:AssetSlice) {
    constructor(assets:AssetManager):this(AssetSlice(assets,"earth.bin"))
    val sheets=AtlasHeader.read(asset.bytes(0,minOf(8192L,asset.size()).toInt()),asset.size())
    val areas=sheets.filter { it.summit }
    val region=sheets.filter { it.id<0 }
    val world=sheets.first()
    private val cache=LinkedHashMap<Int,EarthPixels>(16,.75f,true)
    private var bytes=0
    private val lift=IntArray(256) { (255*(it/255.0).pow(.73)).roundToInt() }
    fun area(p:Geo)=areas.maxByOrNull { it.coverage(p) }?.takeIf { it.contains(p) }
    @Synchronized fun trim() { cache.clear(); bytes=0 }
    @Synchronized fun read(t:EarthTile,step:Int=1):EarthPixels {
        require(step in listOf(1,2,4,8,16))
        val key=t.id*32+step
        cache[key]?.let { return it }
        val b=asset.bytes(t.offset,t.size)
        val opts=BitmapFactory.Options().apply {
            inSampleSize=step
            inPreferredConfig=Bitmap.Config.ARGB_8888
            inScaled=false
        }
        val image=checkNotNull(BitmapFactory.decodeByteArray(b,0,b.size,opts))
        val w=image.width
        val h=image.height
        val data=try {
            check(w in 2..2400 && h in 2..1400)
            IntArray(w*h).also { image.getPixels(it,0,w,0,0,w,h) }
        } finally {image.recycle()}
        // A display gamma for the dark reflectance of tropical forest.
        if (t.summit) for (i in data.indices) {
            val c=data[i]
            data[i]=-16777216 or (lift[c ushr 16 and 255] shl 16) or (lift[c ushr 8 and 255] shl 8) or lift[c and 255]
        }
        val p=EarthPixels(t,w,h,data)
        cache[key]=p
        bytes+=w*h*4
        val limit=if (Runtime.getRuntime().maxMemory()>=256L shl 20) 16 else 9
        while(bytes>(limit shl 20) && cache.size>1) {
            val it=cache.entries.iterator()
            val old=it.next().value
            bytes-=old.w*old.h*4
            it.remove()
        }
        return p
    }
    fun drape(center:Geo,radius:Double):EarthDrape? {
        if(radius>65000 || abs(center.lat)>16) return null
        val dy=radius*1.9/(EARTH*RAD)
        val dx=dy/cos(center.lat*RAD)
        val candidates=areas.filter { it.overlaps(center.lon-dx,center.lat-dy,center.lon+dx,center.lat+dy) }
            .sortedBy { distance(center,it.center) }.take(6)
        if(candidates.isEmpty())return null
        val step=when {radius>26000->4;radius>13000->2;else->1}
        return EarthDrape(candidates.map { GroundImage(center,read(it,step)) })
    }
}

/** Match TerrainScene's east / south metre axes. Convert at the triangle
 * corners, then use perspective-correct interpolation inside each triangle. */
internal class GroundImage(origin:Geo, val pixels:EarthPixels) {
    private val sheet=pixels.tile
    private val north=((origin.lat-sheet.north)*EARTH*RAD).toFloat()
    private val west=((sheet.west-origin.lon)*EARTH*RAD*cos(origin.lat*RAD)).toFloat()
    private val south=((origin.lat-sheet.south)*EARTH*RAD).toFloat()
    private val east=((sheet.east-origin.lon)*EARTH*RAD*cos(origin.lat*RAD)).toFloat()
    val sx=pixels.w/(east-west)
    val sy=pixels.h/(south-north)
    fun u(x:Float)=(x-west)*sx-.5f
    fun v(y:Float)=(y-north)*sy-.5f
    fun margin(x:Float,y:Float)=min(min(x-west,east-x),min(y-north,south-y))
}
internal class EarthDrape(val images:List<GroundImage>) {
    fun best(x:Float,y:Float,extra:Float=0f):GroundImage? {
        var keep:GroundImage?=null
        var max=-extra
        for (i in images.indices) {
            val img=images[i]
            val m=img.margin(x,y)
            if(m>max) { keep=img;max=m }
        }
        return keep
    }
}
