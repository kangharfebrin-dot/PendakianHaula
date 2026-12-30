package id.haula.trail

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.*

internal data class Visit(val pin: Pin, val arrived: Long, val departed: Long, val count: Int) {
    val tentative get() = count < 2 || departed-arrived < 15000
    val key get() = pin.id+"@"+arrived
    fun corrected(times: Map<String,List<Long>>): Pair<Long,Long> {
        val pair=times[key]
        return if (pair?.size==2 && pair[0]>0 && pair[1]>=pair[0]) pair[0] to pair[1]
            else arrived to departed
    }
}

/** Derive visits from accepted and stationary measurements. Never count a rejected
 * spike, interpolate across a pause, or infer a departure from a distant fix. */
internal fun visits(samples:List<Sample>, pins:List<Pin>, check:()->Unit={}): List<Visit> {
    if (pins.isEmpty()) return emptyList()
    fun bin(x: Int,y: Int)=(x.toLong() shl 32) xor (y.toLong() and 0xffffffffL)
    fun cell(v: Double)=floor(v*500).toInt()
    val grid=pins.distinctBy { it.id }.groupBy { bin(cell(it.at.lon),cell(it.at.lat)) }
    val open=mutableMapOf<String,Visit>()
    val done=mutableListOf<Visit>()
    var previous=0L
    for ((i,s) in samples.withIndex()) {
        if (i%512==0) check()
        if (s.time<=0 || s.reason.isNotEmpty() && s.reason!="Diam" || s.accuracy !in .01..30.0) continue
        if (s.start || s.time-previous !in 0..120000L) { done.addAll(open.values);open.clear() }
        previous=s.time
        val at=s.geo()
        val iter=open.iterator()
        while(iter.hasNext()) {
            val (_,visit)=iter.next()
            if (distance(visit.pin.at,at)>55) { done+=visit; iter.remove() }
        }
        val x=cell(at.lon)
        val y=cell(at.lat)
        val n=ceil(.25/cos(at.lat*RAD)).toInt().coerceIn(1,4)
        for (u in x-n..x+n) for (v in y-1..y+1) {
            val nearby = grid[bin(u,v)] ?: continue
            for (pin in nearby) {
                val visited=open[pin.id]
                if (visited!=null) open[pin.id]=visited.copy(departed=s.time,count=visited.count+1)
                else if (distance(pin.at,at)<=30) open[pin.id]=Visit(pin,s.time,s.time,1)
            }
        }
    }
    done.addAll(open.values)
    return done.sortedBy { it.arrived }
}

internal data class WalkDay(val day: LocalDate, var meters: Double=0.0, var walkingMs: Long=0L,
    var fixes: Int=0, var gaps: Int=0)

internal fun dayLog(sessions: List<List<Geo>>,zone: ZoneId):List<WalkDay> {
    val days=sortedMapOf<LocalDate,WalkDay>()
    fun bucket(millis: Long):WalkDay {
        val d=Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
        return days.getOrPut(d) { WalkDay(d) }
    }
    for (points in sessions) {
        var last:Geo?=null
        for (p in points) {
            val prev=last
            last=p.takeIf { it.time>0 }
            if (p.time<=0) continue
            val row=bucket(p.time)
            row.fixes++
            val dt=p.time-(prev?.time ?: p.time)
            if (prev==null || p.start || dt !in 1..180000L) { row.gaps++;continue }
            val a=bucket(prev.time)
            val first=if (a==row) dt else
                (row.day.atStartOfDay(zone).toInstant().toEpochMilli()-prev.time).coerceIn(0L,dt)
            val length=distance(prev,p)
            a.meters+=length*first/dt
            a.walkingMs+=first
            if (first<dt) {
                row.meters+=length*(dt-first)/dt
                row.walkingMs+=dt-first
            }
        }
    }
    return days.values.toList()
}

/** Estimate a starting point for the existing manual scenario. Only time and
 * altitude supported walking windows contribute. Rest is a separate control. */
internal data class PaceHint(val level:Double, val climb:Int?,val descent:Double?,val rests:Int,
    val sessions:Int,val windows:Int)

internal class PaceStudy {
    private val signatures=hashSetOf<Triple<Long,Long,Int>>()
    private val flat=mutableListOf<Double>()
    private val up=mutableListOf<Pair<Double,Double>>()
    private val downhill=mutableListOf<Double>()
    private val rests=mutableListOf<Double>()
    private var sessions=0
    private fun count()=flat.size+up.size+downhill.size
    fun add(points:List<Geo>,activeMs:Long, movingMs:Long) {
        if (points.size<2 || !signatures.add(Triple(points.first().time,points.last().time,points.size))) return
        val before=count()
        var meters=0.0
        var start=points.first()
        for (i in 1 until points.size) {
            val end=points[i]
            val prev=points[i-1]
            val dt=end.time-prev.time
            if (end.start || prev.time<=0 || dt !in 1..90000L || prev.ele==null || end.ele==null) {
                start=end
                meters=0.0
                continue
            }
            val length=distance(prev,end)
            if (length*3600/dt > 12) { start=end;meters=0.0;continue }
            meters+=length
            if (meters<80) continue
            val speed=meters*3600/(end.time-start.time)
            val grade=(end.ele-(start.ele ?: end.ele))/meters
            if (speed in .5..8.0) when {
                abs(grade)<=.04 -> flat+=speed
                grade in .07..0.65 -> up+=speed to grade
                grade in -.65..-.07 -> downhill+=speed
            }
            start=end
            meters=0.0
        }
        if (before!=count()) {
            sessions++
            if (movingMs in 60000L..activeMs) rests+=60.0*(activeMs-movingMs)/movingMs
        }
    }

    fun hint(): PaceHint? {
        if (flat.size<4) return null
        fun List<Double>.middle()=sorted()[size/2]
        val base=flat.middle()
        val minutes=up.map { (v,g) -> (60.0/v-60/base)*.1/g }
        return PaceHint(base,minutes.takeIf { it.size>=3 }?.middle()?.roundToInt()?.coerceIn(0,25),
            downhill.takeIf { it.size>=3 }?.middle(), if (rests.isEmpty()) 0 else rests.middle().roundToInt().coerceIn(0,25),
            sessions,count())
    }
}

internal data class PaceCheck(val predicted:Long, val actual:Long, val trainedOn:Int)

// Keep a separate estimate for the newest eligible trip. A copied log with
// the same start and finish cannot become its own training example.
internal class PaceReview {
    private val total = PaceStudy()
    private val earlier = PaceStudy()
    private var trial:Hike? = null
    private var period: LongRange? = null
    fun add(h:Hike, points:List<Geo>) {
        if (!h.done || points.size<2) return
        total.add(points,h.activeTime,h.moving)
        val first=points.first().time
        val last=points.last().time
        if (first<=0 || first>=last) return
        if (trial==null && h.moving in 60000L..h.activeTime && h.length in 300.0..500000.0 &&
            h.up.isFinite() && h.up>=0 && points.all { it.ele!=null }) {
            trial=h
            period=first..last
        } else if (period?.let { last<it.first }==true) {
            earlier.add(points,h.activeTime,h.moving)
        }
    }

    fun result():Pair<PaceHint?,PaceCheck?> {
        val hint=total.hint()
        val h=trial ?: return hint to null
        val baseline=earlier.hint() ?: return hint to null
        if (h.up>=30.0 && baseline.climb==null) return hint to null
        val model=WalkPace(baseline.level.roundToInt().coerceIn(1,6).toDouble(),
            (((baseline.climb ?: 10)/5.0).roundToInt()*5).coerceIn(0,25),
            ((baseline.rests/5.0).roundToInt()*5).coerceIn(0,25))
        return hint to PaceCheck(model.total(h.length,h.up), (h.activeTime/60000.0).roundToLong(), baseline.sessions)
    }
}

/** Two independent clocks. Distance is unknown during a gap unless pauses
 * are skipped. Isolated vertices can be selected at their exact timestamp. */
internal class RelativeLog(val points:List<Geo>, includePauses:Boolean) {
    val path: List<Geo>
    val elapsed=LongArray(points.size)
    private val length=DoubleArray(points.size)
    private val gaps=BooleanArray(points.size)
    val duration get()=elapsed.lastOrNull() ?: 0L
    val valid:Boolean
    init {
        var usable=points.isNotEmpty() && points.first().time>0
        var cuts: MutableList<Geo>? = null
        for (i in 1 until points.size) {
            val p=points[i]
            val dt=p.time-points[i-1].time
            if (dt<0 || p.time<=0) usable=false
            gaps[i]=p.start || dt>180000
            elapsed[i]=elapsed[i-1]+if (gaps[i]&&!includePauses) 0 else dt
            if (gaps[i] && !p.start) {
                if (cuts == null) cuts = points.toMutableList()
                cuts[i] = p.copy(start = true)
            }
            length[i]=length[i-1]+if (gaps[i]) 0.0 else distance(points[i-1],p)
        }
        path = cuts ?: points
        valid=usable && duration>0L
    }
    // Rightmost knot at the requested time. Collapsed pauses jump to
    // their exit and no point is interpolated across a gap.
    private fun knot(time: Long): Int {
        if (!valid || time<0) return -1
        if (time>=duration) return points.lastIndex
        var a=0
        var b=elapsed.lastIndex
        while (a+1<b) {
            val m=(a+b) ushr 1
            if (elapsed[m]<=time) a=m else b=m
        }
        return if (elapsed[a]!=time && gaps[b]) -1 else a
    }
    private fun fraction(i: Int, time: Long) =
        (time-elapsed[i]).toDouble() / (elapsed[i+1]-elapsed[i])
    fun meters(time:Long):Double? {
        val i = knot(time)
        if (i < 0) return null
        if (time == elapsed[i] || i == points.lastIndex) return length[i]
        return length[i]+(length[i+1]-length[i])*fraction(i,time)
    }
    fun at(time: Long): Geo? {
        val i = knot(time)
        if (i < 0) return null
        val a = points[i]
        if (time == elapsed[i] || i == points.lastIndex) return a
        val b = points[i+1]
        val f = fraction(i,time)
        val delta = (b.lon-a.lon+540.0)%360.0-180.0
        return Geo(a.lat+(b.lat-a.lat)*f,(a.lon+delta*f+540.0)%360.0-180.0)
    }
}
