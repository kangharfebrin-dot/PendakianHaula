package id.haula.trail

/** An overdue, still-open plan remains visible in Plans without hiding today's trip. */
internal fun Library.nextPlan(on: String): Plan? =
    future.firstOrNull { it.lastDate >= on }

internal enum class PackOrder(val label: String) {
    DEFAULT("Urutan awal"), ZONE("Zona tas"), WEIGHT("Terberat"), NAME("A–Z")
}

internal fun PackingRow.location(): String = when {
    external -> "Regu"
    choice.worn -> "Dikenakan"
    key == "Carrier" -> "Tas"
    else -> zone()
}

private val zoneOrder = listOf("Tas", "Dasar", "Dekat punggung", "Tutup", "Saku luar", "Dikenakan", "Regu")

internal fun List<PackingRow>.sortedFor(order: PackOrder): List<PackingRow> = when (order) {
    PackOrder.DEFAULT -> this
    PackOrder.ZONE -> sortedBy { zoneOrder.indexOf(it.location()) }
    PackOrder.WEIGHT -> sortedByDescending { it.grams }
    PackOrder.NAME -> sortedBy { it.key.lowercase() }
}

internal fun PackingRow.matches(text: String): Boolean {
    val query = text.trim()
    return query.isEmpty() || listOf(key, label, location(), priority, item?.brand.orEmpty(), state)
        .any { it.contains(query, ignoreCase = true) }
}

internal val PackingRow.packable get() = ready && !packed && !external && item != null

internal fun Packing.queue(skipped: List<String>): List<PackingRow> {
    val ready = rows.filter { it.packable }.sortedFor(PackOrder.ZONE)
    val order = skipped.withIndex().associate { it.value to (it.index + 1) }
    return ready.sortedBy { order[it.key] ?: 0 }
}

/** Undo exactly one manual confirmation, preserving later changes to unrelated rows. */
internal data class PackChange(val planId: String, val key: String, val before: Choice?, val after: Choice) {
    fun apply(plan: Plan): Plan {
        if (plan.id != planId || plan.choices[key] != before) return plan
        return plan.copy(choices = plan.choices + (key to after))
    }

    fun canUndo(plan: Plan) = plan.id == planId && plan.choices[key] == after

    fun undo(plan: Plan): Plan {
        if (!canUndo(plan)) return plan
        val restored = if (before == null) plan.choices - key else plan.choices + (key to before)
        return plan.copy(choices = restored)
    }
}

internal fun Plan.packChange(row: PackingRow, on: Boolean): PackChange? {
    val choice = when {
        row.external -> row.choice.copy(confirmed = on)
        !row.ready || row.item == null -> return null
        else -> row.choice.copy(packed = on, packedState = if (on) row.fingerprint() else "", gear = row.item.id)
    }
    return PackChange(id, row.key, choices[row.key], choice)
}
