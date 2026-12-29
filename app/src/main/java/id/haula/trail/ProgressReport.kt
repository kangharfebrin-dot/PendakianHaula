package id.haula.trail

import android.app.NotificationManager
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import kotlinx.serialization.Serializable

@Serializable
data class ProgressReport(
    val timestamp: Long, val distanceMeters: Double, val active: Long, val moving: Long,
    val ascent: Double, val battery: Int,
) {
    fun label(): String {
        val power = if (battery in 0..100) "$battery%" else "—"
        return km(distanceMeters) + " • gerak " + clock(moving) + " • naik " + meters(ascent) + " • baterai " + power
    }
}

internal val reportDistances = listOf(500,1000,2000,5000)
internal val reportDurations = listOf(10,15,30,45,60,90,120)

internal fun nextReport(h: Hike, profile: Profile, power: Int, at: Long): ProgressReport? {
    if (h.paused || h.done || !h.length.isFinite() || h.length < 0 || !h.up.isFinite()) return null
    val last = h.report
    val step = profile.reportMeters
    val period = profile.reportMinutes * 60000L
    val crossed = when {
        step in reportDistances -> (h.length/step).toLong() > ((last?.distanceMeters ?: 0.0)/step).toLong()
        profile.reportMinutes in reportDurations -> h.activeTime/period > (last?.active ?: 0L)/period
        else -> false
    }
    return if (!crossed) null else ProgressReport(at,h.length,h.activeTime,h.moving,h.up,power)
}

internal fun Context.canShowReports(): Boolean {
    val n = getSystemService(NotificationManager::class.java)
    return n.areNotificationsEnabled() && n.getNotificationChannel("tracking")?.importance != NotificationManager.IMPORTANCE_NONE
}

@Composable
internal fun ReportSettings() {
    val profile=lib.profile
    val db=repo
    val mode=when {
        profile.reportMeters in reportDistances -> 1
        profile.reportMinutes in reportDurations -> 2
        else -> 0
    }
    Panel {
        Section("Ringkasan otomatis")
        Choices(listOf("Mati","Jarak","Waktu aktif"),mode) { i ->
            if (i!=mode) db.editProfile { it.copy(reportMeters=if (i==1) 1000 else 0,reportMinutes=if (i==2) 15 else 0) }
        }
        if (mode==1) Choices(reportDistances.map { trailDistance(it.toDouble()) },
            reportDistances.indexOf(profile.reportMeters)) { i ->
            db.editProfile { it.copy(reportMeters=reportDistances[i],reportMinutes=0) }
        }
        if (mode==2) Choices(reportDurations.map { "$it mnt" },reportDurations.indexOf(profile.reportMinutes)) { i ->
            db.editProfile { it.copy(reportMinutes=reportDurations[i],reportMeters=0) }
        }
        Sub("Jarak, waktu bergerak, total naik dan baterai. Jeda manual menghentikan ringkasan.")
        if (mode!=0) {
            SwitchRow("Getar singkat",profile.reportVibration,"Khusus ringkasan. Ikuti juga setelan getar utama.") { on ->
                db.editProfile { it.copy(reportVibration=on) }
            }
            if (!LocalContext.current.canShowReports())
                Note("Notifikasi nonaktif. Ringkasan tetap tersedia di tab Statistik.",true)
        }
    }
}

@Composable
internal fun LatestReport(h: Hike) {
    val p=lib.profile
    if (p.reportMinutes==0 && p.reportMeters==0) return
    val visible=LocalContext.current.canShowReports()
    val report=h.report
    Item("Ringkasan terakhir"+(report?.let { " • "+dateText(it.timestamp,"HH:mm") } ?: ""),
        report?.label() ?: "Belum mencapai interval pertama.",I.Notifications)
    if (!visible) Sub("Notifikasi dimatikan. Ringkasan tersedia di sini.",color=warn)
}
