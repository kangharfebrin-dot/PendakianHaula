package id.haula.trail

import java.time.LocalDate
import java.util.UUID
import kotlinx.serialization.Serializable

fun uid(): String = UUID.randomUUID().toString()

fun today(): String = LocalDate.now().toString()

fun now() = System.currentTimeMillis()

@Serializable
data class Geo(
    val lat: Double,
    val lon: Double,
    val ele: Double? = null,
    val time: Long = 0,
    val start: Boolean = false,
    val estimated: Boolean = false,
) {
    fun valid() =
        lat in -85.0..85.0 && lon in -180.0..180.0 && (ele == null || ele in -1500.0..12000.0)
}

@Serializable
data class Pin(
    val name: String,
    val at: Geo,
    val type: String = "Penanda",
    val note: String = "",
    val photo: String = "",
    val id: String = uid(),
    val added: Long = now(),
    val hike: String = "",
    val group: String = "",
    val visits: List<SiteVisit> = emptyList(),
)

@Serializable
data class SiteVisit(val date: String, val status: String, val note: String = "")

val pinTypes =
    listOf(
        "Penanda",
        "Basecamp",
        "Pos",
        "Kemah",
        "Sumber air",
        "Puncak",
        "Bahaya",
        "Shelter",
        "Foto",
        "Istirahat",
        "Evakuasi",
        "Sinyal seluler",
        "Favorit",
    )

@Serializable
data class Trail(
    val name: String,
    val points: List<Geo>,
    val pins: List<Pin> = emptyList(),
    val id: String = uid(),
    val imported: Long = now(),
    val starred: Boolean = false,
    val note: String = "",
)

data class Peak(
    val name: String,
    val region: String,
    val at: Geo,
    val access: String = "",
    val notes: String = "",
) {
    val key = "${at.lat},${at.lon}"
    // The catalogue key stays unchanged so plans and bookmarks still resolve.
    // A published summit height is independent of the DEM and the live altimeter.
    internal val referenceHeight:Double? get() =
        if(name=="Gunung Andong" && at.lat == -7.388670 && at.lon == 110.371554) 1726.0 else null
    private val query = "$name $region $access $notes".lowercase()
    fun matches(search: String) = search.isEmpty() || query.contains(search, ignoreCase = true)
}

val gearConditions =
    listOf("Siap", "Perlu dicek", "Dirawat", "Rusak", "Dipinjam", "Hilang", "Pensiun")
val units = listOf("buah", "liter", "gram", "porsi", "pasang", "pak", "ml")

@Serializable
data class Gear(
    val name: String,
    val kind: String,
    val id: String = uid(),
    val brand: String = "",
    val weight: Double = 0.0,
    val volume: Double = 0.0,
    val capacity: Double = 0.0,
    val stock: Double = 1.0,
    val unit: String = "buah",
    val consumable: Boolean = false,
    val condition: String = "Siap",
    val expires: String = "",
    val checked: String = "",
    val price: Long = 0,
    val photo: String = "",
    val note: String = "",
    val service: List<String> = emptyList(),
    val battery: Int? = null,
    val purchased: String = "",
    val maxLoad: Double = 0.0,
    val serviceEvery: Int = 0,
    val serviceDays: Int = 0,
    val calories: Double = 0.0,
) {
    fun state(date: String) =
        when {
            condition != "Siap" -> condition
            expires.isNotBlank() && expires < date -> "Kedaluwarsa"
            battery == 0 -> "Baterai kosong"
            stock <= 0 -> "Habis"
            else -> "Siap"
        }
}

@Serializable
data class Choice(
    val gear: String = "",
    val quantity: Double = 1.0,
    val packed: Boolean = false,
    val owner: String = "",
    val confirmed: Boolean = false,
    val worn: Boolean = false,
    val action: String = "",
    val externalGrams: Double = 0.0,
    val zone: String = "",
    val packedState: String = "",
    val unit: String = "",
    val side: Int = 0,
)

@Serializable
data class PartnerLoad(val name:String,val freeGrams:Double)

@Serializable
data class DailyNeed(val liters:Double=0.0,val food:Double=0.0,val fuel:Double=0.0)

@Serializable
data class Cost(
    val title: String,
    val amount: Long,
    val type: String,
    val group: Boolean = false,
    val id: String = uid(),
)

@Serializable
data class Meal(
    val day: Int,
    val name: String,
    val portions: Double,
    val grams: Double,
    val kcal: Double,
    val slot: String,
    val id: String = uid(),
)

@Serializable
data class LocalRule(
    val place: String = "",
    val items: List<String> = emptyList(),
    val group: List<String> = emptyList(),
    val source: String = "",
    val checked: String = "",
    val note: String = "",
)

@Serializable
data class Plan(
    val name: String,
    val id: String = uid(),
    val date: String = today(),
    val days: Int = 1,
    val people: Int = 1,
    val trail: String = "",
    val peakKey: String = "",
    val access: String = "",
    val rain: Boolean = false,
    val cold: Boolean = false,
    val night: Boolean = false,
    val camp: Boolean = false,
    val schedule: String = "",
    val extra: List<String> = emptyList(),
    val choices: Map<String, Choice> = emptyMap(),
    val prep: Set<String> = emptySet(),
    val costs: List<Cost> = emptyList(),
    val meals: List<Meal> = emptyList(),
    val budget: Long = 0,
    val template: Boolean = false,
    val closed: Boolean = false,
    val notes: String = "",
    val weather: String = "",
    val emergency: String = "",
    val reminders: List<String> = emptyList(),
    val manager: String = "",
    val localRule: LocalRule? = null,
    val contactAt:Long=0,
    val contactAlerted:Boolean=false,
    val contactDone:Boolean=false,
    val escapeTrail:String="",
    val plannedMinutes:Long=0,
    val team:List<PartnerLoad> = emptyList(),
    val daily:Map<Int,DailyNeed> = emptyMap(),
) {
    val lastDate
        get() = runCatching {
            LocalDate.parse(date).plusDays(days.toLong() - 1).toString()
        }.getOrDefault(date)

    val totalCost
        get() =
            costs
                .sumOf {
                    if (it.group) it.amount.toDouble() / people.coerceAtLeast(1)
                    else it.amount.toDouble()
                }
                .toLong()

    fun duplicate(asTemplate: Boolean, title: String = name) =
        copy(
            name = title,
            id = uid(),
            template = asTemplate,
            contactAt=0,contactAlerted=false,contactDone=false,
            date = today(),
            choices = choices.mapValues { it.value.copy(packed = false, confirmed = false) },
            prep = emptySet(),
            costs = emptyList(),
            closed = false,
        )
}

@Serializable
data class PackedGear(
    val id: String,
    val name: String,
    val qty: Double,
    val grams: Double,
    val worn: Boolean,
    val consumable: Boolean,
    val kind: String,
    val unit: String = "",
)

@Serializable
data class Hike(
    val name: String,
    val id: String = uid(),
    val plan: String = "",
    val trail: String = "",
    val started: Long = now(),
    val end: Long = 0,
    val last: Long = started,
    val activeTime: Long = 0,
    val paused: Boolean = false,
    val segment: Int = 0,
    val mode: Int = 1,
    val autoPause: Boolean = false,
    val length: Double = 0.0,
    val up: Double = 0.0,
    val down: Double = 0.0,
    val moving: Long = 0,
    val top: Double? = null,
    val bottom: Double? = null,
    val plannedMeters: Double = 0.0,
    val packed: List<PackedGear> = emptyList(),
    val used: Set<String> = emptySet(),
    val consumed: Map<String, Double> = emptyMap(),
    val stockApplied: Boolean = false,
    val journal: String = "",
    val weather: String = "",
    val surface: String = "",
    val rating: Int = 0,
    val photos: List<String> = emptyList(),
    val favorite: Boolean = false,
    val peakKey: String = "",
    val reached: Boolean = false,
    val next: String = "",
    val startBattery: Int = -1,
    val endBattery: Int = -1,
    val targetPin: String = "",
    val returnCount: Int = 0,
    val turnAt: Long = 0,
    val alerts: Map<String, Long> = emptyMap(),
    val progressHint: Double? = null,
    val pinRadius: Int = 0,
    val repeatPin: Boolean = false,
    val pinExited: Boolean = false,
    val visitTimes: Map<String,List<Long>> = emptyMap(),
    val shoeId: String = "",
    val shoeName: String = "",
    val nextShoe: String = "",
    val nextShoeName: String = "",
    val swapMeters: Double = 0.0,
    val report: ProgressReport? = null,
    val skyChanges: List<SkyChange> = emptyList(),
    val powerLog: Map<Int,DrawLog> = emptyMap(),
    val reliable: Geo? = null,
    val onCourse: Geo? = null,
    val acceptedCount:Int?=null,
    val powerReset:Boolean=false,
    val escapeTrail:String="",
    val usingExit:Boolean=false,
    val plannedMinutes:Long=0,
    val feedback:Map<String,String> = emptyMap(),
    val forgotten:List<String> = emptyList(),
) {
    val navigationId get() = if (usingExit && escapeTrail.isNotBlank()) escapeTrail else trail

    val done
        get() = end > 0

    val load
        get() = packed.filterNot { it.worn }.sumOf { it.grams }
}

@Serializable
data class DashboardLayout(val order: List<Int> = listOf(0,1,2), val format: Int = 0)

@Serializable
data class Profile(
    val name: String = "Haula",
    val weight: Double = 0.0,
    val packLimit: Double = 0.0,
    val emergency: String = "",
    val theme: Int = 0,
    val mode: Int = 1,
    val offRoute: Double = 55.0,
    val autoPause: Boolean = true,
    val vibration: Boolean = true,
    val showRelief: Boolean = true,
    val showPeaks: Boolean = true,
    val showPins: Boolean = true,
    val showPlaces: Boolean = false,
    val showHistory: Boolean = false,
    val saved: Set<String> = emptySet(),
    val backup: Long = 0,
    val trackingScreen: Int = 0,
    val showContours: Boolean = true,
    val adaptive: Boolean = true,
    val voice: Boolean = false,
    val waterMinutes: Int = 0,
    val foodMinutes: Int = 0,
    val restMinutes: Int = 0,
    val medical: String = "",
    val gradient: Boolean = false,
    val nightMap: Boolean = false,
    val lowBattery: Int = 20,
    val showReferences: Boolean = true,
    val localRules: Map<String, LocalRule> = emptyMap(),
    val highlightPaths: Boolean = true,
    val dashboard: List<Int> = listOf(0,1,2),
    val dashboards: Map<Int,DashboardLayout> = emptyMap(),
    val shoeChecks: Map<String,Int> = emptyMap(),
    val reportMinutes: Int = 0,
    val reportMeters: Int = 0,
    val reportVibration: Boolean = false,
    val mapGroup: String = "",
    val fieldChecks: Map<Int,FieldReading> = emptyMap(),
    val cameraFloor: Int = 0,
    val densityProbe: Boolean = false,
    val field: FieldSetup = FieldSetup(),
    val shortcuts: List<String> = emptyList(),
)

@Serializable
data class Library(
    val profile: Profile = Profile(),
    val gear: List<Gear> = emptyList(),
    val plans: List<Plan> = emptyList(),
    val pins: List<Pin> = emptyList(),
    val hikes: List<Hike> = emptyList(),
    val trails: List<Trail> = emptyList(),
) {
    val current
        get() = hikes.firstOrNull { !it.done }

    val history
        get() = hikes.filter { it.done }.sortedByDescending { it.started }

    val future
        get() = plans.filter { !it.template && !it.closed }.sortedBy { it.date }

    fun trail(id: String) = trails.firstOrNull { it.id == id }

    fun plan(id: String) = plans.firstOrNull { it.id == id }
}

val trackingModes = listOf("Rinci", "Seimbang", "Hemat", "Ekspedisi")
val intervals = listOf(2, 6, 20, 45)
