package id.haula.trail

import kotlin.math.*
import java.time.LocalDate

internal val evaluations=listOf("Tanpa catatan","Terlupa","Kurang","Berlebih","Rusak","Ganti","Cocok")
internal val sideNames=listOf("Tengah","Kiri","Kanan")

internal val Hike.leftGrams:Double
    get()=packed.filterNot { it.worn }.sumOf { item->
        val fraction=if (item.consumable && item.qty>0) ((consumed[item.id] ?: 0.0)/item.qty).coerceIn(0.0,1.0) else 0.0
        item.grams*(1-fraction)
    }

internal fun Hike.withConsumption(id:String,quantity:Double):Hike {
    val item=packed.firstOrNull { it.id==id && it.consumable } ?: return this
    if (stockApplied || quantity !in 0.0..item.qty) return this
    return copy(consumed=if (quantity==0.0) consumed-id else consumed+(id to quantity))
}

internal data class PackTip(val name:String,val note:String,val times:Int)
internal fun gearLessons(history:List<Hike>):List<PackTip> {
    val events=history.take(24).flatMap { h->
        val missing=h.forgotten.map { it.trim() to "Terlupa" }
        val reviews=h.packed.mapNotNull { item->
            val review=h.feedback[item.id]?.takeIf { it in evaluations.drop(1) && it!="Cocok" } ?: return@mapNotNull null
            item.kind to review
        }
        (missing+reviews).filter {it.first.isNotBlank()}.distinctBy {it.first.lowercase() to it.second}
    }
    return events.groupBy {it.first.lowercase() to it.second}.map { (key,items)->
        PackTip(items.first().first,key.second,items.size)
    }.sortedByDescending { it.times }
}

internal data class Conflict(val gear:Gear,val available:Double,val need:Double,val plans:List<String>)
// Only simultaneous reservations count for reusable gear. Consumables also
// draw against other pending plans ending earlier. No inventory is mutated.
internal fun Library.reservations(plan:Plan,kit:Packing):List<Conflict> {
    if (plan.closed || plan.template) return emptyList()
    val target=kit.rows.filter { !it.external && it.item!=null }
    val ids=target.mapNotNull {it.item?.id}.toSet()
    val events=HashMap<String,MutableList<Pair<Plan,Double>>>()
    val finished=hikes.filter {it.done}.map {it.plan}.toSet()
    for (p in plans) {
        if (p.id==plan.id || p.template || p.closed || p.id in finished || p.date>plan.lastDate || p.lastDate<today()) continue
        for (r in packing(p,gear,trail(p.trail)?.points?.stats()).rows) {
            val g=r.item ?: continue
            if (g.id !in ids || r.external || r.choice.quantity<=0 || (!g.consumable && p.lastDate<plan.date)) continue
            if (r.key !in p.choices) continue
            events.getOrPut(g.id){ mutableListOf() }+=p to r.choice.quantity
        }
    }
    return target.mapNotNull { row->
        val g=row.item ?: return@mapNotNull null
        val list=events[g.id] ?: return@mapNotNull null
        val concurrent=if (g.consumable) list else (list.map { maxOf(plan.date,it.first.date) }.distinct()
            .map {day->list.filter {day>=it.first.date && day<=it.first.lastDate}}
            .maxByOrNull {it.sumOf {p->p.second}} ?: emptyList())
        val needed=concurrent.sumOf {it.second}+row.choice.quantity
        if (needed<=g.stock+1e-7) null else Conflict(g,g.stock,needed,concurrent.map { it.first.name })
    }
}

internal data class Share(val key:String,val person:String,val grams:Double)
internal fun Plan.allocate(kit:Packing):List<Share> {
    val friends=team.filter {it.name.isNotBlank() && it.freeGrams.isFinite() && it.freeGrams>0}
        .distinctBy {it.name.lowercase()}.take((people-1).coerceAtLeast(0))
    val free=friends.associate {it.name to it.freeGrams}.toMutableMap()
    val moves=mutableListOf<Share>()
    for (row in kit.rows.filter {it.external}) {
        val owner=free.keys.find {it.equals(row.choice.owner,true)} ?: continue
        val grams=row.choice.externalGrams
        free[owner]=if (grams>0) free.getValue(owner)-grams else 0.0
    }
    val options=kit.rows.filter {it.group && !it.external && !it.choice.worn && !it.choice.packed && !it.choice.confirmed &&
        it.ready && it.grams>0 && it.key!="Carrier"}.sortedByDescending {it.grams}
    for (row in options) {
        val partner=free.maxByOrNull { it.value } ?: break
        if (row.grams>partner.value) continue
        val name=partner.key
        free[name]=partner.value-row.grams
        moves+=Share(row.key,name,row.grams)
    }
    return moves
}
internal fun Plan.suggestTeam(kit:Packing):Plan {
    val updates=allocate(kit).associate { move->
        val row=kit.rows.first {it.key==move.key}
        row.key to row.choice.copy(gear=row.item!!.id,owner=move.person,externalGrams=move.grams,
            packed=false,confirmed=false,packedState="")
    }
    return copy(choices=choices+updates)
}

internal fun Plan.balance(kit:Packing):Plan {
    val rows=kit.rows.filter { !it.external && !it.choice.worn && it.key!="Carrier" && it.grams>0 }
    val load=DoubleArray(3)
    for (row in rows) load[row.choice.side.coerceIn(0,2)]+=row.grams
    val changed=mutableMapOf<String,Choice>()
    for (row in rows.filter { it.zone()=="Saku luar" && it.choice.side==0 && !it.choice.packed }.sortedByDescending { it.grams }) {
        val side=if (load[1]<=load[2]) 1 else 2
        load[side]+=row.grams
        changed[row.key]=row.choice.copy(side=side)
    }
    return copy(choices=choices+changed)
}

internal val Plan.needTotal:DailyNeed
    get() {
        val needs=daily.filterKeys { it in 1..days }.values
        return DailyNeed(needs.sumOf {it.liters},needs.sumOf {it.food},needs.sumOf {it.fuel})
    }
internal fun DailyNeed.quantity(kind:String,unit:String):Double?=when(kind) {
    "Air" -> convertAmount(liters,"liter",unit)
    "Makanan" -> food.takeIf { unit=="porsi" }
    "Bahan bakar" -> fuel.takeIf { unit=="gram" }
    else -> null
}

internal fun Plan.matchRations(kit:Packing):Plan {
    val need=needTotal
    val updates=mutableMapOf<String,Choice>()
    for (row in kit.rows) {
        val item=row.item ?: continue
        if (!item.consumable || row.external || row.choice.packed || row.choice.worn) continue
        val q=need.quantity(row.key,item.unit) ?: continue
        if (q<=0) continue
        val qty=maxOf(q,row.minimum,if (row.key in choices) row.choice.quantity else 0.0)
        if (row.key in choices && qty==row.choice.quantity) continue
        updates[row.key]=row.choice.copy(gear=item.id,unit=item.unit,quantity=qty,packed=false,packedState="")
    }
    return copy(choices=choices+updates)
}

internal data class Replacement(val item:Gear,val grams:Double,val volume:Double,val plan:Plan)
internal fun Plan.compareGear(row:PackingRow,kit:Packing,all:List<Gear>,stats:Stats?):List<Replacement> {
    if (row.external || row.choice.packed || row.choice.confirmed || row.item==null) return emptyList()
    val date=maxOf(today(),lastDate)
    return all.filter { it.kind==row.key && it.id!=row.item.id && it.consumable==row.item.consumable &&
        it.state(date)=="Siap" && it.weight>0 }.mapNotNull { next->
        val qty=convertAmount(row.choice.quantity,row.choice.unit,next.unit) ?: return@mapNotNull null
        if (qty>next.stock || qty<=0) return@mapNotNull null
        val new=copy(choices=choices+(row.key to row.choice.copy(gear=next.id,quantity=qty,unit=next.unit,
            packed=false,packedState="")))
        val test=packing(new,all,stats)
        if (test.rows.none {it.key==row.key && it.ready} || test.ready<kit.ready ||
            test.rows.any { r->r.key=="Carrier" && !r.ready && kit.rows.any {it.key=="Carrier" && it.ready} }) null
        else Replacement(next,test.weight,test.volume,new)
    }.sortedBy { it.grams }
}

internal data class WearSummary(val uses:Int,val km:Double,val due:String?,val remaining:Int?,val issues:List<String>)
internal fun Gear.wear(history:List<Hike>):WearSummary {
    val used=history.filter {it.done && id in it.used}
    val start=checked.ifBlank {purchased}
    val last=used.count {dateText(it.end,"yyyy-MM-dd")>start}
    val due=if (serviceDays<=0) null else runCatching {LocalDate.parse(start).plusDays(serviceDays.toLong()).toString()}.getOrNull()
    val issues=history.mapNotNull { h->h.feedback[id]?.let {status->dateText(h.started,"d MMM yy")+" • "+status} }.take(5)
    return WearSummary(used.size,used.sumOf {it.length}/1000.0,due,
        if (serviceEvery>0) (serviceEvery-last).coerceAtLeast(0) else null,issues)
}
