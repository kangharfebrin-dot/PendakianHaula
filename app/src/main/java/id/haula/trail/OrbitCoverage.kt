package id.haula.trail

import kotlin.math.*
/** The coverage is the *footprint* of the images. Cloud, shadow and image
 * age are independent of this geometric measurement. A GPX segment is
 * clipped along the same straight lon/lat span used for GPX drawing. */
internal data class OrbitCoverage(val length:Double,val inside:Double,val areas:List<EarthTile>,val sample:Geo?) {
    val ratio get()=if (length>0)(inside/length).coerceIn(0.0,1.0) else 0.0
    val percent get()=when {
        inside<=0 -> "0%"
        ratio<.01 -> "<1%"
        length-inside<.01 -> "100%"
        ratio>.99 -> ">99%"
        else -> "${(ratio*100).roundToInt()}%"
    }
    fun label()=when {
        length<1 -> "Belum ada ruas yang dapat diukur"
        areas.isEmpty() -> "Di luar citra detail • Peta jalur tetap tersedia"
        else -> "Citra detail • $percent dari ${trailDistance(length)}"
    }
}

internal fun orbitCoverage(points:List<Geo>,tiles:List<EarthTile>,check:()->Unit={}):OrbitCoverage {
    val areas=tiles.filter {it.summit}
    val hits=linkedSetOf<EarthTile>()
    var length=0.0
    var covered=0.0
    var entry:Geo?=null
    var longest=0.0
    // Stored in sorted, reusable arrays. No point-by-tile objects on a long track.
    val starts=DoubleArray(areas.size)
    val ends=DoubleArray(areas.size)
    for(i in 1 until points.size) {
        if(i%256==1)check()
        val a=points[i-1]
        val b=points[i]
        if(b.start || !a.valid() || !b.valid())continue
        val meters=distance(a,b)
        if(meters<=0)continue
        length+=meters
        val dx=signedAngle(b.lon-a.lon)
        val dy=b.lat-a.lat
        val left=min(a.lon,a.lon+dx)
        val right=max(a.lon,a.lon+dx)
        val top=max(a.lat,b.lat)
        val bottom=min(a.lat,b.lat)
        var n=0
        for(k in areas.indices) {
            val t=areas[k]
            if(top<t.south || bottom>t.north) continue
            // Follow the short arc across 180 degrees, never across Indonesia by mistake.
            val shift=when {right<t.west->-360.0;left>t.east->360.0;else->0.0}
            val w=t.west+shift
            val e=t.east+shift
            if(right<w || left>e)continue
            var lo=0.0
            var hi=1.0
            if(dx!=0.0) {
                val x1=(w-a.lon)/dx
                val x2=(e-a.lon)/dx
                lo=max(lo,min(x1,x2))
                hi=min(hi,max(x1,x2))
            }
            if(dy!=0.0) {
                val y1=(t.south-a.lat)/dy
                val y2=(t.north-a.lat)/dy
                lo=max(lo,min(y1,y2))
                hi=min(hi,max(y1,y2))
            }
            if(hi<=lo)continue
            hits.add(t)
            var j=n++
            while(j>0 && starts[j-1]>lo) {
                starts[j]=starts[j-1]
                ends[j]=ends[j-1]
                j--
            }
            starts[j]=lo
            ends[j]=hi
            if((hi-lo)*meters>longest) {
                longest=(hi-lo)*meters
                entry=Geo(a.lat+dy*(lo+hi)*.5,signedAngle(a.lon+dx*(lo+hi)*.5))
            }
        }
        var until=0.0
        for(k in 0 until n) {
            covered+=max(0.0,ends[k]-max(until,starts[k]))*meters
            until=max(until,ends[k])
        }
    }
    return OrbitCoverage(length,covered.coerceIn(0.0,length),hits.toList(),entry)
}
