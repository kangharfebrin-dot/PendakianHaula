package id.haula.trail

import kotlin.math.*
import android.annotation.SuppressLint
import android.app.*
import android.content.*
import android.os.Build
import android.Manifest
import android.content.pm.PackageManager
import java.time.LocalDate
import kotlinx.coroutines.*

internal const val CONTACT_DUE="id.haula.trail.CHECK_IN"
internal fun Plan.deadline(date:String,minutes:Int,zone:Int):Long? {
    if (template || minutes !in 0..1439 || zone !in timeZones.indices || date<this.date) return null
    return runCatching { LocalDate.parse(date).atStartOfDay().plusMinutes(minutes.toLong()).atZone(timeZoneAt(zone))
        .toInstant().toEpochMilli() }.getOrNull()
}
internal fun List<Plan>.nextContact():Long? = asSequence().filter { !it.template && it.contactAt>0 &&
    !it.contactAlerted && !it.contactDone }.minOfOrNull { it.contactAt }

internal fun Context.contactPermission():Boolean {
    val nm=getSystemService(NotificationManager::class.java)
    return (Build.VERSION.SDK_INT<33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED) &&
        nm.areNotificationsEnabled() && nm.getNotificationChannel("warning")?.importance!=NotificationManager.IMPORTANCE_NONE
}

/** One independent alarm for the earliest outstanding check-in. Android may
 * defer it. No phone numbers, coordinates, SMS or outbound network calls. */
internal fun Context.scheduleContact(plans:List<Plan>):Boolean = runCatching {
    val alarms=getSystemService(AlarmManager::class.java)
    val receiver=PendingIntent.getBroadcast(this,91,Intent(this,AlarmReceiver::class.java).setAction(CONTACT_DUE),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    alarms.cancel(receiver)
    val time=plans.nextContact()
    if (time!=null) {
        val at=max(now()+1000L,time)
        if (Build.VERSION.SDK_INT<31 || alarms.canScheduleExactAlarms()) {
            try { alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,receiver) }
            catch (_:SecurityException) { alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,receiver) }
        } else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,receiver)
    }
    if (plans.none { it.contactAlerted && !it.contactDone }) getSystemService(NotificationManager::class.java).cancel(91)
    true
}.getOrDefault(false)

internal fun Plan.needsCheckIn(wall:Long)=
    !template && !contactDone && !contactAlerted && contactAt>0L && contactAt<=wall

@SuppressLint("MissingPermission")
internal suspend fun checkContact(ctx: Context,wall:Long=now()):Int {
    withTimeoutOrNull(7500) { while (!ctx.store.ready.value) delay(25) }
    val store=ctx.store
    if (!store.ready.value) return 0
    var count=0
    synchronized(store) {
        if (store.data.plans.any {it.needsCheckIn(wall)}) store.change { lib ->
            lib.copy(plans=lib.plans.map { p->
                if (p.needsCheckIn(wall)) {
                    count++
                    p.copy(contactAlerted=true)
                } else p
            })
        }
    }
    if (count==0) {ctx.scheduleContact(store.data.plans);return 0}
    val nm=ctx.ensureAlertChannel()
    val launch=PendingIntent.getActivity(ctx,91,
        Intent(ctx,MainActivity::class.java).setAction(CONTACT_DUE).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    if (ctx.contactPermission()) runCatching {
        nm.notify(91,Notification.Builder(ctx,"warning")
            .setSmallIcon(R.drawable.track_icon).setContentTitle("Haula • Waktunya memberi kabar")
            .setContentText("Periksa batas kabar yang telah disepakati. Tidak ada pesan otomatis.")
            .setVisibility(Notification.VISIBILITY_PRIVATE).setContentIntent(launch).setAutoCancel(true).build())
    }
    store.flush()
    return count
}
