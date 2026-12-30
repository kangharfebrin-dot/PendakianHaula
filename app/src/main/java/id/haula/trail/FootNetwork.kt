package id.haula.trail

import kotlin.math.*
import android.content.res.AssetManager
import java.util.PriorityQueue
import org.mapsforge.core.model.Tile
import org.mapsforge.map.datastore.MapReadResult
import kotlinx.coroutines.*

/** A small graph built on demand. Only shared vertices in the detailed map
 * connect paths. A crossing on screen never creates a node. */
internal class FootNetwork {
    private val links = LinkedHashMap<Geo,MutableSet<Geo>>()
    private var edges = 0
    var partial = false
        private set

    fun link(a: Geo, b: Geo) {
        if (edges >= 36000) { partial = true; return }
        if (a == b || !a.valid() || !b.valid()) return
        if (links.getOrPut(a) { linkedSetOf() }.add(b)) {
            links.getOrPut(b) { linkedSetOf() }.add(a)
            edges++
        }
    }

    private fun collect(data: MapReadResult, tile: Tile) {
        val box = tile.boundingBox
        for (way in data.ways) {
            if (edges>=36000) { partial=true; break }
            val tags = way.tags
            if (tags.none { it.key == "highway" && it.value in paths }) continue
            if (tags.any { when (it.key) {
                "access", "foot" -> it.value !in allowed
                "tunnel","area","bridge","oneway:foot" -> it.value != "no"
                "layer" -> it.value != "0"
                "construction","barrier","access:conditional","foot:conditional" -> true
                else -> false
            } }) continue
            for (part in way.latLongs) for (i in 1 until part.size) {
                val a = part[i-1]
                val b = part[i]
                if (max(a.latitude,b.latitude) < box.minLatitude || min(a.latitude,b.latitude) > box.maxLatitude ||
                    max(a.longitude,b.longitude) < box.minLongitude || min(a.longitude,b.longitude) > box.maxLongitude) continue
                link(Geo(a.latitude,a.longitude), Geo(b.latitude,b.longitude))
            }
        }
    }

    private data class Anchor(val p: Geo,val a: Geo,val b: Geo)
    private fun snap(p: Geo): Anchor? {
        var best = 18.0
        var anchor: Anchor? = null
        val ew = cos(p.lat*RAD)
        for ((a,others) in links) for (b in others) {
            if (a.lat>b.lat || a.lat==b.lat && a.lon>b.lon) continue
            val x = (b.lon-a.lon)*ew
            val y = b.lat-a.lat
            val t = (((p.lon-a.lon)*ew*x+(p.lat-a.lat)*y)/(x*x+y*y)).coerceIn(0.0,1.0)
            val at = if (t==0.0) a else if (t==1.0) b else Geo(a.lat+y*t, a.lon+(b.lon-a.lon)*t)
            val d = distance(p,at)
            if (d < best) { best=d; anchor=Anchor(at,a,b) }
        }
        return anchor
    }

    private data class Visit(val at: Geo, val cost: Double)
    private fun between(start: Anchor,end: Anchor,check: () -> Unit): List<Geo>? {
        if (start.a == end.a && start.b == end.b) return listOf(start.p,end.p)
        val before = HashMap<Geo,Geo>()
        val costs = HashMap<Geo,Double>()
        val queue = PriorityQueue<Visit>(compareBy { it.cost })
        fun visit(p:Geo,cost:Double,from:Geo?) {
            if (cost >= (costs[p] ?: Double.POSITIVE_INFINITY) || cost>5200.0) return
            costs[p]=cost
            if (from!=null) before[p]=from
            queue.add(Visit(p,cost))
        }
        visit(start.p,0.0,null)
        var n=0
        while (queue.isNotEmpty()) {
            if (n++ % 256 == 0) check()
            val (at,cost)=queue.remove()
            if (cost != costs[at]) continue
            if (at==end.p) {
                val reverse=mutableListOf(at)
                while (reverse.last()!=start.p) reverse.add(before[reverse.last()] ?: return null)
                return reverse.asReversed()
            }
            if (at==start.p) for (v in listOf(start.a,start.b)) visit(v,cost+distance(at,v),at)
            if (at==end.a || at==end.b) visit(end.p,cost+distance(at,end.p),at)
            for (v in links[at].orEmpty()) visit(v,cost+distance(at,v),at)
        }
        return null
    }

    fun trace(pins: List<Geo>,check:()->Unit={}): List<Geo>? {
        if (partial || pins.size !in 2..24 || pins.drop(1).any { it.start }) return null
        val anchors=pins.map { check(); snap(it) ?: return null }
        val out=mutableListOf(anchors.first().p.copy(start=true))
        for (i in 1..anchors.lastIndex) {
            val part=between(anchors[i-1],anchors[i],check) ?: return null
            if (part.size<2 || part.stats().distance<1 || part.size+out.size>12000) return null
            out.addAll(part.drop(1))
        }
        return out
    }

    /** At most one cue per cluster on each pass. Reject forks where either
     * side of the GPX cannot be assigned to a distinct surveyed arm. */
    fun junctions(track: RouteIndex,check: ()->Unit={}): List<TrailFork> {
        val nodes = links.filterValues { it.size >= 3 }
        if (nodes.isEmpty()) return emptyList()
        val buckets = nodes.keys.groupBy { cellKey(it) }
        val found=ArrayList<TrailFork>()
        var work=0
        for (leg in 0 until track.segments) {
            val part=track.segment(leg)
            var m=part.start.along+10
            var last=m-40
            while (m < part.end.along-9 && found.size < 400) {
                if (++work%128==0) check()
                if (work>20000) { partial=true; return found }
                val at=track.at(m,leg)
                val x=floor(at.at.lon*2000).toInt()
                val y=floor(at.at.lat*2000).toInt()
                var best=15.0
                var node:Geo?=null
                for (dy in -1..1) for(dx in -1..1) for (p in buckets[cellKey(x+dx,y+dy)].orEmpty()) {
                    val d=distance(at.at,p)
                    if (d<best) { best=d;node=p }
                }
                if (node!=null && m-last>32) {
                    val p=node
                    val sample=(-4..4).map { track.at(m+it*3.0,leg) }.minBy { distance(it.at,p) }
                    val arms=nodes.getValue(p).map { bearing(p,it) }.sorted()
                    if (distance(sample.at,p)<=10.0 && arms.size in 3..8) {
                        val a=track.at(sample.along-22,leg)
                        val b=track.at(sample.along+22,leg)
                        fun arm(q: Geo):Int? {
                            if (distance(p,q)<9) return null
                            val dir=bearing(p,q)
                            val diff=arms.map { abs(signedAngle(it-dir)) }
                            val i=diff.indices.minBy { diff[it] }
                            if (diff[i]>36 || diff.indices.any { it!=i && diff[it]<diff[i]+14 }) return null
                            return i
                        }
                        val entry=arm(a.at)
                        val exit=arm(b.at)
                        if (entry!=null && exit!=null && entry!=exit) {
                            found.add(TrailFork(p,leg,sample.along,track.first(leg),track.end(leg),arms,entry,exit))
                            last=sample.along
                        }
                    }
                }
                m+=10
            }
        }
        if (found.size>=400) partial=true
        return found
    }

    companion object {
        private val paths=setOf("path","footway","track","steps","pedestrian","bridleway")
        private val allowed=setOf("yes","designated","permissive","public")
        private fun cellKey(x:Int,y:Int) = x.toLong()*1000000+y
        private fun cellKey(at:Geo)=cellKey(floor(at.lon*2000).toInt(),floor(at.lat*2000).toInt())

        fun load(points: List<Geo>, editing: Boolean, read:(Tile)->MapReadResult?, check:()->Unit={}): FootNetwork {
            val graph=FootNetwork()
            val seen=hashSetOf<Tile>()
            val z=16
            var steps=0
            val margin=if (editing) 330.0 else 40.0
            outer@for(i in 1..points.lastIndex) {
                if (i%128==0) check()
                val a=points[i-1]
                val b=points[i]
                if (b.start) continue
                val length=distance(a,b)
                if (length>5000 || abs(a.lon-b.lon)>180) {graph.partial=true;continue}
                val n=ceil(length/75).toInt().coerceAtLeast(1)
                for (j in 0..n) {
                    if (++steps>200000) {graph.partial=true;break@outer}
                    val f=j.toDouble()/n
                    val lat=a.lat+(b.lat-a.lat)*f
                    val x=tileX(a.lon+(b.lon-a.lon)*f,z)
                    val y=tileY(lat,z)
                    val pad=(margin+38)*(1 shl z)/(EARTH*2*PI*cos(lat*RAD))
                    for (u in floor(x-pad).toInt()..floor(x+pad).toInt())
                        for (v in floor(y-pad).toInt()..floor(y+pad).toInt()) {
                            if (u !in 0..65535 || v !in 0..65535) continue
                            val tile=Tile(u,v,z.toByte(),256)
                            if (!seen.add(tile)) continue
                            check()
                            if (seen.size>240 || graph.edges>=36000) { graph.partial=true; break@outer }
                            val data=read(tile)
                            if (data==null) graph.partial=true else graph.collect(data,tile)
                        }
                }
            }
            return graph
        }
    }
}

data class TrailFork(val at: Geo,val leg:Int,val along: Double,val first:Int,val last:Int,
    val arms:List<Double>,val entry:Int,val exit:Int) {
    val turn get()=signedAngle(arms[exit]-arms[entry]-180)
    val label get()=when {
        abs(turn)<24 -> "GPX lurus"
        turn>0 -> "GPX ke kanan"
        else -> "GPX ke kiri"
    }
    fun ahead(match:Match)=match.index in first..last && along-match.covered in 1.0..150.0
}
internal data class TrailForks(val list:List<TrailFork>,val partial:Boolean)
internal suspend fun AssetManager.walkGraph(points:List<Geo>,edit:Boolean) = withContext(Dispatchers.IO) {
    val source=AssetSlice(this@walkGraph,"indonesia.map")
    try {
        val map=NationalMap(source)
        try { FootNetwork.load(points,edit,{map.readMapData(it)}) { ensureActive() } }
        finally { map.close() }
    } finally { source.close() }
}
internal suspend fun AssetManager.forks(points: List<Geo>): TrailForks = withContext(Dispatchers.Default) {
    val graph=walkGraph(points,false)
    val result=graph.junctions(RouteIndex(points) { ensureActive() }) { ensureActive() }
    TrailForks(result,graph.partial)
}
