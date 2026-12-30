package id.haula.trail

import android.app.TimePickerDialog
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import java.time.LocalDate

/** Explicit allow-list. Do not include phone numbers, medical details, expenses,
 * photos, checklists or coordinates from other screens in this summary. */
internal fun contactCard(plan: Plan, route: Trail?, date: String, minute: Int, zone: Int,
                         instructions: String, withSchedule: Boolean): String? {
    val deadline = runCatching { LocalDate.parse(date) }.getOrNull() ?: return null
    val first = runCatching { LocalDate.parse(plan.date) }.getOrNull() ?: return null
    if (deadline<first || minute !in 0..1439 || zone !in timeZones.indices || instructions.isBlank()) return null
    val name = if (zone==0) timeZoneAt(0).id else timeZones[zone]
    return buildString {
        appendLine("Rencana pendakian • "+plan.name)
        appendLine(plan.date+" – "+plan.lastDate+" • ${plan.people} orang")
        if (plan.access.isNotBlank()) appendLine("Akses • "+plan.access)
        if (route!=null && route.id==plan.trail) appendLine("Jalur • "+route.name)
        appendLine("Batas memberi kabar • $date "+timeText(minute.toLong())+" "+name)
        appendLine("Jika lewat batas • "+instructions.trim().take(600))
        if (withSchedule && plan.schedule.isNotBlank()) {
            appendLine()
            appendLine("Jadwal yang direncanakan")
            appendLine(plan.schedule.trim())
        }
        appendLine()
        append("Ini rencana sebelum berangkat. Informasi posisi dan waktu tidak diperbarui otomatis.")
    }
}

@Composable
internal fun ContactPanel(plan:Plan,route:Trail?) {
    val v=hub
    val ctx=LocalContext.current
    var open by rememberSaveable(plan.id) { mutableStateOf(v.dest.tool in listOf("N03","S07")) }
    Panel {
        SwitchRow("Kartu untuk kontak",open,"Siapkan rencana dan batas memberi kabar untuk orang tepercaya.") { open=it }
        if (plan.contactAt>0) ContactStatus(plan)
        if (!open) return@Panel
        var date by rememberSaveable(plan.id) { mutableStateOf(plan.lastDate) }
        var minute by rememberSaveable(plan.id) { mutableIntStateOf(-1) }
        var zone by rememberSaveable(plan.id) { mutableIntStateOf(0) }
        var instructions by rememberSaveable(plan.id) { mutableStateOf("") }
        var schedule by rememberSaveable(plan.id) { mutableStateOf(false) }
        DateField("Tanggal memberi kabar",date) { date=it }
        Item("Batas memberi kabar",if (minute<0) "Pilih jam" else timeText(minute.toLong()),I.Schedule) {
            val start=if (minute<0) 16*60 else minute
            TimePickerDialog(ctx,{ _,h,m -> minute=h*60+m },start/60,start%60,true).show()
        }
        Choices(timeZones,zone) { zone=it }
        val stamp=plan.deadline(date,minute,zone)
        if (stamp!=null && stamp>now() && stamp!=plan.contactAt) {
            val permission=ctx.contactPermission()
            Action("Ingatkan di HP",I.Alarm,alt=true) {
                v.db.save(plan.copy(contactAt=stamp,contactDone=false,contactAlerted=false))
                v.message=if (permission) "Batas kabar tersimpan" else "Pengingat tersimpan. Notifikasi belum aktif."
            }
            if (!permission) Sub("Aktifkan notifikasi Haula untuk menerima pengingat saat layar mati.",color=warn)
        }
        Field("Jika belum ada kabar",instructions,multi=true,
            hint="Sepakati siapa yang dihubungi dan titik keluar cadangan") { instructions=it.take(600) }
        if (plan.schedule.isNotBlank()) SwitchRow("Sertakan jadwal",schedule,
            "Periksa kembali informasi pribadi dalam jadwal.") { schedule=it }
        val preview=contactCard(plan,route,date,minute,zone,instructions,schedule)
        if (date<plan.date) Sub("Tanggal lebih awal dari keberangkatan.",color=warn)
        if (preview!=null) {
            Cap("Pratinjau kartu")
            Txt(preview,14,ink)
            Action("Simpan kartu teks",I.FileDownload,alt=true) {
                v.export("Rencana-pendakian.txt") { it.write(preview.toByteArray()) }
            }
        }
        Note("Simpan kartu sebelum keluar. Pengingat lokal bisa terlambat. Haula tidak mengirim pesan atau memanggil bantuan.")
    }
}

@Composable
internal fun ContactStatus(plan:Plan) {
    val db=repo
    val v=hub
    val due=plan.contactAt<=now()
    val text=if (plan.contactDone) "Kabar ditandai selesai" else if (due) "Batas kabar sudah tiba" else "Pengingat memberi kabar"
    Item(text,dateText(plan.contactAt,"d MMM yyyy HH:mm z"),I.Schedule)
    if (!plan.contactDone) Link("Sudah memberi kabar") {
        v.ask("Kabar sudah diberikan?","Hanya menandai rencana ini. Tidak ada pesan terkirim.","Selesai") {
            db.save(plan.copy(contactDone=true))
        }
    }
    Link(if (plan.contactDone) "Hapus penanda selesai" else "Batalkan pengingat") {
        db.save(plan.copy(contactAt=0,contactAlerted=false,contactDone=false))
    }
}
