package id.haula.trail

import org.mapsforge.core.model.Tile
import org.mapsforge.map.datastore.MapReadResult
import kotlin.math.*

internal enum class Ground(val label: String) {
    PATH("Setapak"), TRACK("Jalan lintasan"), STEPS("Tangga"), BRIDGE("Jembatan"),
    ROAD("Jalan lain"), RESTRICTED("Akses khusus"), UNKNOWN("Belum diketahui")
}
internal data class SurveyFlag(val at:Geo,val along:Double,val label:String,val segment:Int)
internal data class SurveyResult(val lengths:DoubleArray,val flags:List<SurveyFlag>,val partial:Boolean,val tiles:Int)

private data class Edge(val a:Geo,val b:Geo,val type:Ground,val label:String?,val stream:Boolean)

/** Intersection as a fraction of the GPX edge. Parallel or coincident lines do
 * not establish a crossing. No extension of either input segment. */
internal fun crossing(a:Geo,b:Geo,c:Geo,d:Geo):Double? {
    val dx=b.lon-a.lon
    val dy=b.lat-a.lat
    val u=d.lon-c.lon
    val v=d.lat-c.lat
    val area=dx*v-dy*u
    // Nearly parallel segments can share an endpoint due to projection noise.
    if (abs(area)<=max(1e-17,1e-5*hypot(dx,dy)*hypot(u,v))) return null
    val x=c.lon-a.lon
    val y=c.lat-a.lat
    val t=(x*v-y*u)/area
    val k=(x*dy-y*dx)/area
    return if (t in -1e-8..1.00000001 && k in -1e-8..1.00000001) t.coerceIn(0.0,1.0) else null
}

private fun interpolate(a:Geo,b:Geo,t:Double)=Geo(a.lat+(b.lat-a.lat)*t,a.lon+(b.lon-a.lon)*t)
private fun edgeDistance(p:Geo,line:Edge):Double {
    val east=EARTH*RAD*cos(p.lat*RAD)
    val north=EARTH*RAD
    val x=(line.a.lon-p.lon)*east
    val y=(line.a.lat-p.lat)*north
    val u=(line.b.lon-line.a.lon)*east
    val v=(line.b.lat-line.a.lat)*north
    val t=(-(x*u+y*v)/(u*u+v*v).coerceAtLeast(.00001)).coerceIn(0.0,1.0)
    return hypot(x+u*t,y+v*t)
}

/** In-memory corridor scan independent of the visible viewport. Work is capped
 * on very long or corrupt tracks. Unprocessed distance remains unknown. */
internal fun survey(points:List<Geo>, read:(Tile)->MapReadResult?, check:()->Unit={}):SurveyResult {
    val z=16
    val cache=LinkedHashMap<Tile,List<Edge>>(16,.75f,true)
    var tiles=0
    var partial=false
    var budget=4_000_000
    fun edges(tile:Tile):List<Edge> {
        cache[tile]?.let { return it }
        if (tiles>=512) { partial=true;return emptyList() }
        check()
        tiles++
        val data=read(tile)
        if (data==null) partial=true
        val found=ArrayList<Edge>()
        for (way in data?.ways.orEmpty()) {
            var road:String?=null
            var access:String?=null
            var bridge=false
            var stream=false
            var area=false
            for (tag in way.tags) when (tag.key) {
                "highway" -> road=tag.value
                "waterway" -> stream=tag.value=="stream" || tag.value=="river"
                "access","foot" -> if (tag.value=="no" || tag.value=="private" ||
                    tag.value=="destination" && access==null) access=tag.value
                "bridge" -> bridge=tag.value=="yes"
                "area" -> area=tag.value=="yes"
            }
            if (area || road==null && !stream) continue
            val detail=trailDetail(road,bridge,access)
            val kind=when {
                access!=null -> Ground.RESTRICTED
                bridge -> Ground.BRIDGE
                road=="steps" -> Ground.STEPS
                road=="path" || road=="footway" || road=="bridleway" -> Ground.PATH
                road=="track" -> Ground.TRACK
                else -> Ground.ROAD
            }
            for (part in way.latLongs) for (i in 1 until part.size) {
                val a=part[i-1]
                val b=part[i]
                if (max(a.latitude,b.latitude) < tile.boundingBox.minLatitude-.0003 ||
                    min(a.latitude,b.latitude) > tile.boundingBox.maxLatitude+.0003 ||
                    max(a.longitude,b.longitude) < tile.boundingBox.minLongitude-.0003 ||
                    min(a.longitude,b.longitude) > tile.boundingBox.maxLongitude+.0003) continue
                if (found.size>=6000) { partial=true;break }
                found.add(Edge(Geo(a.latitude,a.longitude),Geo(b.latitude,b.longitude),kind,detail?.label,stream))
            }
        }
        if (cache.size>=12) cache.remove(cache.keys.first())
        cache[tile]=found
        return found
    }
    val amounts=DoubleArray(Ground.entries.size)
    val flags=mutableListOf<SurveyFlag>()
    val last=mutableMapOf<String,Double>()
    var along=0.0
    var leg=0
    fun flag(p:Geo,m:Double,label:String) {
        val before=last.put(label,m)
        if (before!=null && abs(m-before)<35) return
        if (flags.size<600) flags+=SurveyFlag(p,m,label,leg) else partial=true
    }
    for (i in 1 until points.size) {
        if (i%256==0) check()
        val a=points[i-1]
        val b=points[i]
        if (b.start) { leg++;last.clear(); continue }
        val span=distance(a,b)
        val n=ceil(span/14).toInt().coerceAtLeast(1)
        if (span>5000 || abs(a.lon-b.lon)>180 || budget<=0) {
            amounts[Ground.UNKNOWN.ordinal]+=span
            partial=true
            along+=span
            continue
        }
        for (j in 0 until n) {
            if (budget<=0) {
                amounts[Ground.UNKNOWN.ordinal]+=span*(n-j)/n
                partial=true
                break
            }
            val mid=interpolate(a,b,(j+.5)/n)
            val x=tileX(mid.lon,z)
            val y=tileY(mid.lat,z)
            val margin=25.0*(1 shl z)/(2*PI*EARTH*cos(mid.lat*RAD))
            val start=interpolate(a,b,j.toDouble()/n)
            val end=interpolate(a,b,(j+1.0)/n)
            var nearest=12.0
            var ground=Ground.UNKNOWN
            var bridge=false
            var water:Double?=null
            var restricted:String?=null
            val progress=along+span*(j+.5)/n
            budget-=4
            for (u in floor(x-margin).toInt()..floor(x+margin).toInt())
                for (v in floor(y-margin).toInt()..floor(y+margin).toInt()) {
                    if (u !in 0 until (1 shl z) || v !in 0 until (1 shl z)) continue
                    for (line in edges(Tile(u,v,z.toByte(),256))) {
                        if (--budget<0) { partial=true;break }
                        if (line.stream) {
                            crossing(start,end,line.a,line.b)?.let { water=it }
                            continue
                        }
                        val d=edgeDistance(mid,line)
                        if (d<=13 && line.type==Ground.BRIDGE) bridge=true
                        if (d<=15 && line.type==Ground.RESTRICTED) restricted=line.label
                        if (d<nearest) {
                            // A road crossing the route is not its surface. Keep the
                            // closest alignment within 45 degrees, in either direction.
                            val dx=(b.lon-a.lon)*cos(mid.lat*RAD)
                            val dy=b.lat-a.lat
                            val u=(line.b.lon-line.a.lon)*cos(mid.lat*RAD)
                            val v=line.b.lat-line.a.lat
                            val dot=dx*u+dy*v
                            if (dot*dot > .5*(dx*dx+dy*dy)*(u*u+v*v)) {
                                nearest=d
                                ground=line.type
                            }
                        }
                    }
                }
            amounts[ground.ordinal]+=span/n
            if (restricted!=null) flag(mid,progress,restricted)
            if (ground==Ground.STEPS) flag(mid,progress,ground.label)
            if (water!=null) {
                val k=water!!
                flag(interpolate(start,end,k),along+span*(j+k)/n,
                    if (bridge) "Aliran air • jembatan di dekatnya" else "Potensi lintasan air")
            } else if (bridge) flag(mid,progress,"Jembatan di dekat jalur")
        }
        along+=span
    }
    return SurveyResult(amounts,flags.sortedBy { it.along },partial,tiles)
}
