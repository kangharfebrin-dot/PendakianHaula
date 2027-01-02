package id.haula.trail

import kotlin.math.*
import java.time.LocalDate
import java.time.ZoneId

internal data class SunRay(val bearing:Double,val elevation:Double)
internal fun sunAt(at: Geo, day: LocalDate, minute:Int, zone: ZoneId):SunRay {
    val moment=day.atStartOfDay().plusMinutes(minute.toLong()).atZone(zone)
    val g=2*PI/day.lengthOfYear()*(day.dayOfYear-1+(minute-720.0)/1440.0)
    val eq=229.18*(.000075+.001868*cos(g)-.032077*sin(g)-.014615*cos(2*g)-.040849*sin(2*g))
    val dec=.006918-.399912*cos(g)+.070257*sin(g)-.006758*cos(2*g)+
        .000907*sin(2*g)-.002697*cos(3*g)+.00148*sin(3*g)
    val ha=((minute+eq+4*at.lon-moment.offset.totalSeconds/60.0)/4.0-180)*RAD
    val lat=at.lat*RAD
    val up=(sin(dec)*sin(lat)+cos(dec)*cos(lat)*cos(ha)).coerceIn(-1.0,1.0)
    val east=-cos(dec)*sin(ha)
    val north=cos(lat)*sin(dec)-sin(lat)*cos(dec)*cos(ha)
    return SunRay(azimuth(atan2(east,north)/RAD),asin(up)/RAD)
}

internal enum class Sight(val text:String) {
    OPEN("Tidak terhalang pada sampel"), RIDGE("Terhalang medan"), CLOSE("Dekat garis pandang"),
    MISSING("Data tidak cukup"), DARK("Matahari di bawah horizon")
}
internal data class SightCheck(val status:Sight,val at:Geo?=null,val gap:Double?=null)

/** Height above a straight chord, corrected for earth curvature. No atmospheric
 * refraction, canopy, buildings or invented terrain across missing samples. */
internal fun sightCheck(from:Geo,to:Geo,read:(Geo)->Double?):SightCheck {
    val unknown=SightCheck(Sight.MISSING)
    val span=distance(from,to)
    if (!span.isFinite() || span !in 60.0..100000.0) return unknown
    val eye=(read(from) ?: return unknown)+1.7
    val summit=to.ele ?: read(to) ?: return unknown
    val angle=bearing(from,to)
    val steps=ceil(span/30).toInt().coerceIn(4,3600)
    var near=Double.POSITIVE_INFINITY
    var chosen:Geo?=null
    var missing=false
    for (i in 1 until steps) {
        val t=i.toDouble()/steps
        val p=projectPoint(from,angle,t*span) ?: return unknown
        val z=read(p)
        if (z==null || !z.isFinite()) { missing=true;continue }
        val gap=eye+(summit-eye)*t-z-t*(1-t)*span*span/(2*EARTH)
        if (gap<near) { near=gap;chosen=p }
    }
    if (chosen==null) return unknown
    val state=when {
        near < -6 -> Sight.RIDGE
        missing -> return unknown
        near < 3 -> Sight.CLOSE
        else -> Sight.OPEN
    }
    return SightCheck(state,chosen,near)
}

internal fun terrainSun(origin:Geo,sun:SunRay,read:(Geo)->Double?):SightCheck {
    if (sun.elevation<=0) return SightCheck(Sight.DARK)
    val base=read(origin) ?: return SightCheck(Sight.MISSING)
    val rise=tan(sun.elevation*RAD)
    var run=30.0
    var unknown=false
    while (run<=15000) {
        val expected=base+1.7+rise*run+run*run/(2*EARTH)
        if (expected>9000.0) break
        val p=projectPoint(origin,sun.bearing,run) ?: return SightCheck(Sight.MISSING)
        val h=read(p)
        if (h==null) unknown=true
        else if (h>expected) return SightCheck(Sight.RIDGE,p,expected-h)
        run+=max(30.0,run*.045)
    }
    return SightCheck(if(unknown) Sight.MISSING else Sight.OPEN)
}

internal fun crossProfile(at:Geo,heading:Double,width:Int,read:(Geo)->Double?):List<Geo?> {
    val half=width.coerceIn(100,2000)/2.0
    return (-20..20).map { j ->
        val p=if (j==0) at else projectPoint(at,azimuth(heading+(if (j<0) -90 else 90)),half*abs(j)/20)
        p?.let { position -> read(position)?.let { h->position.copy(ele=h,estimated=true) } }
    }
}

internal data class TourCamera(val angle:Float,val tilt:Float,val zoom:Float,val walking:Boolean)
internal fun RouteIndex.tour(sample: RouteSample,mode:Int,zoom:Float,reverse:Boolean=false,summit:Geo?=null):TourCamera? {
    if (!followView(mode)) return null
    if (mode==4) return TourCamera(0f,77f,(zoom*1.55f).coerceIn(.8f,8f),false)
    val walk=mode==2
    val offset=if (walk) 9.0 else (if(mode==3) 110.0 else 64.0)/sqrt(zoom.coerceIn(.6f,6f))
    val before=ahead(sample,!reverse,offset)
    val after=ahead(sample,reverse,offset*1.6)
    val span=distance(before.at,after.at)
    val direction=if (span>2) bearing(before.at,after.at) else marker(sample,null,reverse).heading ?: 0.0
    val grade=if(reverse) RoutePart(after,before).grade?.let { -it } else RoutePart(before,after).grade
    val incline=grade?.let{ atan(it/100.0)/RAD }?.coerceIn(-28.0,28.0) ?: 0.0
    if (walk) return TourCamera((-direction).toFloat(),(4.0-incline).toFloat(),zoom,true)
    val curve=if (span<3) 1.0 else (1-span/abs(after.along-before.along).coerceAtLeast(1.0)).coerceIn(0.0,1.0)
    if(mode>=6) {
        val peak=summit ?: points.getOrNull(highest)
        val aim=if(peak!=null && distance(peak,sample.at)>16.0) bearing(sample.at,peak) else direction
        val view=when(mode) {
            6 -> TourCamera(signedAngle(-direction+58*sin(sample.along/310.0)).toFloat(),(55+curve*10).toFloat(),zoom*1.35f,false)
            7 -> TourCamera(signedAngle(-direction).toFloat(),(18-incline*.44+curve*10).toFloat(),zoom*3.25f,false)
            8 -> TourCamera(signedAngle(-direction+90.0).toFloat(),25f,zoom*2.45f,false)
            else -> TourCamera(signedAngle(-aim).toFloat(),34f,zoom*1.36f,false)
        }
        return view.copy(zoom=view.zoom.coerceIn(.7f,8f),tilt=view.tilt.coerceIn(10f,78f))
    }
    if(mode==3) {
        val wave=sin(sample.along/195.0)
        return TourCamera(signedAngle(-direction+27*wave).toFloat(),(32+curve*17+5*wave-incline*.3).toFloat(),
            (zoom*(1.72+.38*wave-.33*curve)).toFloat().coerceIn(.8f,8f),false)
    }
    return TourCamera((-direction+12*sin(sample.along/300.0)).toFloat(),
        (28-incline*.38+curve*14).toFloat(),(zoom*(2.35-.5*curve)).toFloat().coerceIn(.8f,8f),false)
}

internal class TourSmoother {
    private var last:TourCamera?=null
    private val heading=BearingDamper()
    private var time=0L
    private var leg=-1
    fun advance(target:TourCamera?,segment:Int,stamp:Long,running:Boolean):TourCamera? {
        val prev=last
        val dt=(stamp-time)/1000000000.0
        val stable=target!=null && prev!=null && target.walking==prev.walking && leg==segment && dt in 0.0..1.0
        val next=if (stable && running) {
            val blend=(1-exp(-dt*if(target.walking) 5.0 else 3.0)).toFloat()
            val direction=heading.step(target.angle.toDouble(),dt,if(target.walking)72.0 else 95.0)
            target.copy(angle=signedAngle(direction ?: target.angle.toDouble()).toFloat(),
                tilt=prev.tilt+(target.tilt-prev.tilt)*blend,zoom=prev.zoom+(target.zoom-prev.zoom)*blend)
        } else {
            heading.reset()
            heading.step(target?.angle?.toDouble(),0.0)
            target
        }
        last=next;time=stamp;leg=segment
        return next
    }
}
