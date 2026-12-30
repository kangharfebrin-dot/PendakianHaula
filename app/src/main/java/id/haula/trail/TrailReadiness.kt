package id.haula.trail

import kotlin.math.*
import java.time.LocalDate

internal val siteConditions = listOf("Air mengalir", "Kering", "Akses terbuka", "Akses tertutup", "Belum pasti")
internal fun SiteVisit.validOn(day:String) = status in siteConditions && date<=day &&
    runCatching { LocalDate.parse(date).toString()==date }.getOrDefault(false)

internal fun Pin.lastVisit(day:String = today()):SiteVisit? =
    visits.filter { it.validOn(day) }.maxByOrNull { it.date }

internal data class WaterMarks(val available:List<Pin>,val omitted:List<Pin>)

internal fun waterMarks(water:List<Pin>,day:String=today()):WaterMarks {
    // Dated observations take precedence over duplicate GPX and built-in entries.
    val selected=ArrayList<Pin>()
    val omitted=ArrayList<Pin>()
    val buckets=HashMap<Pair<Int,Int>,MutableList<Geo>>()
    val ranked=water.asSequence().filter { it.type=="Sumber air" && it.at.valid() }
        .sortedByDescending { it.lastVisit(day)?.date.orEmpty() }
    for (p in ranked) {
        val x=floor(p.at.lon*1000).toInt()
        val y=floor(p.at.lat*1000).toInt()
        val span=ceil(0.14/cos(Math.toRadians(p.at.lat))).toInt()
        if ((x-span..x+span).any { i -> (y-1..y+1).any { j ->
            buckets[i to j]?.any { distance(p.at,it)<=15.0 }==true
        } }) continue
        buckets.getOrPut(x to y) { ArrayList() }.add(p.at)
        when (p.lastVisit(day)?.status) {
            "Kering","Akses tertutup" -> omitted+=p
            else -> selected+=p
        }
    }
    return WaterMarks(selected,omitted)
}

internal fun Plan.primary(id:String)=copy(trail=id,plannedMinutes=if (trail==id) plannedMinutes else 0,escapeTrail=escapeTrail.takeUnless { it==id }.orEmpty())

internal fun Hike.switchTrail(exit:Boolean,library:Library): Hike? {
    val key=if (exit) escapeTrail.ifBlank { library.plan(plan)?.escapeTrail.orEmpty() } else trail
    if (exit && (key.isEmpty() || key==trail) || library.trail(key)?.points.orEmpty().size<2) return null
    return copy(escapeTrail=if (exit) key else escapeTrail,usingExit=exit,returnCount=0,
        progressHint=null,onCourse=null,targetPin="",pinRadius=0,repeatPin=false,pinExited=false)
}
