package id.haula.trail

import kotlin.math.*

/** Orthographic projection of the near hemisphere. Drag, zoom and rotation
 * all operate around an actual surface coordinate. Distances are in metres. */
internal data class OrbitCamera(
    val lat:Double=-2.8,val lon:Double=118.0,val level:Double=0.0,val roll:Double=0.0,val pitch:Double=0.0
) {
    val center get()=Geo(lat,lon)
    // Ease into the oblique lens only on a regional view. The global disc
    // and the date line remain orthographic at every saved orientation.
    val lean=pitch.coerceIn(0.0,56.0)*((level-4.25)/1.6).coerceIn(0.0,1.0)
    val squeeze=cos(lean*RAD)
    val skew=.18*sin(lean*RAD)
    val heightKm get()=shortSide()*.001*squeeze/(2*tan(32*RAD))
    fun fit(p:Geo,z:Double,angle:Double=roll)=OrbitCamera(p.lat.coerceIn(-89.9999,89.9999),
        signedAngle(p.lon),z.coerceIn(0.0,14.0),signedAngle(angle),pitch.coerceIn(0.0,56.0))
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
        val undo=1.0/(updated.squeeze+(y+dy)*updated.skew).coerceAtLeast(.1)
        val xx=(x+dx)*updated.squeeze*undo
        val yy=(y+dy)*undo
        val u=(xx*c+yy*s)/r
        val v=(yy*c-xx*s)/r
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
    /** A local orbit keeps the chosen point just above centre. Using the
     * original geographic anchor on every frame prevents cumulative drift. */
    fun orbit(seconds:Double):OrbitCamera {
        if (!seconds.isFinite() || seconds<=0.0) return this
        val r=(seconds/1.2).coerceAtMost(1.0)
        val phase=seconds*9.0
        return move(0.0,0.0,0.0,-.115*r*r*(3.0-2.0*r),1.0,phase%360)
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
        return fit(v,zoom,roll+signedAngle(target.roll-roll)*t).copy(pitch=pitch+(target.pitch-pitch)*t)
    }
}

internal class OrbitProjection(val pose:OrbitCamera,short:Double) {
    private val sl=sin(pose.lat*RAD)
    private val cl=cos(pose.lat*RAD)
    val cr=cos(pose.roll*RAD)
    val sr=sin(pose.roll*RAD)
    val radius=pose.radius(short)
    private val skew=pose.skew*pose.radius(1.0)
    fun locate(point:Geo,scratch:DoubleArray):Boolean {
        val dl=signedAngle(point.lon-pose.lon)*RAD
        val phi=point.lat*RAD
        val a=cos(phi)
        val b=sin(phi)
        val forward=a*cos(dl)
        if (forward*cl+b*sl < -1e-10)return false
        val u=a*sin(dl)
        val v=sl*forward-cl*b
        val down=u*sr+v*cr
        val denom=1.0-down*skew
        if(denom<=.05) return false
        scratch[0]=(u*cr-v*sr)*radius/denom
        scratch[1]=down*radius*pose.squeeze/denom
        return true
    }
    fun inverse(x:Double,y:Double,z:Double,p:DoubleArray) {
        val undo=1/(pose.squeeze+y*skew).coerceAtLeast(.05)
        val xx=x*pose.squeeze*undo
        val yy=y*undo
        val zz=if(skew==0.0) z else sqrt(max(0.0,1-xx*xx-yy*yy))
        val u=xx*cr+yy*sr
        val v=yy*cr-xx*sr
        p[0]=pose.lon+atan2(u,zz*cl+v*sl)/RAD
        p[1]=asin((zz*sl-v*cl).coerceIn(-1.0,1.0))/RAD
    }
    fun hit(dx:Double,dy:Double):Geo? {
        val x=dx/radius;val y=dy/radius
        val denom=pose.squeeze+y*skew
        if(denom<=.05)return null
        val t=1-(x*x*pose.squeeze*pose.squeeze+y*y)/(denom*denom)
        if(t< -1e-10 || !t.isFinite())return null
        val p=DoubleArray(2)
        inverse(x,y,sqrt(max(0.0,t)),p)
        return Geo(p[1],signedAngle(p[0]))
    }
}

/** Geographic chunks include the preceding endpoint so an edge crossing a viewport
 * is kept even when both endpoints lie outside it. No route is resampled. */
internal class OrbitBlocks(private val points:List<Geo>) {
    private val length=96
    private val boxes=Array((points.size+length-1)/length) { index->
        val bounds=doubleArrayOf(90.0,180.0,-90.0,-180.0)
        for(i in max(0,index*length-1) until min(points.size,(index+1)*length)) {
            val p=points[i]
            bounds[0]=min(bounds[0],p.lat);bounds[2]=max(bounds[2],p.lat)
            bounds[1]=min(bounds[1],p.lon);bounds[3]=max(bounds[3],p.lon)
        }
        bounds
    }
    fun visible(cam:OrbitCamera,w:Int,h:Int,emit:(Int,Int)->Unit) {
        val r=cam.radius(min(w,h).coerceAtLeast(1).toDouble())
        val a=hypot(w*.5,h*.5)/r*if(cam.lean>0) 3.2 else 1.0
        val lat=if(a>=1.0) 180.0 else asin(a)/RAD+.001
        val lon=if(abs(cam.lat)+lat>=89) 360.0 else lat/cos((abs(cam.lat)+lat)*RAD)
        var end=-1
        for ((i,b) in boxes.withIndex()) {
            if(b[0]>cam.lat+lat || b[2]<cam.lat-lat)continue
            if(b[3]-b[1]<180 && abs(signedAngle((b[1]+b[3])*.5-cam.lon))>lon+(b[3]-b[1])*.5)continue
            val low=i*length
            emit(if(end==low)low else max(0,low-1),min(points.size,low+length))
            end=low+length
        }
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
