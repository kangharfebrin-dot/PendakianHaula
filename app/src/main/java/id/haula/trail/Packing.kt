package id.haula.trail

import kotlin.math.abs

data class RuleSource(
    val label: String,
    val url: String,
    val personal: String,
    val group: String,
    val notice: String,
)

val generalRule =
    RuleSource(
        "Panduan umum • NPS",
        "https://www.nps.gov/grsm/planyourvisit/hiking.htm",
        "",
        "",
        "Panduan perlengkapan umum. Cocokkan dengan medan dan aturan setempat.",
    )
val references =
    listOf(
        RuleSource(
            "Kerinci",
            "https://bams.jambiprov.go.id/legenda-gunung-kerinci-dan-keindahan-danaunya/",
            "Carrier|Kantong tidur|Matras|Jaket hangat|Jas hujan|Lampu kepala|P3K|Makanan|Kantong sampah",
            "Tenda|Kompor",
            "Saran dari portal Pemprov Jambi, bukan konfirmasi aturan terbaru TNKS. Periksa persyaratan langsung ke pengelola.",
        ),
        RuleSource(
            "Ciremai",
            "https://tngciremai.menlhk.go.id/wp-content/uploads/2020/08/Protap-Pendakian-TNGC_Final.pdf#page=31",
            "Carrier|Rain cover|Kantong tidur|Dry bag|Botol air|Jas hujan|Kupluk|Matras|Sepatu|Kaus kaki|Topi|Lampu kepala|Jaket hangat|Pakaian lapangan|Baju ganti|Sarung tangan|Ikat pinggang|Makanan|Obat pribadi|Air|Alat makan|Alat ibadah|Pemantik",
            "Tenda|Tali|Alat masak|Kompor|P3K|Peluit|Pisau lipat|Kompas|Peta",
            "Protap TNGC, lampiran perlengkapan. Dokumen menyebut air ≥5 L per orang dan dua set baju ganti. Cek ketentuan jalur dan kebutuhan aktual.",
        ),
        RuleSource(
            "Rinjani",
            "https://www.rinjaninationalpark.id/ebook/831b5b80-b702-11ed-afe8-ff8f37b3b9d5/download#page=15",
            "Matras|Kantong tidur|Trekking pole|Lampu kepala|Obat pribadi|Makanan|Jaket hangat|Pakaian lapangan|Sepatu|Buff|Sarung tangan|Kacamata|Pembersih tangan",
            "Tenda|Kompor|Alat masak",
            "Arsip SOP era pandemi. Termasuk pemeriksaan logistik dan barang berpotensi sampah. Konfirmasi ulang ke TNGR.",
        ),
        RuleSource(
            "Semeru",
            "https://bromotenggersemeru.org/form/home/",
            "Sepatu|Sandal|Pakaian lapangan|Kaus kaki|Topi|Jaket hangat|Carrier|Jas hujan|Kantong tidur|Matras|Lampu kepala",
            "Alat masak|Tenda",
            "Daftar pada portal pemesanan TNBTS. Periksa batas area yang diizinkan dan ketentuan terbaru.",
        ),
    )

fun matchRule(text: String) = references.firstOrNull {
    text.contains(it.label, true) || (it.label == "Ciremai" && (text.contains("Ceremai", true) || text.contains("Cereme", true)))
}

fun Plan.reference() =
    if (manager.isBlank()) matchRule("$name $access")
    else references.firstOrNull { it.label == manager }

fun Plan.placeKey() = peakKey.ifBlank { name.trim().lowercase() }

val preChecks =
    listOf(
        "Cek pembukaan jalur, izin dan syarat kesehatan",
        "Periksa cuaca, bahaya dan batas waktu kembali",
        "Konfirmasi transportasi serta logistik",
        "Siapkan identitas dan bukti registrasi",
        "Bagikan rencana dan jadwal pulang ke kontak darurat",
        "Uji GPS, baterai, peta serta cadangan navigasi",
        "Periksa kapasitas air dan sumber yang terverifikasi",
        "Konfirmasi alat regu dan periksa kembali isi tas",
    )
val everyday =
    "Carrier|Sepatu|Pakaian lapangan|Kaus kaki|Jaket hangat|Jas hujan|Lampu kepala|Baterai cadangan|Peta|Kompas|P3K|Obat pribadi|Air|Botol air|Makanan|Peluit|Perlindungan darurat|Tabir surya|Topi|Kantong sampah|Kit reparasi"
val camping =
    "Tenda|Kantong tidur|Matras|Kompor|Bahan bakar|Alat masak|Pemantik|Alat makan|Baju ganti"
val extras =
    "Trekking pole|Rain cover|Dry bag|Kupluk|Sarung tangan|Powerbank|Filter air|Sandal|Kacamata|Buff|Tali|Kamera|Kursi|Hammock|Flysheet|Tisu|Telepon|Kabel|Dokumen|Lainnya"
val gearKinds =
    (listOf(everyday, camping, extras) + references.flatMap { listOf(it.personal, it.group) })
        .flatMap { it.split('|') }
        .distinct()
        .sorted()
val shareable =
    setOf(
        "Tenda",
        "Alat masak",
        "Kompor",
        "Bahan bakar",
        "Flysheet",
        "Tali",
        "Filter air",
        "Kit reparasi",
    )
val wearable = setOf("Sepatu", "Pakaian lapangan", "Kaus kaki", "Topi", "Ikat pinggang")
val consumables =
    setOf(
        "Air",
        "Bahan bakar",
        "Makanan",
        "Baterai cadangan",
        "Tisu",
        "Pembersih tangan",
        "Tabir surya",
    )
val economic = setOf("Kamera", "Hammock", "Kursi", "Sandal")
val aliases =
    mapOf(
        "headlamp" to "Lampu kepala",
        "sleeping bag" to "Kantong tidur",
        "raincoat" to "Jas hujan",
        "backpack" to "Carrier",
        "daypack" to "Carrier",
        "nesting" to "Alat masak",
        "senter" to "Lampu kepala",
        "gas" to "Bahan bakar",
        "water" to "Air",
        "jaket" to "Jaket hangat",
        "poles" to "Trekking pole",
        "emergency blanket" to "Perlindungan darurat",
        "kaos kaki" to "Kaus kaki",
        "ponco" to "Jas hujan",
    )

fun inferKind(name: String): String? =
    (aliases + gearKinds.associateBy { it.lowercase() })
        .entries
        .sortedByDescending { it.key.length }
        .firstOrNull { Regex("(?i)\\b" + Regex.escape(it.key) + "\\b").containsMatchIn(name) }
        ?.value

data class PackingRow(
    val key: String,
    val priority: String,
    val group: Boolean,
    val item: Gear?,
    val choice: Choice,
    val state: String,
    val minimum: Double = 0.0,
) {
    val external
        get() = choice.owner.isNotBlank()

    val ready
        get() = state == "Siap"

    val packed
        get() =
            ready &&
                if (external) choice.confirmed
                else choice.packed && choice.packedState == fingerprint()

    val grams
        get() = if (external) 0.0 else (item?.weight ?: 0.0) * choice.quantity

    val volume
        get() =
            if (external || choice.worn || key == "Carrier") 0.0
            else (item?.volume ?: 0.0) * choice.quantity

    val label
        get() = if (external) choice.owner else item?.name ?: "Belum ada di inventaris"

    fun fingerprint() = "${item?.id}|${choice.quantity}|${choice.worn}|${item?.unit}"

    fun snapshot() =
        item
            ?.takeIf { !external && packed }
            ?.let {
                PackedGear(it.id, it.name, choice.quantity, grams, choice.worn, it.consumable, key, it.unit)
            }
}

fun convertAmount(qty: Double, from: String, to: String): Double? =
    when {
        from == to || from.isEmpty() -> qty
        from == "liter" && to == "ml" -> qty * 1000
        from == "ml" && to == "liter" -> qty / 1000
        else -> null
    }

fun Hike.stockDebit(g: Gear): Double? {
    val item = packed.firstOrNull { it.id == g.id && it.consumable } ?: return null
    val qty = consumed[g.id] ?: 0.0
    if (!g.consumable || qty !in 0.0..item.qty) return null
    return convertAmount(qty, item.unit, g.unit)?.takeIf { it <= g.stock + 1e-7 }
}

data class Packing(val rows: List<PackingRow>) {
    val ready
        get() = rows.count { it.ready }

    val packed
        get() = rows.count { it.packed }

    val volume
        get() = rows.sumOf { it.volume }

    val capacity
        get() = rows.firstOrNull { it.key == "Carrier" && !it.external }?.item?.capacity ?: 0.0

    val weight
        get() = rows.filterNot { it.choice.worn }.sumOf { it.grams }

    val packedWeight
        get() = rows.filter { it.packed && !it.choice.worn }.sumOf { it.grams }

    fun outstanding(title: String): String = buildString {
        appendLine(title)
        rows.filterNot { it.packed }.forEach { r ->
            append("• " + r.key)
            if (r.external) append(" • " + r.choice.owner)
            else if (r.item != null) append(" • " + r.label + " (" + num(r.choice.quantity, 4) + " " + r.item.unit + ")")
            append(" — " + if (r.ready) "Belum dikemas" else r.state)
            if (!r.ready && r.choice.action.isNotBlank()) append(" • " + r.choice.action)
            appendLine()
        }
    }.trim()

    val worn
        get() = rows.filter { it.choice.worn }.sumOf { it.grams }

    val base
        get() = rows.filterNot { it.choice.worn || it.item?.consumable == true }.sumOf { it.grams }

    val unknown
        get() = rows.any { !it.external && (it.item == null || it.grams <= 0) }

    val volumeIncomplete
        get() = rows.any {
            !it.external && !it.choice.worn && it.key != "Carrier" && it.volume <= 0
        }
}

fun packing(plan: Plan, gear: List<Gear>, stats: Stats? = null): Packing {
    val source = plan.reference()
    val required =
        (source?.personal.orEmpty() + "|" + source?.group.orEmpty()).split('|').filter {
            it.isNotBlank()
        }
    val shared = shareable + source?.group.orEmpty().split('|') + plan.localRule?.group.orEmpty()
    val categories = linkedMapOf<String, String>()
    fun add(keys: String, priority: String) {
        keys.split('|').filter(String::isNotBlank).forEach { categories.putIfAbsent(it, priority) }
    }
    plan.localRule?.items?.forEach { add(it, "Catatan lokal") }
    required.forEach { add(it, "Rujukan " + source?.label) }
    add(everyday, "Esensial")
    if (plan.camp) add(camping, "Bermalam")
    if (plan.rain) add("Rain cover|Dry bag|Baju ganti", "Hujan")
    if (plan.cold || (stats?.high ?: 0.0) >= 2500.0)
        add("Kupluk|Sarung tangan|Baju ganti", "Dingin / tinggi")
    if (plan.night || plan.days > 1) add("Powerbank|Kabel", "Daya ekstra")
    if ((stats?.up ?: 0.0) > 700 || (stats?.distance ?: 0.0) > 10000)
        add("Trekking pole", "Saran rute")
    if (plan.days > 1) add("Filter air|Pembersih tangan", "Beberapa hari")
    plan.extra.forEach { add(it, "Tambahan") }
    val date = maxOf(today(), plan.lastDate)
    var liters = 0.0
    var grams = 0.0
    // Resolve the backpack last, using packed volume where it is known.
    val rows =
        categories.entries
            .sortedBy { it.key == "Carrier" }
            .map { (key, priority) ->
                val saved = plan.choices[key]
                val candidates = gear.filter { it.kind == key }
                val min =
                    when {
                        key == "Air" && source?.label == "Ciremai" -> 5.0
                        key == "Baju ganti" && source?.label == "Ciremai" -> 2.0
                        else -> 0.0
                    }
                fun quantity(g: Gear?) = if (key == "Air" && g?.unit == "ml") min * 1000 else min
                fun requested(g: Gear) = if (saved == null) quantity(g).coerceAtLeast(1.0)
                    else convertAmount(saved.quantity, saved.unit, g.unit) ?: Double.MAX_VALUE
                val item =
                    if (!saved?.gear.isNullOrBlank()) candidates.find { it.id == saved?.gear }
                    else
                        candidates
                            .sortedWith(
                                compareBy<Gear> { it.state(date) != "Siap" }
                                    .thenBy {
                                        it.stock < requested(it)
                                    }
                                    .thenBy {
                                        key == "Carrier" &&
                                            (it.capacity <= 0 || it.capacity < liters || (it.maxLoad > 0 && grams > it.maxLoad * 1000))
                                    }
                                    .thenBy { key == "Carrier" && it.maxLoad <= 0 }
                                    .thenBy {
                                        if (key == "Carrier" && liters > it.capacity) -it.capacity
                                        else 0.0
                                    }
                                    .thenBy { it.weight.takeIf { n -> n > 0 } ?: Double.MAX_VALUE }
                            )
                            .firstOrNull()
                val converted = if (saved != null && item != null)
                    convertAmount(saved.quantity, saved.unit, item.unit) else null
                val choice =
                    if (saved == null) Choice(
                        quantity = quantity(item).coerceAtLeast(1.0),
                        worn = key in wearable, unit = item?.unit.orEmpty(),
                    ) else if (converted != null && item != null)
                        saved.copy(quantity = converted, unit = item.unit)
                    else saved
                val state =
                    when {
                        choice.owner.isNotBlank() ->
                            if (choice.confirmed) "Siap" else "Menunggu konfirmasi"
                        item == null ->
                            if (!saved?.gear.isNullOrBlank()) "Pilih ulang barang"
                            else "Belum punya"
                        item.state(date) != "Siap" -> item.state(date)
                        key == "Air" && item.unit !in listOf("liter", "ml") ->
                            "Gunakan liter atau ml"
                        saved != null && converted == null -> "Periksa satuan"
                        choice.quantity <= 0 -> "Atur jumlah"
                        choice.quantity < quantity(item) -> "Di bawah rujukan"
                        item.stock + 1e-7 < choice.quantity ->
                            "Kurang " + num(abs(choice.quantity - item.stock)) + " " + item.unit
                        item.kind == "Carrier" && item.capacity > 0 && item.capacity < liters ->
                            "Volume melebihi kapasitas"
                        item.kind == "Carrier" && item.maxLoad > 0 && grams > item.maxLoad * 1000 ->
                            "Berat isi melebihi batas tas"
                        item.consumable && saved == null && min == 0.0 -> "Tentukan kebutuhan"
                        else -> "Siap"
                    }
                PackingRow(key, priority, key in shared, item, choice, state, quantity(item)).also {
                    liters += it.volume
                    if (!it.choice.worn) grams += it.grams
                }
            }
    return Packing(rows.sortedBy { categories.keys.indexOf(it.key) })
}
