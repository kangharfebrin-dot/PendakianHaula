package id.haula.trail

import kotlin.math.*

internal data class Anomaly(val index:Int,val kind:String,val detail:String)
internal data class RouteAudit(val flags:List<Anomaly>,val count:Int,val breaks:Int,val unknown:Int,val estimated:Int)
internal fun inspectTrack(points:List<Geo>,check:()->Unit={}):RouteAudit {
    val list=mutableListOf<Anomaly>()
    var count=0
    var gaps=0
    var missing=0
    var estimated=0
    for (i in points.indices) {
        if (i%256==0) check()
        val b=points[i]
        fun warn(label:String,note:String) {
            if (list.size<160) list.add(Anomaly(i,label,note))
            count++
        }
        if (!b.valid()) warn("Koordinat tidak valid","Periksa berkas sumber")
        if (b.ele==null) missing++ else if (b.estimated) estimated++
        if (i==0) continue
        val a=points[i-1]
        val d=distance(a,b)
        if (b.start) {
            gaps++
            warn("Segmen terpisah","Antarujung "+trailDistance(d)+" garis lurus")
            continue
        }
        val dt=(b.time-a.time)/1000.0
        if (a.time>0 && b.time>0) {
            if (dt<=0) warn("Waktu tidak berurutan","Urutan titik dipertahankan")
            else if (d>=60 && d/dt>9) warn("Kemungkinan lonjakan",trailDistance(d)+" dalam "+num(dt,1)+" dtk")
        }
        if (d>350) warn("Titik berjauhan",trailDistance(d)+" antarbacaan")
        if (a.ele!=null && b.ele!=null && abs(b.ele-a.ele)>max(35.0,1.25*d))
            warn("Periksa elevasi",meters(abs(b.ele-a.ele))+" beda tinggi pada "+trailDistance(d))
        if (i>1 && !a.start && d>120 && distance(points[i-2],b)<min(35.0,d*.12))
            warn("Pergi dan kembali mendadak","Periksa titik sebelumnya")
    }
    return RouteAudit(list,count,gaps,missing,estimated)
}
