package id.haula.trail

import androidx.compose.runtime.*
import kotlinx.coroutines.*

@Composable
internal fun SkySelector(h: Hike) {
    val db = repo
    Cap("Kondisi langit")
    Choices(skyLabels,(h.skyChanges.lastOrNull()?.cover ?: 0).coerceIn(skyLabels.indices)) { cover ->
        db.updateHike(h.id) { it.withCover(cover, now()) }
    }
    Sub("Pilih Tertutup di bawah pepohonan atau atap. Label berlaku untuk bacaan berikutnya sampai diganti.")
}

@Composable
internal fun ReceptionPanel(h: Hike,samples: List<Sample>) {
    val rows by produceState<List<ReceptionRow>>(emptyList(),samples,h.skyChanges) {
        value = withContext(Dispatchers.Default) { receptionProfile(samples,h.skyChanges) }
    }
    if (samples.isNotEmpty()) {
        Cap("Penerimaan GPS")
        Sub("Gerak diperkirakan dari status diam atau kecepatan GPS. Berjalan sekitar 0,35–2,5 m/dtk. Label langit dipilih sendiri di Rekam → Statistik.")
        for ((i,row) in rows.withIndex()) {
            if (i == 3) {
                Line()
                Cap("Menurut kondisi langit")
            }
            if (row.total == 0) {
                Sub(row.name+" • belum ada bacaan")
                continue
            }
            Txt(row.name+" • "+row.usable+"/"+row.total+" posisi layak",14,ink,bold)
            Gauge(row.usable,row.total)
            Sub("Akurasi median "+meters(row.accuracy50)+" • P90 "+meters(row.accuracy90))
        }
        Sub("Posisi layak termasuk saat diam. P90 mencakup 90% perkiraan akurasi Android, termasuk bacaan lemah. Waktu tanpa bacaan tidak masuk perhitungan.")
    }
    Line()
    EnergyPanel(h)
}

@Composable
internal fun EnergyPanel(h: Hike) {
    Cap("Daya menurut sinyal GPS")
    if (h.powerLog.isEmpty()) {
        Sub("Belum ada pengukuran daya saat baterai dipakai. Rekaman lama tidak diberi perkiraan baru.")
        return
    }
    for ((index,label) in signalLabels.withIndex()) {
        val usage = h.powerLog[index] ?: continue
        if (usage.millis <= 0) continue
        val counter = if (usage.counterMs > 0 && usage.microAh > 0)
            " • "+num(usage.microAh/1000.0,1)+" mAh terukur" else ""
        Txt(label+" • "+clock(usage.millis),14,ink,bold)
        Sub("Layar menyala "+clock(usage.screenMs)+" • turun "+usage.levelDrop+" poin %"+counter)
        usage.rate()?.let { Sub("Laju perkiraan $it", color=accent) }
    }
    Sub("Konsumsi seluruh HP saat merekam, termasuk layar dan aplikasi lain. Interval berganti sinyal dihitung terpisah. Pengisian, jeda manual dan celah panjang dilewati. Laju muncul setelah cukup waktu dan penurunan daya.")
}
