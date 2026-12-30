package id.haula.trail

import kotlin.math.*
// One vote per trip and terrain band. A high sampling rate must never
// count as several independent observations.
internal val gradeLabels=listOf("Turun","Landai","Menanjak","Terjal")
internal fun List<Double>.mid():Double {
    val s=sorted()
    return (s[s.lastIndex/2]+s[s.size/2])/2
}

internal val Hike.knownLoad:Double?
    get() = load.takeIf { it>0 && packed.none { g-> !g.worn && (!g.grams.isFinite() || g.grams<=0) } }

internal data class TerrainPace(val hike:Hike,val values:Map<Int,Double>,val pauses:Double?,val windows:Int)
internal data class PaceRange(val fast:Double,val typical:Double,val slow:Double,val trips:Int,val matched:Boolean)
internal data class SlowArea(val at:Geo,val count:Int,val pace:Double)
internal data class SegmentTime(val part:RoutePart,val minutes:PaceRange?)
data class VisitCell(val at:Geo,val count:Int)

private fun bin(at:Geo,n:Double) = (floor(at.lat*n).toLong() shl 32) xor (floor(at.lon*n).toLong() and 0xffffffffL)

internal class TrailHabits {
    private val signatures=HashSet<Triple<Long,Long,Int>>()
    val trips=mutableListOf<TerrainPace>()
    private class Bucket(val at:Geo,var last:Int=0,var count:Int=0)
    private val cells=HashMap<Long,Bucket>()
    private val slow=HashMap<Long,Pair<Geo,MutableList<Double>>>()
    private val loaded=HashSet<String>()
    val sessions get()=loaded.size
    var truncated=false
        private set

    fun add(h:Hike,points:List<Geo>,check:()->Unit={}) {
        if (!h.done || h.id in loaded || points.isEmpty()) return
        if (points.first().time>0 && !signatures.add(Triple(points.first().time,points.last().time,points.size))) return
        loaded+=h.id
        val windows=Array(4) { ArrayList<Double>() }
        val spots=ArrayList<Triple<Geo,Int,Double>>()
        var first=points.first()
        var meters=0.0
        for (i in points.indices) {
            if (i%256==0) check()
            val p=points[i]
            if (p.valid()) {
                val key=bin(p,2000.0)
                val c=cells[key] ?: if (cells.size>=16000) { truncated=true; null }
                    else Bucket(p).also { cells[key]=it }
                if (c!=null && c.last!=sessions) { c.count++; c.last=sessions }
            }
            if (i==0) continue
            val prev=points[i-1]
            val dt=p.time-prev.time
            val delta=distance(prev,p)
            if (p.start || prev.time<=0L || dt !in 1..90000L || prev.ele==null || p.ele==null ||
                !p.valid() || !prev.valid() || delta*3600/dt>12) {
                first=p
                meters=0.0
                continue
            }
            meters+=delta
            if (meters<100.0) continue
            val gradient=(p.ele-(first.ele ?: p.ele))/meters
            val speed=meters*3600/(p.time-first.time)
            if (first.ele!=null && abs(gradient)<=.65 && speed in .3..9.0) {
                val band=gradeBand(gradient)
                val pace=60/speed
                windows[band]+=pace
                if (spots.size<5000) spots+=Triple(p,band,pace)
            }
            meters=0.0
            first=p
        }
        val typical=(0..3).filter { windows[it].isNotEmpty() }.associateWith { windows[it].mid() }
        val pauses=if (h.moving in 300000L..h.activeTime) 60.0*(h.activeTime-h.moving)/h.moving else null
        if (typical.isNotEmpty()) trips+=TerrainPace(h,typical,pauses,windows.sumOf { it.size })
        val marked=HashSet<Long>()
        for ((at,band,pace) in spots) {
            if (windows[band].size<3 || pace < 1.25*typical.getValue(band)) continue
            val key=bin(at,800.0)
            if (!marked.add(key) || slow.size>=8000 && key !in slow) continue
            slow.getOrPut(key) { at to mutableListOf() }.second+=pace
        }
    }
    fun heat()=cells.values.map { VisitCell(it.at,it.count) }.sortedBy {it.count}
    fun slower()=slow.values.filter {it.second.size>=2}.map {SlowArea(it.first,it.second.size,it.second.mid())}
        .sortedWith(compareByDescending<SlowArea> { it.count }.thenByDescending { it.pace })
    fun rest()=trips.mapNotNull { it.pauses }.takeIf { it.isNotEmpty() }?.mid()
    fun pace(band:Int,load:Double?=null):PaceRange? {
        val group=trips.filter { band in it.values }
        if (group.size<2) return null
        val similar=group.filter { it.hike.knownLoad?.let { kg ->load!=null && abs(kg-load)<=2500 }==true }
        val matched=similar.size>=2
        val times=(if (matched) similar else group).map {it.values.getValue(band)}.sorted()
        return PaceRange(times[(times.lastIndex*.2).toInt()],times.mid(),
            times[ceil(times.lastIndex*.8).toInt()],times.size,matched)
    }

    // Inspect 100 m slices, keeping GPX breaks separate. Do not quote a
    // personal ETA for an unknown slope or one with no matching history.
    fun timing(route:RouteIndex,part:RoutePart,load:Double?):PaceRange? {
        if (part.length<=0 || part.length>50000 || part.end.segment!=part.start.segment) return null
        val bandRates=(0..3).map {pace(it,load)}
        var a=part.start
        var fastest=0.0
        var typical=0.0
        var slowest=0.0
        var count=Int.MAX_VALUE
        var matched=true
        val steps=ceil(part.length/100.0).toInt().coerceAtLeast(1)
        for (n in 1..steps) {
            val b=if (n==steps) part.end else route.at(part.start.along+part.length*n/steps,a.segment)
            val km=(b.along-a.along)/1000
            val ratio=((b.at.ele ?: return null)-(a.at.ele ?: return null))/(km*1000)
            if (!ratio.isFinite() || abs(ratio)>.65) return null
            val p=bandRates[gradeBand(ratio)] ?: return null
            fastest+=p.fast*km
            typical+=p.typical*km
            slowest+=p.slow*km
            count=min(count,p.trips)
            matched=matched && p.matched
            a=b
        }
        return PaceRange(fastest,typical,slowest,count,matched)
    }
}

internal data class CompanionMark(val at:Geo,val difference:Double)

internal fun RelativeLog.companion(elapsed:Long,walked:Double):CompanionMark? {
    if (!valid || elapsed !in 0..duration || !walked.isFinite()) return null
    val at=at(elapsed) ?: return null
    return CompanionMark(at,walked-(meters(elapsed) ?: return null))
}

internal val Hike.observedPlanDelta:Long?
    get()=if (!done || plannedMinutes<=0 || activeTime<=0) null else (activeTime/60000.0).roundToLong()-plannedMinutes
