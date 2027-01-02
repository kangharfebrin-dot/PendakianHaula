package id.haula.trail

import kotlin.math.*
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Tile

internal data class Coast(val duration:Long,val seconds:Double)

internal fun coast(speed:Double):Coast {
    // DecelerateInterpolator(1.55) starts at 3.1 times its mean velocity.
    val v=speed.coerceIn(0.0,12_000.0)
    val ms=(150+470*(1.0-exp(-v/2180.0))).roundToLong()
    return Coast(ms,ms/3100.0*min(1.0,4300.0/max(v,1.0)))
}

internal fun easeTap(t:Double):Double {
    val q=t.coerceIn(0.0,1.0)
    return q*q*(3-2*q)
}

internal fun lineWeight(metersPerDp:Double,zoom:Double,density:Float):Float {
    val proximity=(1.0/(1+metersPerDp.coerceAtLeast(.0)*.55)).toFloat()
    return (.94f+proximity*.22f+(.035f*(zoom-13).toFloat()).coerceIn(-.05f,.12f)+
        ((2.5f-density)*.04f).coerceIn(-.04f,.05f)).coerceIn(.88f,1.32f)
}

/** Collect the latest pan in world coordinates so it stays correct when rotated.
 * No worker owns an Android event, the screen state, or a copy of the whole GPX. */
internal data class LeadVector(val x:Double=0.0,val y:Double=0.0,val time:Long=-1L) {
    fun next(a:MapPlane,b:MapPlane,now:Long):LeadVector {
        val dt=now-time
        if(dt !in 1L..130L || a.level!=b.level) return LeadVector(time=now)
        val gain=(1-exp(-dt/35.0))
        val vx=(b.x-a.x)*1000/dt
        val vy=(b.y-a.y)*1000/dt
        return LeadVector(x+(vx-x)*gain,y+(vy-y)*gain,now)
    }
    fun prediction(now:Long,scale:Double,tile:Int):Pair<Double,Double>? {
        val speed=hypot(x,y)*scale
        if(now-time !in 0L..420L || speed<60.0 || !speed.isFinite()) return null
        val factor=min(tile*1.85/speed,.10+min(speed/16000,.16))*scale
        return x*factor to y*factor
    }
}

internal class Corridor {
    // GPX index is fractional, measured in the original direction.
    fun ahead(points:List<Geo>,index:Double,backwards:Boolean,z:Int,size:Int,origin:Point,w:Int,h:Int):List<Tile> {
        if(index !in 0.0..points.lastIndex.toDouble() || points.size<2 || z !in 7..19) return emptyList()
        val inc=if(backwards) -1 else 1
        var i=if(backwards) ceil(index).toInt() else floor(index).toInt()
        val end=1 shl z
        return buildList(3) {
            var walked=0
            while(i+inc in points.indices && walked++<1536 && this.size<3) {
                if(points[max(i,i+inc)].start) break
                i+=inc
                val p=points[i]
                val x=tileX(p.lon,z)
                val y=tileY(p.lat,z)
                val u=x*size-origin.x
                val v=y*size-origin.y
                if(u in 0.0..w.toDouble() && v in 0.0..h.toDouble()) continue
                if(u !in -3.0*size..w+size*3.0 || v !in -3.0*size..h+size*3.0) break
                if(x.toInt() in 0 until end && y.toInt() in 0 until end) {
                    val key=Tile(x.toInt(),y.toInt(),z.toByte(),size)
                    if(key !in this) add(key)
                }
            }
        }
    }
}

internal fun tileBlend(elapsed:Long):Float = .62f*(1f-easeTap(elapsed/145.0).toFloat())
