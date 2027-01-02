package id.haula.trail

import kotlin.math.*

/** A small displacement can be a good position for guidance without being
 * another vertex in the recording. Raw samples retain their original coordinates. */
internal const val SMALL_MOVE="Gerak kecil"
internal const val HELD_POSITION="Posisi berulang saat bergerak"
internal fun usableObservation(reason:String?) = reason.isNullOrEmpty() || reason=="Diam" || reason==SMALL_MOVE

internal data class FixDecision(val reason:String?, val pace:Double, val derived:Boolean=false) {
    val live get()=usableObservation(reason)
}

/** Run after basic validity checks, before adding a point to the odometer.
 * Keep evidence per recording. Never snap to a trail, interpolate a new fix
 * or use the smoothed display marker as an input. */
internal class TrailPrecision {
    private var stamp=-1L
    private var previousRate:Double?=null
    private var predicted=0.0
    private var metered=false
    private var idle=0
    private var firstBeyond:Geo?=null
    private var candidateAt=-1L
    private var oldAccuracy=0.0
    private var walkingRate:Double?=null
    private var lastHead:Geo?=null
    private var lastHeadTime=0L
    private var warmingSince=-1L
    private var preceding:Geo?=null
    private var repeatMotionAt=-1L
    private var held=false

    fun reset() {
        stamp=-1L; previousRate=null; predicted=0.0; metered=false
        firstBeyond=null; candidateAt=-1L; idle=0; oldAccuracy=0.0
        walkingRate=null; lastHead=null;lastHeadTime=0L;warmingSince=-1L;preceding=null
        repeatMotionAt=-1L;held=false
    }

    fun read(last:Geo?,p:Geo,now:Long,accuracy:Double,period:Int,steps:StepState,
             speed:Double?,speedError:Double?):FixDecision {
        val basic=filterFix(last,p,accuracy,period,steps)
        if(!usableObservation(basic)) return FixDecision(basic,0.0)
        val rate=speed?.takeIf { it in 0.0..14.0 && (speedError==null || speedError in 0.0..1.4) }
        val precise=rate?.takeIf { it>.16 && speedError!=null && speedError in 0.0..max(.38,it*.46) }
        if(last==null || p.start) {
            // A cold receiver can be moving very fast for a second while its
            // uncertainty collapses. Save that raw observation for inspection,
            // without basing an entire segment on it. Never block indefinitely.
            val age=if(warmingSince<0) 0L else now-warmingSince
            // When the first fix is wider than two ordinary walking
            // thresholds and has no reliable speed, allow a second reading.
            // This also works on receivers without a speed accuracy field.
            val needsSecond=last==null && warmingSince<0 && accuracy>6 &&
                (rate==null || speedError==null || speedError>.6)
            if(age in 0L..3999L && (needsSecond || accuracy>20 || (accuracy>5 && (rate ?: 0.0)>2.4) ||
                (warmingSince>=0 && (rate ?: 0.0)>1.7 && age<3000))) {
                if(warmingSince<0) warmingSince=now
                return FixDecision("Menstabilkan GPS",0.0)
            }
        }
        // Several providers report exact zero speed even while slowly
        // changing position. Treat a zero without motion evidence as unknown.
        val stopped=steps==StepState.STILL
        val moving=steps==StepState.STEPPING || (precise!=null && precise>.32)
        val dt=if(stamp<0) 0.0 else (now-stamp)*.001
        if(last==null || p.start || dt<=0 || dt>max(24,period*3)) {
            reset()
            preceding=p
            stamp=now; previousRate=precise; metered=precise!=null; oldAccuracy=accuracy
            if(basic==null) { lastHead=p;lastHeadTime=now }
            return FixDecision(basic,if(stopped) 0.0 else rate ?: 0.0)
        }
        // A provider can keep reporting the same coordinate with fresh
        // timestamps. Only independent motion (or reliable sustained speed)
        // makes this suspect. A rest by itself does not invalidate a fix.
        val repeated=p.lat==preceding?.lat && p.lon==preceding?.lon
        if(!repeated) { repeatMotionAt=-1L;held=false }
        else if(steps==StepState.STEPPING || (precise!=null && precise>.55 && !stopped)) {
            if(repeatMotionAt<0) repeatMotionAt=now
            if(now-repeatMotionAt>=max(15_000L,period*2000L)) held=true
        } else repeatMotionAt=-1L
        if(held) {
            stamp=now; predicted=0.0; metered=false; previousRate=null
            return FixDecision(HELD_POSITION,0.0)
        }
        val before=previousRate
        if(precise!=null && before!=null && metered) {
            predicted+=dt*(precise+before)*.5
        } else metered=false
        previousRate=precise
        stamp=now
        val d=distance(last,p)
        val elapsed=if(lastHead?.time==last.time) (now-lastHeadTime)*.001 else (p.time-last.time)*.001
        val noise=hypot(accuracy,oldAccuracy).coerceIn(2.0,36.0)
        val prior=preceding
        preceding=p
        val confirmed=if(stopped && prior!=null && d>=max(4.0,noise*1.2)) {
            val beforeD=distance(prior,last)
            val local=distance(prior,p)
            beforeD>=max(1.8,noise*.6) && d>=beforeD*.94 &&
                local<=max(6.0,dt*1.85+accuracy) && local+beforeD<=d+max(noise*.9,2.5)
        } else false
        val limit=when {
            confirmed -> max(4.0,noise*1.2)
            stopped -> max(8.0,noise*1.35)
            metered && moving -> max(2.6,min(10.0,noise*.62))
            steps==StepState.STEPPING -> max(3.0,min(12.0,noise*.72))
            idle>=3 -> max(4.5,min(28.0,noise*1.23))
            else -> max(3.0,min(22.0,noise*.88))
        }
        // A single point that is far outside the speed and uncertainty
        // envelope after a pause cannot prove a relocation.
        val waiting=firstBeyond
        val close=waiting!=null && now-candidateAt in 1L..max(12_000L,period*2500L) &&
            distance(waiting,p)<=max(5.0,noise*.8+(now-candidateAt)*.002)
        val suspect=(metered && d>max(10.0,predicted*1.6+noise*1.25)) ||
            (idle>=3 && d>max(22.0,dt*3.0+noise*1.2)) ||
            (!moving && d>max(23.0,elapsed*4.7+noise))
        if(suspect && !close) {
            firstBeyond=p;candidateAt=now
            return FixDecision("Lonjakan GPS",0.0)
        }
        firstBeyond=null
        val under=(basic=="Diam" && !confirmed) || d<limit
        val tooEarly=metered && d>max(1.0,predicted)*1.13+min(2.4,noise*.19)
        if(under || (tooEarly && !close) || (stopped && metered && predicted<limit && !close)) {
            idle=if(moving) 0 else min(32,idle+1)
            if(idle>=3) walkingRate=null
            if(stopped && idle>=2) predicted=0.0
            val small=(moving || (rate!=null && rate>.32)) && !stopped
            return FixDecision(if(small) SMALL_MOVE else "Diam",
                if(small) rate ?: walkingRate ?: 0.0 else 0.0, small && rate==null && walkingRate!=null)
        }
        val derived=(d/max(.5,elapsed)).takeIf { elapsed<=max(30,period*2) && it in .10..5.5 && !stopped }
        val estimate=if(derived!=null) (walkingRate?.let { it*.4+derived*.6 } ?: derived) else null
        walkingRate=estimate
        predicted=if(metered && !stopped) (predicted-d).coerceIn(-2.0,1.5) else 0.0
        metered=precise!=null
        oldAccuracy=accuracy
        lastHead=p;lastHeadTime=now
        idle=0
        return FixDecision(null,if(stopped) 0.0 else rate ?: estimate ?: 0.0,rate==null && estimate!=null)
    }
}

internal fun separateAfterGap(last:Geo?,point:Geo,age:Long,period:Int,accuracy:Double):Boolean {
    if(last==null || age<=max(180_000L,period*6000L) || accuracy !in .01..48.0) return false
    return distance(last,point)>max(25.0,accuracy*1.75)
}

/** State for the vertical profile of accepted points. MSL stays available
 * in rawAltitude. A terrain replacement always carries the estimated flag. */
internal class TrailHeight {
    private var previous:Double?=null
    private var ground:Double?=null
    private var previousMeasured=false
    private var slope=0.0
    private var uncertain=0
    private var point:Geo?=null

    fun reset() {
        previous=null;ground=null;point=null;previousMeasured=false
        slope=0.0;uncertain=0
    }
    fun read(p:Geo,barometer:Double?,terrain:Double?,verticalError:Double?,
             prior:Geo?=null):Geo {
        if(p.start) reset()
        val fallback=prior.takeUnless { p.start }
        val z0=previous ?: fallback?.ele
        val last=point ?: fallback
        val d=if(last==null) 0.0 else distance(last,p)
        val good=verticalError==null || verticalError in .01..40.0
        val high=verticalError!=null && verticalError in .01..12.0
        val baro=barometer?.takeIf { it in -1500.0..12000.0 }
        val gps=p.ele?.takeIf { good && it in -1500.0..12000.0 }
        val dem=terrain?.takeIf { it in -500.0..10000.0 }
        val dz=ground?.let { a->dem?.let { it-a } }
        val reset=last==null || d>100 || p.time-last.time !in 1L..120_000L
        val source=baro ?: gps
        val isDem=source==null && dem!=null
        val h=when {
            source==null && dem==null -> null
            z0==null || reset -> source ?: dem
            baro!=null -> baro
            gps==null -> {
                val height=dem ?: return p.copy(ele=null)
                val correction=if(dz!=null && uncertain<6) z0+dz.coerceIn(-.95*d,.95*d) else height
                correction+(height-correction).coerceIn(-1.5,1.5)
            }
            else -> {
                // Resist alternating vertical errors. Follow a sustained climb
                // without fitting instantaneous GPS noise to the terrain model.
                val bound=d.coerceIn(3.0,38.0)
                val predicted=z0+slope*d.coerceAtMost(25.0)
                val residual=gps-predicted
                val trust=when {
                    high -> .42
                    verticalError==null -> .31
                    verticalError<=22 -> .25
                    else -> .14
                }
                val limit=if(previousMeasured) 6.0+bound*.42 else 11.0+bound*.55
                val signal=residual.coerceIn(-limit,limit)
                val update=predicted+trust*signal
                slope=(slope*.72+(.12*signal/max(4.0,d))).coerceIn(-.72,.72)
                z0+(update-z0).coerceIn(-1.8-bound*.92,1.8+bound*.92)
            }
        }
        if(reset || source==null || baro!=null) slope=0.0
        uncertain=if(isDem) uncertain+1 else 0
        previousMeasured=source!=null
        previous=h
        ground=dem
        point=p
        return p.copy(ele=h,estimated=isDem)
    }
}

/** A short, time-weighted speed window. One-second cold-start shifts can
 * otherwise look faster than the steepest part of a climb. Keep the exact
 * between-point values available for inspection, and never span a pause. */
internal fun chartSpeed(pts:List<Geo>,raw:Boolean=false):List<Double?> {
    var first=0
    var length=0.0
    var stabilizing=true
    return List(pts.size) { i ->
        val p=pts[i]
        val prev=pts.getOrNull(i-1)
        val dt=if(prev==null) 0L else p.time-prev.time
        if(prev==null || p.start || dt<=0 || prev.time<=0L || (!raw && dt>60_000L)) {
            first=i; length=0.0; stabilizing=true
            null
        } else if(raw) distance(prev,p)*3600/dt
        else if(stabilizing && dt<4000L) {
            // Suppress only a short, isolated acquisition spike. A real
            // fast run shows continuing speed in the following observation.
            val next=pts.getOrNull(i+1)
            val step=distance(prev,p)
            val nextGap=if(next!=null) next.time-p.time else 0L
            if(next!=null && !next.start && nextGap in 1L..15_000L && step*1000/dt>3.0 &&
                distance(p,next)*1000/nextGap<step*250/dt) {
                first=i;length=0.0
            } else {
                length+=step
                stabilizing=false
            }
            null
        }
        else {
            stabilizing=false
            length+=distance(prev,p)
            while(first+1<i && p.time-pts[first+1].time>=8_000L) {
                length-=distance(pts[first],pts[first+1])
                first++
            }
            val span=p.time-pts[first].time
            if(span<4000L) null else length.coerceAtLeast(0.0)*3600/span
        }
    }
}

internal data class SampleTiming(val rawGap:Long?,val savedGap:Long?,val repeated:Int,val held:Long,val initialSpeed:Double?)
internal fun shortGap(ms:Long?):String = when {
    ms==null -> "—"
    ms>=60_000 -> "${ms/60000} mnt ${ms/1000%60} dtk"
    else -> num(ms*.001,if(ms%1000==0L)0 else 1)+" dtk"
}

/** Compare acquisition and storage in the same segment. User pauses and
 * segment restarts must not be counted as periods of missing reception. */
internal fun observationTiming(samples:List<Sample>):SampleTiming {
    var raw:Sample?=null
    var accepted:Sample?=null
    var lastSaved:Sample?=null
    var rawGap=0L
    var savedGap=0L
    var repeated=0
    var same=0L
    var held=0L
    var initial:Double?=null
    for(s in samples) {
        val p=raw
        if(s.start || p==null || s.time<=p.time || p.time<=0) {
            same=0L;accepted=null;lastSaved=null
        } else {
            val dt=s.time-p.time
            rawGap=max(rawGap,dt)
            if(s.lat==p.lat && s.lon==p.lon) {
                repeated++
                same+=dt
                held=max(held,same)
            } else same=0L
        }
        raw=s
        if(s.reason.isNotEmpty()) continue
        val prev=accepted
        if(prev!=null) {
            val dt=s.time-prev.time
            savedGap=max(savedGap,dt)
            if(lastSaved==null && dt in 1L..3999L) {
                val shift=distance(s.geo(),prev.geo())
                val rate=shift*3600/dt
                if(rate>9 && shift<=max(4.0,1.5*hypot(s.accuracy,prev.accuracy)))
                    initial=max(initial ?: 0.0,rate)
            }
        }
        lastSaved=prev;accepted=s
    }
    return SampleTiming(rawGap.takeIf { it>0 },savedGap.takeIf { it>0 },repeated,held,initial)
}
