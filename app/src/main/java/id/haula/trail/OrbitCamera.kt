package id.haula.trail

import kotlin.math.*

/** Orthographic projection of the near hemisphere. Drag, zoom and rotation
 * all operate around an actual surface coordinate. Distances are in metres. */
internal data class OrbitCamera(
    val lat:Double=-2.8,val lon:Double=118.0,val level:Double=0.0,val roll:Double=0.0
) {
    val center get()=Geo(lat,lon)
    fun fit(p:Geo,z:Double,angle:Double=roll)=OrbitCamera(p.lat.coerceIn(-89.9999,89.9999),
        signedAngle(p.lon),z.coerceIn(0.0,14.0),signedAngle(angle))
    fun radius(short:Double)=short*.445*2.0.pow(level)
    fun metres(short:Double)=EARTH/radius(short.coerceAtLeast(1.0))
    fun panorama(p:Geo,span:Double)=fit(p,(ln(EARTH/(.445*span.coerceAtLeast(1.0)))/ln(2.0)),0.0)
    fun shortSide()=EARTH/radius(1.0)

    // Coordinates relative to the centre, in units of the shorter screen side.
    fun move(x:Double,y:Double,dx:Double,dy:Double,zoom:Double,turn:Double):OrbitCamera {
        if(!x.isFinite() || !y.isFinite() || !dx.isFinite() || !dy.isFinite() ||
            !zoom.isFinite() || zoom<=0 || !turn.isFinite())return this
        val start=OrbitProjection(this,1.0)
        val pt=start.hit(x,y)
        val updated=fit(center,level+ln(zoom)/ln(2.0),roll+turn)
        val r=updated.radius(1.0)
        val c=cos(updated.roll*RAD)
        val s=sin(updated.roll*RAD)
        val u=((x+dx)*c+(y+dy)*s)/r
        val v=((y+dy)*c-(x+dx)*s)/r
        val ss=1.0-u*u-v*v
        if (pt==null || ss<=0 || abs(u)>.99999) {
            val factor=1.0/(r*RAD)
            return updated.fit(Geo(lat+(dy*c-dx*s)*factor,lon-(dx*c+dy*s)*factor/
                cos(lat*RAD).coerceAtLeast(.12)),updated.level)
        }
        val z=sqrt(ss)
        val nextLat=(asin((sin(pt.lat*RAD)/hypot(v,z)).coerceIn(-1.0,1.0))+atan2(v,z))
            .coerceIn(-89.9999*RAD,89.9999*RAD)
        val nextLon=pt.lon-atan2(u,z*cos(nextLat)+v*sin(nextLat))/RAD
        return updated.fit(Geo(nextLat/RAD,nextLon),updated.level)
    }
    fun between(target:OrbitCamera,progress:Double):OrbitCamera {
        if(progress<=0)return this
        if(progress>=1)return target
        val t=progress*progress*(3-2*progress)
        val a=lat*RAD
        val b=target.lat*RAD
        val dl=signedAngle(target.lon-lon)*RAD
        val d=acos((sin(a)*sin(b)+cos(a)*cos(b)*cos(dl)).coerceIn(-1.0,1.0))
        val v=if(abs(sin(d))<1e-6) Geo(lat+(target.lat-lat)*t,lon+dl*t/RAD) else {
            val m=sin((1-t)*d)/sin(d)
            val n=sin(t*d)/sin(d)
            val pointY=cos(b)*sin(dl)*n
            val pointX=cos(a)*m+cos(b)*cos(dl)*n
            Geo(atan2(sin(a)*m+sin(b)*n,hypot(pointX,pointY))/RAD,lon+atan2(pointY,pointX)/RAD)
        }
        // Zoom out for distant flights, never through the centre of the planet.
        val height=level+(target.level-level)*t
        val separation=d*EARTH
        val show=if(separation<1)height else log2(EARTH/(separation*.92)).coerceAtLeast(0.0)
        val zoom=height-max(0.0,min(level,target.level)-show)*4*t*(1-t)
        return fit(v,zoom,roll+signedAngle(target.roll-roll)*t)
    }
}

internal class OrbitProjection(val pose:OrbitCamera,short:Double) {
    private val sl=sin(pose.lat*RAD)
    private val cl=cos(pose.lat*RAD)
    val cr=cos(pose.roll*RAD)
    val sr=sin(pose.roll*RAD)
    val radius=pose.radius(short)
    fun locate(point:Geo,scratch:DoubleArray):Boolean {
        val dl=signedAngle(point.lon-pose.lon)*RAD
        val phi=point.lat*RAD
        val a=cos(phi)
        val b=sin(phi)
        val forward=a*cos(dl)
        if (forward*cl+b*sl < -1e-10)return false
        val u=a*sin(dl)
        val v=sl*forward-cl*b
        scratch[0]=(u*cr-v*sr)*radius
        scratch[1]=(u*sr+v*cr)*radius
        return true
    }
    fun inverse(x:Double,y:Double,z:Double,p:DoubleArray) {
        val u=x*cr+y*sr
        val v=y*cr-x*sr
        p[0]=pose.lon+atan2(u,z*cl+v*sl)/RAD
        p[1]=asin((z*sl-v*cl).coerceIn(-1.0,1.0))/RAD
    }
    fun hit(dx:Double,dy:Double):Geo? {
        val x=dx/radius;val y=dy/radius
        val t=1-x*x-y*y
        if(t< -1e-10 || !t.isFinite())return null
        val p=DoubleArray(2)
        inverse(x,y,sqrt(max(0.0,t)),p)
        return Geo(p[1],signedAngle(p[0]))
    }
}

/** Keep all Indonesian islands inside the short edge at rest. */
internal fun indonesiaCamera() = OrbitCamera(level=1.34)

internal fun orbitRouteCamera(points:List<Geo>,aspect:Double=1.0):OrbitCamera {
    if(points.isEmpty())return OrbitCamera()
    val first=points.first().lon
    val s=points.minOf {it.lat}
    val n=points.maxOf {it.lat}
    val w=points.minOf {signedAngle(it.lon-first)}
    val e=points.maxOf {signedAngle(it.lon-first)}
    val p=Geo((s+n)/2,signedAngle(first+(e+w)/2))
    val span=EARTH*RAD*max((n-s)*min(1.0,aspect),(e-w)*cos(p.lat*RAD)/max(1.0,aspect))
    return OrbitCamera().panorama(p,max(3000.0,span*1.53))
}
