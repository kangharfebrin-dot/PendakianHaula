package id.haula.trail

import kotlin.math.*
/** A review never changes inventory, a packed fingerprint or the planned route. */
internal data class TripReviewItem(val title:String,val details:String,val screen:Screen,
                                   val id:String,val key:String="",val spot:Geo?=null)

internal fun Library.tripReview(plan:Plan,kit:Packing,route:Trail?,on:String=today(),check:()->Unit={}):List<TripReviewItem> {
    val items=ArrayList<TripReviewItem>()
    fun add(title:String,body:String,page:Screen,id:String=plan.id,key:String="",spot:Geo?=null) {
        items.add(TripReviewItem(title,body,page,id,key,spot))
    }
    val concerns=setOf("Kering","Akses tertutup","Belum pasti")
    val saved=pins.filter {it.visits.isNotEmpty() && it.at.valid() && it.lastVisit(on)?.status in concerns}
    val escape=trail(plan.escapeTrail)
    for(t in listOfNotNull(route,escape).distinctBy {it.id}) {
        check()
        if(t.points.size<2)continue
        if(saved.isNotEmpty()) for(stop in nearRoute(t.points,saved,50.0,checkActive=check)) {
            val note=stop.pin.lastVisit(on) ?: continue
            val side=if(t.id==escape?.id)"Jalur keluar" else "Jalur utama"
            add(stop.pin.name+" • "+note.status,"$side • "+trailDistance(stop.along)+
                " dari awal. Catatan "+dateText(note.date)+". Periksa kembali.",Screen.MAP,t.id,"survey",stop.pin.at)
        }
    }
    if(plan.escapeTrail.isNotBlank() && (escape==null || escape.points.size<2 || escape.id==plan.trail))
        add("Periksa jalur keluar","Pilih jalur lain yang masih tersimpan.",Screen.PLAN)
    if(plan.trail.isNotBlank() && (route ?: trail(plan.trail))?.points.orEmpty().size<2)
        add("Jalur panduan tidak tersedia","Pilih kembali referensi GPX.",Screen.ROUTES)
    val days=plan.daily.keys.count {it in 1..plan.days}
    if(days in 1 until plan.days) add("Bekal belum lengkap","$days dari ${plan.days} hari tersimpan. Perbandingan hanya untuk hari yang sudah diisi.",Screen.FOOD)
    val need=plan.needTotal
    for((kind,unit) in listOf("Air" to "liter","Makanan" to "porsi","Bahan bakar" to "gram")) {
        val qty=need.quantity(kind,unit) ?: continue
        if(qty<=0) continue
        val row=kit.rows.find {it.key==kind}
        val g=row?.item
        val target=g?.let { need.quantity(kind,it.unit) }
        val goal=num(qty)+" "+unit
        val issue=when {
            row==null -> "Rencana $goal. Belum ada di checklist."
            row.external -> "Rencana $goal. Pastikan jumlah bersama ${row.choice.owner}."
            g==null -> "Rencana $goal. Pilih barang terlebih dahulu."
            !g.consumable || target==null -> "Periksa jenis dan satuan untuk membandingkan dengan $goal."
            row.choice.quantity+1e-7<target -> "Kurang "+num(target-row.choice.quantity)+" "+g.unit+
                " dari $goal"+if(row.packed)" meskipun sudah dicentang." else "."
            !row.ready -> "Rencana $goal • "+row.state
            else -> null
        }
        if(issue!=null)add(kind,issue,if(row==null)Screen.PACK else Screen.KIT,key=kind)
    }
    check()
    for(c in reservations(plan,kit)) {
        add(c.gear.name+" • Stok bersama","Perlu "+num(c.need)+" "+c.gear.unit+" dari "+num(c.available)+
            " tersedia. Juga dipilih di "+c.plans.distinct().joinToString()+".",Screen.GEAR_ITEM,c.gear.id)
    }
    val history=this.history
    val deadline=maxOf(plan.lastDate,on)
    for(r in kit.rows) {
        check()
        if(r.external) {
            if(!r.choice.confirmed)add(r.key,"Menunggu konfirmasi dari "+r.choice.owner+".",Screen.KIT,key=r.key)
            continue
        }
        if(r.choice.packed && !r.packed) {
            add(r.key+" • Periksa ulang",if(r.ready)"Pilihan berubah sesudah dicentang." else r.state,Screen.KIT,key=r.key)
        }
        val g=r.item ?: continue
        if(g.serviceDays>0 || g.serviceEvery>0) {
            val wear=g.wear(history)
            val issue=when {
                wear.remaining==0 -> "Batas pemakaian sebelum perawatan sudah tercapai."
                wear.due!=null && wear.due<=deadline -> "Perawatan jatuh tempo "+dateText(wear.due)+"."
                g.serviceDays>0 && wear.due==null -> "Isi tanggal pemeriksaan atau pembelian."
                else -> null
            }
            if(issue!=null)add(g.name+" • Perawatan",issue,Screen.GEAR_ITEM,g.id)
        }
    }
    if(kit.capacity>0 && kit.volume>kit.capacity+.001)
        add("Kapasitas tas terlampaui","Volume yang diketahui "+num(kit.volume)+" L dari "+num(kit.capacity)+" L.",Screen.PACK)
    for(p in plan.team.distinctBy {it.name.trim().lowercase()}.take((plan.people-1).coerceAtLeast(0))) {
        val loads=kit.rows.filter {it.external && it.choice.owner.trim().equals(p.name.trim(),true)}
        if(loads.isEmpty())continue
        val total=loads.sumOf {max(it.choice.externalGrams,0.0)}
        if(p.freeGrams>0 && total>p.freeGrams+.01)
            add(p.name+" • Pembagian beban","Beban titipan "+mass(total)+" melebihi ruang beban "+mass(p.freeGrams)+".",Screen.PACK)
        else if(loads.any {it.choice.externalGrams<=0})
            add(p.name+" • Pembagian beban","Ada berat titipan yang belum diisi.",Screen.PACK)
    }
    return items
}
