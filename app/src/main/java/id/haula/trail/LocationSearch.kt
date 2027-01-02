package id.haula.trail

import android.annotation.SuppressLint
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay

internal data class PositionSearch(
    val current: Location? = null,
    val preview: Location? = null,
    val ageSeconds: Long = 0,
    val sky: SkyReport? = null,
    val enabled: Boolean = false,
    val firstFixMs: Int? = null,
    // A cached position can centre the map immediately. It must never
    // seed motion estimates before the first live receiver callback.
    val liveSample:Boolean=false,
) {
    val satellites: String get() = sky?.let { "${it.used}/${it.total} satelit dipakai" }.orEmpty()
    val message: String get() = when {
        !enabled -> "Aktifkan lokasi presisi dan GPS"
        preview != null -> "Posisi terakhir • ${ageSeconds} dtk lalu • ±${meters(preview.accuracy.toDouble())}"
        satellites.isNotBlank() -> "Mencari GPS • $satellites"
        else -> "Mencari satelit…"
    }
}

private fun Location.age(clock: Long) = clock - elapsedRealtimeNanos / 1_000_000L
private fun Location.usable(clock: Long) = elapsedRealtimeNanos > 0 && hasAccuracy() &&
    usablePreview(age(clock),accuracy) && latitude in -85.0..85.0 && longitude in -180.0..180.0

// A preview is visual context only. The diagnostic and navigation filters stay strict.
private fun Location.mapPreview(clock: Long) = elapsedRealtimeNanos > 0 && hasAccuracy() &&
    accuracy > 0 && accuracy <= 150 && age(clock) >= 0 &&
    latitude in -85.0..85.0 && longitude in -180.0..180.0

internal fun fixAge(seconds: Long) = when {
    seconds >= 86400 -> "${seconds/86400} hari"
    seconds >= 3600 -> "${seconds/3600} jam"
    seconds >= 60 -> "${seconds/60} mnt"
    else -> "${seconds.coerceAtLeast(0)} dtk"
}

/** Never send a last-known fix to the recorder, route guidance or emergency screen. */
@SuppressLint("MissingPermission")
@Composable
internal fun watchPosition(active: Boolean, test: ReceiverCheck? = null, mapOnly: Boolean = false, request: Int = 0): PositionSearch {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var reading by remember(active) { mutableStateOf<Location?>(null) }
    var liveNanos by remember(active) { mutableLongStateOf(-1L) }
    var previous by remember(active) { mutableStateOf<Location?>(null) }
    var sky by remember(active) { mutableStateOf<SkyReport?>(null) }
    var lastReport by remember(active) { mutableLongStateOf(0) }
    var firstFix by remember(active) { mutableStateOf<Int?>(null) }
    var enabled by remember(active) { mutableStateOf(false) }
    var clock by remember(active) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(enabled, active, mapOnly) {
        while (enabled || (mapOnly && active)) {
            clock = SystemClock.elapsedRealtime()
            delay(1000)
        }
    }
    // The user can request an immediate cached fix without restarting GNSS.
    LaunchedEffect(active,request) {
        if (!mapOnly || !active || request==0 || !ctx.precise()) return@LaunchedEffect
        val manager=ctx.getSystemService(LocationManager::class.java)
        val copy=runCatching { manager.getLastKnownLocation(LocationManager.GPS_PROVIDER) }.getOrNull()
            ?: return@LaunchedEffect
        clock=SystemClock.elapsedRealtime()
        if (copy.mapPreview(clock)) {
            val current=enabled && copy.provider==LocationManager.GPS_PROVIDER &&
                freshSatelliteFix(copy.age(clock),copy.accuracy)
            if (current && copy.elapsedRealtimeNanos>(reading?.elapsedRealtimeNanos ?: 0L)) {
                reading=copy
                previous=copy
            } else if (copy.elapsedRealtimeNanos>(previous?.elapsedRealtimeNanos ?: 0L)) previous=copy
        }
    }
    DisposableEffect(active, owner, test, mapOnly) {
        val manager = ctx.getSystemService(LocationManager::class.java)
        var listening = false
        fun clearSky() {
            sky = null
            firstFix = null
            lastReport = 0
        }
        val gnss = object : GnssStatus.Callback() {
            override fun onStarted() { if (listening) clearSky() }
            override fun onFirstFix(ttffMillis: Int) {
                if (listening && enabled && ttffMillis >= 0) firstFix = ttffMillis
            }
            override fun onSatelliteStatusChanged(s: GnssStatus) {
                if (!listening || !enabled) return
                lastReport = SystemClock.elapsedRealtime()
                sky = s.distinctSky()
            }
            override fun onStopped() { clearSky() }
        }
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                if (!listening || !enabled) return
                clock = SystemClock.elapsedRealtime()
                if (test!=null && location.provider == LocationManager.GPS_PROVIDER) test.receive(
                    Geo(location.latitude,location.longitude),location.accuracy.toDouble(),
                    location.elapsedRealtimeNanos/1_000_000L,clock)
                if (!location.usable(clock)) return
                if (location.elapsedRealtimeNanos <= (reading?.elapsedRealtimeNanos ?: 0L)) return
                if (location.elapsedRealtimeNanos > (previous?.elapsedRealtimeNanos ?: 0L)) previous = location
                if (location.provider == LocationManager.GPS_PROVIDER && freshSatelliteFix(location.age(clock),location.accuracy)) {
                    liveNanos=location.elapsedRealtimeNanos
                    reading = location
                    if (mapOnly) previous = location
                }
            }
            override fun onProviderDisabled(provider: String) {
                enabled = false
                clearSky()
                reading = null
                if (!mapOnly) previous = null
            }
            override fun onProviderEnabled(provider: String) {
                if (listening) {
                    test?.begin(SystemClock.elapsedRealtime())
                    enabled = true
                }
            }
            @Deprecated("Legacy Android")
            override fun onStatusChanged(provider: String?, code: Int, extras: Bundle?) {}
        }
        fun stop() {
            if (listening) {
                listening = false
                runCatching { manager.removeUpdates(listener) }
                runCatching { manager.unregisterGnssStatusCallback(gnss) }
            }
            enabled = false
            reading = null
            liveNanos=-1L
            previous = null
            clearSky()
        }
        fun update() {
            if (!active || !owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) || !ctx.precise()) {
                stop()
                return
            }
            if (listening) return
            listening = true
            enabled = ctx.gpsOn()
            clock = SystemClock.elapsedRealtime()
            test?.begin(clock)
            // Only consult Android's existing cache. No network location request.
            if (enabled || mapOnly) {
                val stored = listOf(LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)
                    .mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
                    .filter { it.usable(clock) || (mapOnly && it.mapPreview(clock)) }
                // A newer, coarse passive estimate must not mask a still usable GPS fix.
                if (mapOnly && enabled) reading = stored.filter {
                    it.provider == LocationManager.GPS_PROVIDER && freshSatelliteFix(it.age(clock),it.accuracy)
                }.maxByOrNull { it.elapsedRealtimeNanos }
                previous = reading ?: stored.maxByOrNull { it.elapsedRealtimeNanos }
            }
            runCatching {
                manager.requestLocationUpdates(LocationManager.GPS_PROVIDER,1000L,0f,listener,Looper.getMainLooper())
            }.onFailure { stop() }
            if (listening) runCatching {
                manager.registerGnssStatusCallback(gnss, Handler(Looper.getMainLooper()))
            }
        }
        val observer = LifecycleEventObserver { _, _ -> update() }
        owner.lifecycle.addObserver(observer)
        update()
        onDispose {
            owner.lifecycle.removeObserver(observer)
            stop()
        }
    }
    val fresh = reading?.takeIf { enabled && freshSatelliteFix(it.age(clock),it.accuracy) }
    val old = previous?.takeIf { fresh == null &&
        (if (mapOnly) it.mapPreview(clock) else enabled && it.usable(clock)) }
    val report = sky.takeIf { enabled && clock - lastReport in -1000L..10000L }
    return PositionSearch(fresh, old, ((fresh ?: old)?.age(clock) ?: 0L)/1000, report, enabled, firstFix,
        fresh!=null && fresh.elapsedRealtimeNanos==liveNanos)
}
