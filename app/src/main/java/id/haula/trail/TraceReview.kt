package id.haula.trail

import android.content.res.AssetManager
import kotlin.math.*
import kotlinx.coroutines.*
import org.mapsforge.core.model.Tile
import org.mapsforge.map.datastore.MapReadResult

/** Distances to the nearest mapped path are differences between sources,
 * not estimates of GPS error, accessibility or safety. No snapping. */
internal data class TraceReview(
    val checked:Int,val total:Int,val median:Double?,val over25:Int,
    val outside:Int,val skipped:Int,val farthest:Geo?,val farthestGap:Double?
)
private class NearEdge(val a:Geo,val b:Geo) {
    fun from(p:Geo,sx:Double):Double {
        val x=(a.lon-p.lon)*sx
        val y=(a.lat-p.lat)*EARTH*RAD
        val dx=(b.lon-a.lon)*sx
        val dy=(b.lat-a.lat)*EARTH*RAD
        val f=(-(x*dx+y*dy)/max(.000001,dx*dx+dy*dy)).coerceIn(0.0,1.0)
        return hypot(x+dx*f,y+dy*f)
    }
}

internal fun compareTrace(points:List<Geo>,read:(Tile)->MapReadResult?,check:()->Unit={}):TraceReview {
    val cache=object:LinkedHashMap<Tile,List<NearEdge>>(16,.75f,true) {
        override fun removeEldestEntry(eldest:MutableMap.MutableEntry<Tile,List<NearEdge>>?)=size>10
    }
    val types=setOf("path","footway","track","steps","pedestrian","bridleway")
    var opened=0
    var operations=0
    fun tileData(tile:Tile):List<NearEdge>? {
        cache[tile]?.let { return it }
        if(++opened>480) return null
        check()
        val data=read(tile) ?: return null
        val bounds=tile.boundingBox
        val edges=ArrayList<NearEdge>()
        for(way in data.ways) {
            if(way.tags.none { it.key=="highway" && it.value in types } ||
                way.tags.any {it.key=="area" && it.value=="yes"}) continue
            for(part in way.latLongs) for(i in 1 until part.size) {
                if(++operations>6_000_000 || edges.size>=7500) return null
                val a=part[i-1]
                val b=part[i]
                if(max(a.latitude,b.latitude)<bounds.minLatitude || min(a.latitude,b.latitude)>bounds.maxLatitude ||
                    max(a.longitude,b.longitude)<bounds.minLongitude || min(a.longitude,b.longitude)>bounds.maxLongitude) continue
                edges.add(NearEdge(Geo(a.latitude,a.longitude),Geo(b.latitude,b.longitude)))
            }
        }
        cache[tile]=edges
        return edges
    }
    val z=16
    val limit=75.0
    val budget=min(points.size,2400)
    val offsets=ArrayList<Double>()
    var extreme=-1.0
    var inspect:Geo?=null
    var missing=0
    var over=0
    var unknown=0
    outer@ for(slot in 0 until budget) {
        if(slot%16==0) check()
        if(operations>6_000_000 || opened>480) { missing+=budget-slot;break }
        // Equal spacing keeps both ends even when the trip is longer than
        // the budget. A Long prevents overflow on extended recordings.
        val index=(slot.toLong()*points.lastIndex/max(1,budget-1)).toInt()
        val p=points[index]
        if(!p.valid()) { missing++;continue }
        val east=cos(p.lat*RAD)*EARTH*RAD
        val x=tileX(p.lon,z)
        val y=tileY(p.lat,z)
        val margin=(limit+2)/east*(1 shl z)/360.0
        var gap=Double.POSITIVE_INFINITY
        for(u in floor(x-margin).toInt()..floor(x+margin).toInt())
            for(v in floor(y-margin).toInt()..floor(y+margin).toInt()) {
                if(u !in 0..65535 || v !in 0..65535) { missing++;continue@outer }
                val edges=tileData(Tile(u,v,z.toByte(),256))
                if(edges==null) { missing++;continue@outer }
                operations+=edges.size
                if(operations>6_000_000) { missing++;continue@outer }
                for(edge in edges) gap=min(gap,edge.from(p,east))
            }
        if(gap>limit) { unknown++;continue }
        if(gap>25) over++
        offsets.add(gap)
        if(gap>extreme) { extreme=gap;inspect=p }
    }
    offsets.sort()
    val n=offsets.size
    val median=if(n==0) null else (offsets[(n-1)/2]+offsets[n/2])*.5
    return TraceReview(n,points.size,median,over,unknown,missing,inspect,extreme.takeIf {it>=0})
}

internal suspend fun AssetManager.compareRecorded(points:List<Geo>):TraceReview =
    withContext(DrawingQueue.spare) {
        val job=coroutineContext.job
        AssetSlice(this@compareRecorded,"indonesia.map").use { source ->
            val map=NationalMap(source)
            try { compareTrace(points,{ map.readMapData(it) },{ job.ensureActive() }) }
            finally { map.close() }
        }
    }
