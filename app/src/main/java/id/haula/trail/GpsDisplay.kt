package id.haula.trail

import kotlin.math.*

/** Immutable output for painting. Never passed to Course, recording or export. */
internal data class DotReading(val at:Geo,val jump:Boolean=false,val reflection:Boolean=false,val quiet:Boolean=false) {
    val warning: String? get()=when {
        reflection -> "Sinyal mungkin terpantul"
        jump -> "Lonjakan GPS • menunggu konfirmasi"
        else -> null
    }
}

/** Isotropic two-axis random-walk Kalman filter in local metres. Only the screen
 * marker and automatic camera may use this output. A relocation needs a second
 * agreeing observation. Never propagate a velocity across missing samples. */
internal class GpsDisplay {
    private var dot:DotReading?=null
    private var measured:Geo?=null
    private var stamp=-1L
    private var lastAccuracy=0.0
    private var variance=1.0
    private var pending:Geo?=null
    private var pendingAt=-1L
    private var held:DotReading?=null
    private var stable=0
    private var scatter=0.0
    private var strength:Float?=null

    fun clear(){ dot=null; measured=null; pending=null; pendingAt=-1L; held=null; stamp=-1L; stable=0; scatter=0.0; strength=null }
    fun observe(p:Geo,t:Long,accuracy:Double,speed:Double?,cn:Float?):DotReading {
        val old=dot
        val raw=measured
        if(!p.valid() || accuracy !in .01..48.0 || t<0L) { clear(); return DotReading(p) }
        if(old!=null && t<=stamp) return old
        if(t<=pendingAt && held!=null) return requireNotNull(held)
        val dt=(t-stamp)*.001
        val noise=max(1.0,accuracy*accuracy*.5)
        val fresh=old==null || raw==null || dt !in .001..20.0 || p.start
        val travel=raw?.let { distance(it,p) } ?: 0.0
        val challenge= !fresh && travel>max(16.0,1.15*(accuracy+lastAccuracy)+dt*6.0)
        val falling=cn!=null && (cn<23f || (strength?.minus(cn) ?: 0f)>6f)
        val previous=pending
        if(challenge && (previous==null || t-pendingAt>6000L ||
                distance(previous,p)>max(12.0,accuracy*1.35+(t-pendingAt)*.002))) {
            // Duplicates and consecutive unrelated spikes never corroborate a relocation.
            pending=p
            pendingAt=t
            return DotReading(requireNotNull(old).at,true,falling).also { held=it }
        }
        val reset=fresh || challenge || accuracy<lastAccuracy*.33
        val motion=speed?.takeIf { it in 0.0..55.0 }
        val close=travel<=max(2.0,accuracy*.42) && distance(old?.at ?: p,p)<=max(3.0,accuracy*.62)
        stable=if(!reset && close && (motion==null || motion<.38)) (stable+1).coerceAtMost(12) else 0
        scatter=if(stable>0) .8*scatter+.2*travel*travel else 0.0
        val still=stable>=4 && scatter<noise*.5
        val bounce= !reset && falling && (motion ?: 0.0)<.8 && travel>max(6.0,accuracy*.70+dt)
        val at=if(reset || old==null) {
            variance=noise
            p
        } else {
            val process=when {
                still->.25
                motion!=null && motion>=.55 -> max(1.5,motion*1.6)
                !close -> max(1.6,min(6.0,travel/max(.5,dt)))
                else->.95
            }
            val predicted=variance+(process*dt).pow(2)
            val k=predicted/(predicted+noise*if(bounce) 4.0 else 1.0)
            variance=(1.0-k)*predicted
            val gap=distance(old.at,p)
            // Always keep the normally smoothed dot within the uncertainty circle.
            val gain=max(k,1.0-min(accuracy*.85,12.0)/max(.01,gap))
            if(abs(old.at.lon-p.lon)>180) p else p.copy(lat=old.at.lat+(p.lat-old.at.lat)*gain,
                lon=old.at.lon+(p.lon-old.at.lon)*gain)
        }
        stamp=t; measured=p; strength=cn; pending=null; pendingAt=-1L; held=null; lastAccuracy=accuracy
        return DotReading(at,reflection=bounce,quiet=still).also { dot=it }
    }
}

internal class WalkingBearing {
    private var angle=Double.NaN
    private var last=0L
    fun read(degrees:Float?,speed:Double?,time:Long):Float? {
        if(degrees==null || !degrees.isFinite()) { angle=Double.NaN; return null }
        val gap=time-last
        val d=signedAngle(degrees-angle)
        val tau=when {
            abs(d)>28 -> 44.0
            speed!=null && speed in .0..1.0 -> 195.0
            else -> 94.0
        }
        angle=if(!angle.isFinite() || gap !in 0..1250) degrees.toDouble()
            else azimuth(angle+d*(1-exp(-gap/tau)))
        last=time
        return angle.toFloat()
    }
}

internal data class StepHint(val anchor:Geo,val at:Geo,val error:Double,val count:Int,val time:Long)

/** Bounded illustration only, visible after the latest fix has expired. */
internal class WalkSketch {
    private var start:Geo?=null
    private var since=-1L
    private var last=-1L
    private var accuracy=0.0
    private var speed:Double?=null
    private var lastStep=0L
    private var steps=0
    private var current:Geo?=null
    fun anchor(at:Geo?,t:Long,acc:Double?,mps:Double?) {
        if(at==null || acc==null || acc !in .01..16.0 || t<0L || !at.valid() || (mps ?: 0.0)>2.8) {
            current=null; start=null; since=-1L; lastStep=0L; return
        }
        if(t==since) return
        start=at; since=t; last=t; current=at; accuracy=acc; speed=mps; steps=0
    }
    fun move(time:Long,heading:Float?,now:Long) {
        val p=current ?: return
        if(time<=last || now-time !in 0..1500L) return
        if(heading==null || heading !in 0f..360f || time-since>25_000 || steps>=30) { current=null; return }
        if(lastStep!=0L && time-lastStep<255L) return
        val stride=if(speed!=null && speed!! in .4..2.5 && time-lastStep in 300..1200)
            (speed!!*(time-lastStep)*.001).coerceIn(.38,.88) else .65
        last=time; lastStep=time
        current=projectPoint(p,heading.toDouble(),stride)?.copy(estimated=true)
        steps++
    }
    fun expired(now:Long)=current==null || now-since !in 0L..25_000L
    fun hint(now:Long):StepHint? {
        val anchor=start ?: return null
        val at=current ?: return null
        if(now-since !in 3000L..25_000L || now-last !in 0..4500L || steps<2) return null
        return StepHint(anchor,at,accuracy+steps*.55+(now-since)*.00035,steps,since)
    }
}

/** Do not switch to a far leg solely from course angle. Report evidence for
 * selection and keep it separate from progress used by route alarms. */
internal fun Course.legEvidence(fix:Geo,from:Geo?,match:Match,accuracy:Double):Int {
    val other=match.alternative ?: return 0
    if(from==null || accuracy>15 || distance(from,fix) !in max(12.0,accuracy*1.4)..100.0) return 0
    val direction=bearing(from,fix)
    fun score(along:Double):Double? {
        val i=cumulative.binarySearch(along)
        var b=if(i<0) -i-1 else i
        if(b==0) b++
        if(b>points.lastIndex || points[b].start) return null
        var a=b-1
        while(a>0 && !points[a].start && along-cumulative[a]<6) a--
        while(b<points.lastIndex && !points[b+1].start && cumulative[b]-along<6) b++
        if(distance(points[a],points[b])<5) return null
        return cos((bearing(points[a],points[b])-direction)*RAD)
    }
    val selected=score(match.covered) ?: return 0
    val alternate=score(other) ?: return 0
    return when {
        selected>.62 && alternate<-.45 -> 1
        alternate>.62 && selected<-.45 -> -1
        else -> 0
    }
}

internal fun railEvidence(previous:Int,offset:Double,limit:Double,accuracy:Double):Int {
    if(accuracy !in .01..48.0 || !offset.isFinite()) return 0
    // Two confirmations for clear deviations, three at the edge of a weak fix.
    if(previous>=2 && offset>limit+accuracy*.5) return 2
    if(offset<=limit+accuracy) return 0
    if(previous==1) return 2
    if(previous==0 && accuracy>=23 && offset<limit+accuracy*1.75) return -1
    return 1
}
