package id.haula.trail

import android.graphics.Bitmap
import androidx.core.graphics.createBitmap
import java.time.Instant
import java.time.ZoneOffset
import kotlin.math.*

internal data class OrbitLight(val x:Float,val y:Float,val z:Float)

/** Sun in screen-oriented east/south/up axes. Light is an illustration,
 * never a replacement for the immutable imagery or for a weather report. */
internal fun orbitLight(pose:OrbitCamera,epochMinute:Long):OrbitLight {
    val t=Instant.ofEpochSecond(epochMinute*60).atOffset(ZoneOffset.UTC)
    val sun=sunAt(pose.center,t.toLocalDate(),t.hour*60+t.minute,ZoneOffset.UTC)
    val a=(sun.bearing+pose.roll)*RAD
    val flat=cos(sun.elevation*RAD)
    return OrbitLight((sin(a)*flat).toFloat(),(-cos(a)*flat).toFloat(),sin(sun.elevation*RAD).toFloat())
}

internal fun OrbitCamera.durationTo(target:OrbitCamera,base:Long):Long {
    val ground=distance(center,target.center)
    val scale=min(shortSide(),target.shortSide()).coerceAtLeast(100.0)
    val travel=ln1p(ground/scale)
    return (base*.63+travel*195+abs(target.level-level)*52+
        abs(signedAngle(target.roll-roll))*.85+abs(pitch-target.pitch)*1.4).toLong().coerceIn(285L,3200L)
}

internal fun orbitStep(level:Double,side:Int,fast:Boolean):Int {
    val scale=level+log2(side.coerceAtLeast(100)/620.0)+(if(fast) -.16 else .15)
    return when { scale<1.55->8; scale<2.92 ->4;scale<4.52 ->2;else->1 }
}

/** Small immutable textures. Each slot covers the complete world or one
 * contiguous 4 × 2 mosaic from the same licensed regional source tiles. */
internal class OrbitTextures(private val atlas:EarthAtlas) {
    private var base:Bitmap?=null
    private var regional:Bitmap?=null
    private var level=-1
    fun world()=base ?: atlas.read(atlas.world).bitmap().also { it.setHasMipMap(true);base=it }
    fun mosaics(step:Int,check:()->Unit):Bitmap {
        val factor=step.coerceIn(2,8)
        regional?.takeIf { level==factor }?.let { return it }
        val first=atlas.read(atlas.region.first(),factor)
        val bitmap=createBitmap(first.w*4,first.h*2,Bitmap.Config.ARGB_8888)
        for(t in atlas.region) {
            check()
            val tile=atlas.read(t,factor)
            val idx=-1-t.id
            require(tile.w==first.w && tile.h==first.h && idx in 0..7)
            bitmap.setPixels(tile.data,0,tile.w,idx%4*tile.w,idx/4*tile.h,tile.w,tile.h)
        }
        bitmap.setHasMipMap(true)
        level=factor
        regional=bitmap
        return bitmap
    }
    fun trim() { base=null;regional=null;level=-1 }
}

internal fun EarthAtlas.nextSheet(pose:OrbitCamera,freeMb:Long):Pair<EarthTile,Int>? {
    if(freeMb<92L || pose.level>=9.0) return null
    val p=pose.center
    if(pose.level<4.6) {
        val regional=region.firstOrNull { it.contains(p) } ?: return null
        return regional to when { pose.level<1.2 -> 8; pose.level<2.6 -> 4; else -> 2 }
    }
    val closest=areas.minByOrNull { distance(p,it.center) } ?: return null
    if(distance(p,closest.center)>min(48_000.0,pose.shortSide()*.55+3800)) return null
    return closest to when { pose.level<6.8 -> 4; pose.level<7.6 -> 2; else -> 1 }
}

internal fun occludedPeak(cam:OrbitCamera,peak:Geo,read:(Geo)->Double?):Boolean {
    if(cam.lean<18.0 || cam.level<8.45) return false
    val z=read(peak) ?: return false
    val heading=azimuth(180-cam.roll)
    val rise=tan((90-cam.lean)*RAD)
    // A missing profile cannot prove occlusion. Require two adjacent samples.
    var count=0
    for(i in 1..16) {
        val d=40.0*i
        val p=projectPoint(peak,heading,d) ?: break
        val h=read(p)
        count=if(h!=null && h>z+rise*d+8.0) count+1 else 0
        if(count>=2)return true
    }
    return false
}
