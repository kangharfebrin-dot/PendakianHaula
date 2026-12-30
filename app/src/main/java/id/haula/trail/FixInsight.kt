package id.haula.trail

import kotlin.math.*

/** Device motion is only evidence for stationary drift. We never integrate
 * acceleration as distance or synthesize a location from compass readings. */
internal class HandMotion {
    private var began=-1L
    private var last=-1L
    private var stirred=-1L
    private var turned=-1L
    private var gyro=-1L
    private var gravity=9.81
    fun clear() { began=-1; last=-1; stirred=-1; turned=-1; gyro=-1; gravity=9.81 }
    fun update(rotation:Boolean,x:Float,y:Float,z:Float,ms:Long) {
        val value=sqrt((x*x+y*y+z*z).toDouble())
        if (!value.isFinite()) return
        if (rotation) {
            if (value>.32) turned=ms
            gyro=ms
        } else {
            if (last<0 || ms-last !in 0..2500L) { began=ms; gravity=value }
            if (abs(value-gravity)>.55) stirred=ms
            last=ms
            gravity+=(value-gravity)*.12
        }
    }
    fun stationary(ms:Long)=last>=0 && ms-last in 0..2000 && ms-began>9000 &&
        (stirred<0 || ms-stirred>8000) && (turned<0 || ms-turned>8000)
    fun label(ms:Long) = when {
        last<0 || ms-last !in 0..2000 -> "Gerak HP tidak terbaca"
        else -> (if (stationary(ms)) "HP stabil" else "Gerak HP terpantau")+
            if (gyro>=0 && ms-gyro in 0..2000) " • giroskop aktif" else ""
    }
}

/** Only transient receiver measurements. These contain no location. */
data class FixReading(val error:Double,val used:Boolean,val gap:Boolean)
internal data class FixSummary(val median:Double,val used:Int,val gaps:Int,val trend:String)

internal fun List<FixReading>.summary():FixSummary? {
    if(isEmpty()) return null
    fun middle(samples:List<FixReading>):Double {
        val e=samples.map {it.error}.sorted()
        return (e[(e.size-1)/2]+e[e.size/2])/2
    }
    // Compare adjacent groups only. A gap, spike or discarded sample breaks
    // continuity. A single high accuracy value cannot establish a trend.
    val recent=takeLast(6)
    val trend=if(recent.size!=6 || recent.any {!it.used} || recent.drop(1).any {it.gap}) ""
    else {
        val previous=middle(recent.take(3))
        val current=middle(recent.takeLast(3))
        val change=max(3.0,previous*.25)
        when {
            current<=previous-change -> "Ketelitian membaik"
            current>=previous+change -> "Ketelitian menurun"
            else -> "Ketelitian relatif tetap"
        }
    }
    return FixSummary(middle(this),count {it.used},count {it.gap},trend)
}

internal fun List<Hike>.signalHistoryFor(h:Hike):List<Hike> =
    asSequence().filter { it.done && it.id!=h.id && (h.navigationId.isBlank() || it.navigationId==h.navigationId) }
        .take(20).toList()

data class FixInsight(
    val consistent:Int=0,
    val recovering:Boolean=false,
    val drift:Boolean=false,
    val motion:String="",
    val readings:List<FixReading> = emptyList(),
    val usable:Boolean=false,
    val strong:Boolean=false,
    val satellites:Int?=null,
    val visible:Int?=null,
) {
    fun label(fresh:Boolean)=when {
        !fresh -> "Posisi belum segar"
        drift -> "Kemungkinan posisi bergeser"
        recovering -> "Memeriksa ulang GPS"
        strong -> "Penerimaan stabil"
        usable -> "Penerimaan sedang"
        else -> "Ketelitian rendah"
    }
}

internal class FixWindow {
    private var last:Geo?=null
    private var previous=-1L
    private var sigma=0.0
    private var repeats=0
    private var hold=false
    private var received=-1L
    private var bars=emptyList<FixReading>()
    fun reset(recover:Boolean=false) { last=null;previous=-1;received=-1;repeats=0;hold=recover;bars=emptyList() }
    fun read(p:Geo,accuracy:Double,ms:Long,interval:Int,accepted:Boolean,quiet:Boolean,motion:String,
             used:Int?=null,visible:Int?=null):FixInsight {
        if (ms<0 || !p.valid() || !accuracy.isFinite() || accuracy<=0) {
            reset(true)
            return FixInsight(recovering=true,motion=motion)
        }
        if (ms<=received) {
            hold=true
            last=null
            repeats=0
            return FixInsight(recovering=true,motion=motion,readings=bars)
        }
        val timeout=max(24_000L,interval*3000L)
        val interrupted=received>=0 && ms-received>timeout
        received=ms
        val before=last
        val age=ms-previous
        val gap=previous>=0 && age !in 1..timeout
        val precise=accuracy in .01..24.0
        val delta=if (before!=null) distance(before,p) else 0.0
        val drift=quiet && !gap && before!=null && delta>max(6.0,accuracy*.55) &&
            delta<=max(25.0,(accuracy+sigma)*1.5)
        val consistent=before!=null && !gap && delta<=max(13.0,sigma+accuracy+age*.0038)
        if (gap || !accepted || !precise || drift || (before!=null && !consistent)) hold=true
        if (accepted && precise && !drift) {
            repeats=if (consistent) min(repeats+1,99) else 1
            if (repeats>=2) hold=false
            last=p
            previous=ms
            sigma=accuracy
        } else { last=null; repeats=0 }
        val usable=accepted && precise && !hold
        bars=bars.takeLast(23)+FixReading(accuracy,usable,interrupted)
        return FixInsight(repeats,hold,drift,motion,bars,usable,usable && repeats>=2 && accuracy<=12 &&
            (used==null || (used>=4 && (visible==null || used<=visible))),used,visible)
    }
}

/** Historical local cells. Count each trip only once and require at least
 * two readings for a bad visit. A blind gap cannot tell us its own location. */
internal data class WeakZone(val at:Geo,val bad:Int,val visits:Int)
internal class SignalAtlas {
    private val cells=hashMapOf<Long,IntArray>()
    fun add(samples: List<Sample>) {
        val seen=mutableMapOf<Long,IntArray>()
        for (s in samples) {
            if (s.reason!="" && s.reason!="Diam" && s.reason!="Akurasi rendah") continue
            if (s.accuracy !in .01..90.0 || !s.geo().valid()) continue
            val x=floor(s.lon*1000).toInt()
            val y=floor(s.lat*1000).toInt()
            val key=(x.toLong() shl 32) or (y.toLong() and 0xffffffffL)
            if (key !in seen && seen.size>=5000) continue
            val hit=seen.getOrPut(key) { IntArray(2) }
            hit[0]++
            if (s.accuracy>25) hit[1]++
        }
        for ((key,a) in seen) {
            if (key !in cells && cells.size>=35000) continue
            val hit=cells.getOrPut(key) { IntArray(2) }
            hit[0]++
            if (a[1]>=2 && a[1]*2>=a[0]) hit[1]++
        }
    }
    fun result():List<WeakZone> = cells.mapNotNull { (key,a)->
        if (a[1]<2) null else WeakZone(Geo((key.toInt()+.5)/1000,((key shr 32).toInt()+.5)/1000),a[1],a[0])
    }.sortedByDescending { it.bad }.take(800)
}
internal fun vibrationForAlert(id:Int): LongArray=when (id) {
    78 -> longArrayOf(0,320,155,320,155,320)
    85,87 -> longArrayOf(0,430)
    89 -> longArrayOf(0,100,115,100)
    else -> longArrayOf(0,220,180,220)
}
