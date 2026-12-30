package id.haula.trail

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.altitude.AltitudeConverter
import android.media.MediaPlayer
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.*
import kotlinx.coroutines.*

/** Local clock estimates following NOAA's fractional-year approximation, level horizon. */
fun daylight(at: Geo, date: LocalDate, zone: ZoneId = ZoneId.systemDefault(), zenith: Double = 90.833): Pair<String,String>? {
    val g = 2.0 * PI * (date.dayOfYear - 1) / date.lengthOfYear()
    val eq = 229.18 * (.000075 + .001868*cos(g) - .032077*sin(g) - .014615*cos(2*g) - .040849*sin(2*g))
    val dec = .006918 - .399912*cos(g) + .070257*sin(g) - .006758*cos(2*g) +
        .000907*sin(2*g) - .002697*cos(3*g) + .00148*sin(3*g)
    val lat = Math.toRadians(at.lat)
    val angle = cos(Math.toRadians(zenith)) / (cos(lat)*cos(dec)) - tan(lat)*tan(dec)
    if (angle !in -1.0..1.0) return null
    val half = Math.toDegrees(acos(angle)) * 4
    val noon = 720 - 4*at.lon - eq
    fun stamp(min: Double) = date.atStartOfDay(ZoneOffset.UTC).plusMinutes(min.roundToLong())
        .withZoneSameInstant(zone).format(DateTimeFormatter.ofPattern("HH:mm"))
    return stamp(noon-half) to stamp(noon+half)
}

fun remainingBattery(h: Hike, battery: Int): String {
    if (h.powerReset) return "Estimasi daya ditahan sejak pengisian."
    val drop = h.startBattery - battery
    if (drop < 2 || h.activeTime < 600000 || battery !in 1..100)
        return "Estimasi daya menunggu 10 menit aktif dan penurunan 2%."
    return "Perkiraan daya ±${num(h.activeTime / 3600000.0 * battery / drop, 1)} jam jika pemakaian tetap."
}

fun gpsInterval(h: Hike, p: Profile, idle: Boolean, off: Boolean, battery: Int): Int {
    val base = intervals[h.mode]
    return when {
        !p.adaptive -> base
        off -> min(6, base)
        idle || battery in 0..p.lowBattery -> min(45, max(12, base*2))
        else -> base
    }
}

data class Reminder(val key: String, val text: String, val id: Int, val stamp: Long)

fun reminders(h: Hike, p: Profile, wall: Long): List<Reminder> = buildList {
    if (h.turnAt > 0 && wall >= h.turnAt && h.alerts["turn"] != h.turnAt)
        add(Reminder("turn", "Waktu putar balik telah tiba.", 81, h.turnAt))
    if (h.paused) return@buildList
    fun repeatEvery(key: String, minutes: Int, name: String, id: Int) {
        if (minutes <= 0) return
        val period = minutes * 60000L
        if (h.activeTime - (h.alerts[key] ?: 0L) >= period)
            add(Reminder(key, name, id, h.activeTime))
    }
    repeatEvery("water", p.waterMinutes, "Pengingat minum", 82)
    repeatEvery("food", p.foodMinutes, "Pengingat makan", 83)
    repeatEvery("rest", p.restMinutes, "Pengingat istirahat", 84)
}

class Voice(private val ctx: Context) {
    private var player: MediaPlayer? = null
    private val pending = ArrayDeque<Int>()
    fun play(id: Int) {
        if (id in pending) return
        if (id == 78 || id == 81) pending.addFirst(id) else pending.addLast(id)
        if (player == null) next()
    }
    private fun next() {
        player?.release()
        player = null
        val sound = when (pending.removeFirstOrNull() ?: return) {
            78 -> R.raw.alert_route
            79 -> R.raw.alert_battery
            80 -> R.raw.alert_gps
            81 -> R.raw.alert_turn
            82 -> R.raw.alert_water
            83 -> R.raw.alert_food
            84 -> R.raw.alert_rest
            85 -> R.raw.alert_post
            else -> R.raw.alert_sample
        }
        runCatching {
            player = MediaPlayer.create(ctx, sound) ?: error("Audio")
            player?.apply {
                setOnCompletionListener { next() }
                setOnErrorListener { _,_,_ -> next(); true }
                start()
            }
        }.onFailure { stop() }
    }
    fun stop() {
        pending.clear()
        player?.release()
        player = null
    }
}

data class Milestone(val pin: Pin, val along: Double, val index: Int, val leg: Int, val offset: Double = 0.0)

// Avoid O(points * pins) work for large tracks. Grid bins span each segment's extent.
fun itinerary(t: Trail): List<Milestone> = nearRoute(t.points, t.pins, 100.0, repeated=true)

/** Project candidates onto individual segments. A result is a proximity hit,
 * not a route to a facility. Repeated passes keep the nearest occurrence. */
internal fun nearRoute(
    points: List<Geo>,
    candidates: List<Pin>,
    radius: Double,
    repeated: Boolean = false,
    checkActive: () -> Unit = {},
): List<Milestone> {
    require(radius in 0.0..500.0)
    if (points.isEmpty() || candidates.isEmpty()) return emptyList()
    val course = Course(points)
    val bins = mutableMapOf<Long, MutableList<Int>>()
    fun key(x: Int, y: Int) = (x.toLong() shl 32) xor (y.toLong() and 0xffffffffL)
    fun cell(v: Double) = floor(v*250).toInt()
    candidates.forEachIndexed { i, pin -> bins.getOrPut(key(cell(pin.at.lon), cell(pin.at.lat))) { mutableListOf() }.add(i) }
    val found = arrayOfNulls<Milestone>(candidates.size)
    val visits = ArrayList<Milestone>()
    val best = DoubleArray(candidates.size) { radius }
    var leg = 0
    val latMargin = ceil(radius * 250 / 111195.0).toInt()
    for (i in points.indices) {
        if (i % 512 == 0) checkActive()
        val b = points[i]
        val a = if (i == 0 || b.start) b else points[i-1]
        if (i > 0 && b.start) leg++
        val v = (b.lat-a.lat)*111195
        fun test(j: Int) {
            val pin = candidates[j]
            // Use the candidate's latitude, so traversing the very same
            // section backwards cannot change the projection scale.
            val mx = 111195.0 * cos(Math.toRadians(pin.at.lat))
            val u = (b.lon-a.lon)*mx
            val d = u*u+v*v
            val x = (pin.at.lon-a.lon)*mx
            val y = (pin.at.lat-a.lat)*111195
            val k = if (d == 0.0) 1.0 else ((x*u+y*v)/d).coerceIn(0.0,1.0)
            val delta = hypot(x-k*u, y-k*v)
            if (repeated && delta < radius) {
                val last = found[j]
                val before = course.cumulative[max(0,i-1)]
                val along = before + k*(course.cumulative[i]-before)
                if (last != null && (leg != last.leg || along-last.along > 2*radius+1) &&
                    visits.size<20_000) {
                    visits.add(last)
                    best[j]=radius
                    found[j]=null
                }
            }
            if (delta < best[j] && (found[j] == null || best[j] - delta > .001)) {
                best[j] = delta
                val before = course.cumulative[max(0,i-1)]
                found[j] = Milestone(pin, before + k*(course.cumulative[i]-before), i, leg, delta)
            }
        }
        val latitude = min(85.0, max(abs(a.lat), abs(b.lat)) + radius / 111195.0)
        val margin = ceil(radius * 250 / (111195.0 * cos(Math.toRadians(latitude)))).toInt()
        val xs = cell(min(a.lon,b.lon))-margin..cell(max(a.lon,b.lon))+margin
        val ys = cell(min(a.lat,b.lat))-latMargin..cell(max(a.lat,b.lat))+latMargin
        if ((xs.last-xs.first+1L)*(ys.last-ys.first+1) > 256) candidates.indices.forEach(::test)
        else for (x in xs) for (y in ys) bins[key(x,y)]?.forEach(::test)
    }
    return (visits+found.filterNotNull()).sortedBy { it.along }
}

fun nextStop(stops: List<Milestone>, points: List<Geo>, match: Match): Milestone? {
    val target = stops.firstOrNull { it.along > match.covered + 5 && it.index >= match.index } ?: return null
    if ((match.index+1..target.index).any { points[it].start }) return null
    return target
}

fun eta(h: Hike, left: Double): String {
    val measured = h.moving >= 120000 && h.length > 50
    val rate = if (measured) h.length / h.moving * 3600 else 3.0
    val minutes = ceil(left * .06 / rate).toInt()
    return "±$minutes mnt • ${num(rate,1)} km/j" + if (measured) "" else " asumsi"
}

object MslAltitude {
    private val cellUndulations = ConcurrentHashMap<Long, Double>()
    private val pendingCells = ConcurrentHashMap.newKeySet<Long>()

    private fun cellKey(lat: Double, lon: Double): Long =
        ((lat * 20.0).roundToLong() shl 32) xor ((lon * 20.0).roundToLong() and 0xffffffffL)

    fun resolve(ctx: Context, location: Location, scope: CoroutineScope? = null): Double? {
        if (!location.hasAltitude()) return null
        val raw = location.altitude
        if (!raw.isFinite() || raw !in -1000.0..10000.0) return null
        val lat = location.latitude
        val lon = location.longitude
        val key = cellKey(lat, lon)
        if (Build.VERSION.SDK_INT >= 34 && location.hasMslAltitude()) {
            val msl = location.mslAltitudeMeters
            if (msl.isFinite()) {
                cellUndulations[key] = raw - msl
                return msl
            }
        }
        val exact = cellUndulations[key]
        if (exact != null) return raw - exact
        if (Build.VERSION.SDK_INT >= 34 && scope != null && pendingCells.add(key)) {
            val app = ctx.applicationContext
            scope.launch(Dispatchers.IO) {
                try {
                    val probe =
                        Location("gps").apply {
                            latitude = lat
                            longitude = lon
                            altitude = 1000.0
                        }
                    AltitudeConverter().addMslAltitudeToLocation(app, probe)
                    if (probe.hasMslAltitude() && probe.mslAltitudeMeters.isFinite()) {
                        cellUndulations[key] = 1000.0 - probe.mslAltitudeMeters
                    }
                } catch (_: Throwable) {
                } finally {
                    pendingCells.remove(key)
                }
            }
        }
        return wgs84ToMsl(raw, lat, lon)
    }
}

internal fun Context.ensureAlertChannel(): NotificationManager =
    getSystemService(NotificationManager::class.java).also { nm ->
        nm.createNotificationChannel(
            NotificationChannel("warning", "Peringatan jalur", NotificationManager.IMPORTANCE_HIGH)
        )
    }

private fun Context.trackLaunchIntent(): PendingIntent =
    PendingIntent.getActivity(
        this,
        0,
        (packageManager.getLaunchIntentForPackage(packageName)
                ?: Intent(this, MainActivity::class.java))
            .setAction("TRACK")
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

fun Context.syncTurnAlarm(hike: Hike?) {
    val am = getSystemService(AlarmManager::class.java) ?: return
    val pi =
        PendingIntent.getBroadcast(
            this,
            81,
            Intent(this, AlarmReceiver::class.java).setAction("TURN_ALARM"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    runCatching { am.cancel(pi) }
    if (hike == null || hike.done || hike.turnAt <= 0L || hike.alerts["turn"] == hike.turnAt) {
        return
    }
    val triggerAt = max(hike.turnAt, now() + 1000L)
    runCatching {
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }
    }
}

suspend fun handleTurnAlarm(ctx: Context): Boolean {
    withTimeoutOrNull(8_000L) { while (!ctx.store.ready.value) delay(25) }
    val h = ctx.store.data.current ?: return false
    if (h.done || h.turnAt <= 0L || now() < h.turnAt - 5_000L || h.alerts["turn"] == h.turnAt) {
        return false
    }
    ctx.store.updateHike(h.id) { it.copy(alerts = it.alerts + ("turn" to h.turnAt)) }
    ctx.store.flush()
    val nm = ctx.ensureAlertChannel()
    nm.notify(
        81,
        Notification.Builder(ctx, "warning")
            .setSmallIcon(R.drawable.track_icon)
            .setContentTitle("Haula • Periksa perjalanan")
            .setContentText("Waktu putar balik telah tiba.")
            .setContentIntent(ctx.trackLaunchIntent())
            .setAutoCancel(true)
            .build(),
    )
    if (ctx.store.data.profile.vibration) {
        @Suppress("DEPRECATION")
        ctx.getSystemService(Vibrator::class.java)
            ?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 220, 180, 220), -1))
    }
    if (ctx.store.data.profile.voice) Voice(ctx).play(81)
    return true
}

suspend fun handleBootRecovery(ctx: Context): Boolean {
    withTimeoutOrNull(8_000L) { while (!ctx.store.ready.value) delay(25) }
    val h = ctx.store.data.current ?: return false
    if (h.done) return false
    ctx.syncTurnAlarm(h)
    val nm = ctx.ensureAlertChannel()
    nm.notify(
        86,
        Notification.Builder(ctx, "warning")
            .setSmallIcon(R.drawable.track_icon)
            .setContentTitle("Haula • Rekaman belum selesai")
            .setContentText("${h.name} (${km(h.length)}) tersimpan. Ketuk untuk lanjutkan rekaman.")
            .setContentIntent(ctx.trackLaunchIntent())
            .setAutoCancel(true)
            .build(),
    )
    return true
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val contact=intent?.action==CONTACT_DUE
        if (!contact && intent?.action != "TURN_ALARM") return
        val pending = goAsync()
        CoroutineScope(Dispatchers.Main.immediate).launch {
            try {
                if (contact) checkContact(context.applicationContext) else handleTurnAlarm(context.applicationContext)
            } finally {
                pending?.finish()
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val act = intent?.action
        if (act != Intent.ACTION_BOOT_COMPLETED && act != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.Main.immediate).launch {
            try {
                handleBootRecovery(context.applicationContext)
                checkContact(context.applicationContext)
            } finally {
                pending?.finish()
            }
        }
    }
}
