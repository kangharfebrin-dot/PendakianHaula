package id.haula.trail

import kotlin.math.*

/** Accept platform display ticks against an absolute deadline. Resetting the
 * deadline to 'now' on every tick would turn 60 on a 90 Hz screen into 45. */
internal class FrameGate {
    private var next = 0L
    private var last = Long.MIN_VALUE
    private var period = 0L
    fun allow(now: Long, intervalMs: Long): Boolean {
        val step = when (intervalMs) {
            16L -> 16_666_667L
            33L -> 33_333_333L
            else -> intervalMs.coerceIn(8,100) * 1_000_000L
        }
        if (now <= last) return false
        if (last == Long.MIN_VALUE || now-last > 3*step || step != period) {
            next = now
            period = step
        }
        // Test clocks and some panels round 16.67 ms to 16 ms. Coalesce
        // that small phase difference, but retain real fractional cadence.
        if (now < next && now-last >= step-900_000L) next=now
        if (now+400_000L < next) return false
        last=now
        do { next+=step } while (next<=now)
        return true
    }
}

internal data class TourProgress(
    val passed: Double, val length: Double, val gainLeft: Double?, val climbed: Double?,
    val descended: Double?, val slope: Double?, val direction: Double?,
) {
    val remaining get() = (length-passed).coerceAtLeast(0.0)
    val fraction get() = if(length>0) (passed/length).toFloat().coerceIn(0f,1f) else 0f
}

internal fun RouteIndex.progress(p:RouteSample, reverse:Boolean, range:RoutePart?): TourProgress {
    val a=range?.start ?: point(0.0)
    val b=range?.end ?: point(last)
    val here=when {
        p.index<a.index -> a
        p.index>b.index -> b
        else -> p
    }
    val section=around(here)
    val heading=if(section.length<1 || distance(section.start.at,section.end.at)<.25) null
        else if(reverse) bearing(section.end.at,section.start.at) else bearing(section.start.at,section.end.at)
    val sign=if(reverse) -1 else 1
    val up=if(reverse) b.down-here.down else here.up-a.up
    val down=if(reverse) b.up-here.up else here.down-a.down
    val left=if(reverse) here.down-a.down else b.up-here.up
    fun height(h:Double) = h.coerceAtLeast(0.0).takeIf { verticalKnown && elevationsKnown(a,b) }
    return TourProgress(if(reverse) b.along-here.along else here.along-a.along,
        b.along-a.along,height(left),height(up),height(down),slope(here)?.times(sign),heading)
}

internal fun RouteIndex.loopBetween(a: Double?, b: Double?): RoutePart? {
    if (a==null || b==null || !a.isFinite() || !b.isFinite() || a !in 0.0..last || b !in 0.0..last) return null
    val from = point(min(a,b))
    val to = point(max(a,b))
    return RoutePart(from,to).takeIf { it.length >= 1.0 && from.segment==to.segment }
}

/** Store 40 seconds of actual display time at 60 Hz. This works through
 * changing speeds, stationary waits, repeated stretches and reverse playback.
 * Only fractional indices are kept. Closing a player releases this memory. */
internal class TourHistory {
    private val stamps = LongArray(2500)
    private val positions = DoubleArray(stamps.size)
    private var next=0
    private var size=0
    private var elapsed=0L
    private var last:Long?=null
    fun reset() { size=0; next=0; elapsed=0; last=null }
    fun pause() { last=null }
    fun add(time: Long,index:Double) {
        last?.let { elapsed+=(time-it).coerceIn(0,500_000_000L) }
        last=time
        stamps[next]=elapsed
        positions[next]=index
        next=(next+1)%stamps.size
        size=min(size+1,stamps.size)
    }
    val canRewind get()=size>1
    fun ago(seconds:Int,rewind:Boolean=false):Double? {
        if (size==0) return null
        val target=elapsed-seconds*1_000_000_000L
        for(i in 1..size){
            val j=(next-i+stamps.size)%stamps.size
            if (stamps[j]<=target || i==size) {
                // A jump back keeps its prefix. Fresh playback branches from
                // here, so future samples must never reappear on a second jump.
                if (rewind) {
                    size-=i-1
                    next=(j+1)%stamps.size
                    elapsed=stamps[j]
                    last=null
                }
                return positions[j]
            }
        }
        return null
    }
}

/** Rate and acceleration limits are expressed per second, so they apply
 * equally to irregular frames. Never smooth across a segment break. */
internal class BearingDamper {
    private var heading: Double?=null
    private var speed=0.0
    fun reset(){heading=null;speed=0.0}
    fun step(goal:Double?,seconds:Double,maxRate:Double=96.0):Double? {
        val prev=heading
        if(goal==null) return prev
        if(prev==null || seconds>.35) {speed=0.0; heading=goal; return goal}
        val dt=seconds.coerceIn(.001,.12)
        val delta=signedAngle(goal-prev)
        val desired=(delta*6.0).coerceIn(-maxRate,maxRate)
        speed+=(desired-speed).coerceIn(-270*dt,270*dt)
        val turn=speed*dt
        heading=azimuth(prev+if(delta*turn>=0 && abs(turn)>=abs(delta)) delta else turn)
        return heading
    }
}

internal data class TourCue(val lead:Double,val factor:Double,val zoom:Double,val bend:Double,val nearPost:Boolean)

/** Sample in metres, within the same GPX leg. Slow down before the
 * turn and ease back out after it, rather than reacting to point count. */
internal fun RouteIndex.cue(p:RouteSample, backwards:Boolean, mps:Double,
    widthMeters:Double, post:Double?, fork:Double?): TourCue {
    val lead=(mps*1.4 + widthMeters*.05).coerceIn(8.0,84.0)
    val span=(lead*.55).coerceIn(6.0,32.0)
    val a=ahead(p,!backwards,span*.45)
    val b=ahead(p,backwards,span*.65)
    val c=ahead(p,backwards,span*2.0)
    val curve=if (distance(a.at,b.at)<1 || distance(b.at,c.at)<1) 0.0 else
        abs(signedAngle(bearing(b.at,c.at)-bearing(a.at,b.at)))/180
    val bend=((curve-.075)/.65).coerceIn(0.0,1.0)
    val dist=min(post?.let { abs(it-p.along) } ?: Double.MAX_VALUE,
        fork?.let { abs(it-p.along) } ?: Double.MAX_VALUE)
    val close=(1-dist/max(18.0,lead)).coerceIn(0.0,1.0)
    return TourCue(lead*(1-.46*bend),1-max(.60*bend,.65*close),.72*max(bend,close),bend,close>0)
}

internal fun listNearer(at:Double,a:Double?,b:Double?):Double? = when {
    a==null -> b
    b==null -> a
    abs(a-at)<=abs(b-at) -> a
    else -> b
}

internal fun closestFork(forks:List<TrailFork>, p:RouteSample):Double? {
    if(forks.isEmpty())return null
    var lo=0;var hi=forks.size
    while(lo<hi) {
        val mid=(lo+hi) ushr 1
        if(forks[mid].along<p.along)lo=mid+1 else hi=mid
    }
    val left=forks.getOrNull(lo-1)?.takeIf{it.leg==p.segment}
    val right=forks.getOrNull(lo)?.takeIf{it.leg==p.segment}
    return if(right==null || left!=null && p.along-left.along<right.along-p.along) left?.along else right.along
}
