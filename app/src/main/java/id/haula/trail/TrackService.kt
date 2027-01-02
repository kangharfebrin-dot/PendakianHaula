package id.haula.trail

import android.Manifest
import android.annotation.SuppressLint
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationRequest
import android.net.Uri
import android.os.*
import android.provider.Settings
import kotlin.math.*
import kotlinx.coroutines.*

data class Live(
    val points: List<Geo> = emptyList(),
    val fix: Geo? = null,
    val accuracy: Double? = null,
    val speed: Double = 0.0,
    val status: String = "Menunggu GPS",
    val progress: Match? = null,
    val offRoute: Boolean = false,
    val autoStopped: Boolean = false,
    val battery: Int = -1,
    val interval: Int = 6,
    val barometric: Boolean = false,
    val powerSave: Boolean = false,
    // Monotonic timestamp of a usable sample. Never persist across sessions or reboots.
    val acceptedAt: Long? = null,
    val insight: FixInsight = FixInsight(),
    val fork: TrailFork? = null,
    val medianSignal:Float?=null,
    val derivedPace:Boolean=false,
)

fun Context.battery() =
    getSystemService(BatteryManager::class.java)
        .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)

fun Context.precise() =
    checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

fun Context.backgroundLocation() =
    Build.VERSION.SDK_INT < 29 ||
        checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

fun Context.stepAllowed() =
    Build.VERSION.SDK_INT < 29 ||
        checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) ==
            PackageManager.PERMISSION_GRANTED

fun Context.powerSaveOn() = runCatching {
    getSystemService(PowerManager::class.java).isPowerSaveMode
}.getOrDefault(false)

fun Context.openBatterySaverSettings() {
    val saver = Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val fallback = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { startActivity(saver) }.onFailure { runCatching { startActivity(fallback) } }
}

fun Context.batteryUnrestricted() = runCatching {
    getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
}.getOrDefault(true)

@SuppressLint("BatteryLife")
fun Context.requestUnrestrictedBattery() {
    val uri = Uri.parse("package:$packageName")
    val direct =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, uri)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val details =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { startActivity(direct) }.onFailure { runCatching { startActivity(details) } }
}

fun Context.gpsOn() = runCatching {
    getSystemService(LocationManager::class.java).isProviderEnabled(LocationManager.GPS_PROVIDER)
}.getOrDefault(false)

fun Context.trackAction(action: String) {
    val intent = Intent(this, TrackService::class.java).setAction(action)
    try {
        if (action == "START") startForegroundService(intent) else startService(intent)
    } catch (e: Exception) {
        store.error.value = "Rekaman tidak dapat dimulai. Periksa izin lokasi. " + e.message
    }
}

fun Context.finishSession() {
    val current = store.data.current ?: return
    val power = battery()
    store.change { lib ->
        lib.copy(
            hikes =
                lib.hikes.map {
                    if (it.id == current.id)
                        it.copy(end = now(), paused = false, endBattery = power)
                    else it
                },
            plans = lib.plans.map { if (it.id == current.plan) it.copy(closed = true) else it },
        )
    }
    store.recording.value = false
    store.backtrack.value = emptyList()
    store.live.value = Live()
    syncTurnAlarm(null)
    runCatching { getSystemService(NotificationManager::class.java)?.cancel(86) }
}

class TrackService : Service(), LocationListener, SensorEventListener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val gps by lazy { getSystemService(LocationManager::class.java) }
    private val sensors by lazy { getSystemService(SensorManager::class.java) }
    private val barometer = BarometerAltimeter()
    private val precision=TrailPrecision()
    private val heightFilter=TrailHeight()
    private val steps = StepMotionTracker()
    private val handset = HandMotion()
    private val window = FixWindow()
    private var insight = FixInsight()
    private var branches = emptyList<TrailFork>()
    private var branchJob:Job?=null
    private var fork: TrailFork?=null
    private var stopWarnedAt=0L
    private var reliable: Geo?=null
    private var onCourse: Geo?=null
    private fun anchors(h:Hike)=h.copy(reliable=reliable,onCourse=onCourse)
    private var usedSatellites:Int?=null
    private var totalSatellites:Int?=null
    private var powerMedian:Float?=null
    private var skyTime=-1L
    private val skyCallback=object:android.location.GnssStatus.Callback() {
        override fun onSatelliteStatusChanged(status:android.location.GnssStatus) {
            if (!running || session?.paused!=false) return
            skyTime=SystemClock.elapsedRealtime()
            val report=status.distinctSky()
            powerMedian=report.median
            usedSatellites=report.used
            totalSatellites=report.total
        }
    }
    private fun clearGuidance(recover:Boolean) {
        window.reset(recover)
        insight=FixInsight(recovering=recover)
        forgetDirections()
    }
    // A rejected fix must break a consecutive off-route or proximity check,
    // while retaining a diagnostic sample and the actual last accepted point.
    private fun forgetDirections() {
        if(offCount>=2)notifications.cancel(78)
        headingBase=null
        fork=null
        gate.reset()
        offCount=0
    }
    private val power by lazy { getSystemService(PowerManager::class.java) }
    private val wakeLock by lazy {
        power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "haula:tracking").apply {
            setReferenceCounted(false)
        }
    }
    private val notifications by lazy { getSystemService(NotificationManager::class.java) }
    private val voice by lazy { Voice(this) }
    private var schedule: Job? = null
    private var stops = emptyList<Milestone>()
    private var interval = 6
    private var running = false
    private var needSegment = true
    private var rejoining = false
    private var course: Course? = null
    private var previous: Double? = null
    private var headingBase: Geo? = null
    private val gate = PinGate()
    private var resumeAt = 0L
    private var lastMove = 0L
    private var lastTick = 0L
    private var lastSignal = 0L
    private var lastCallback = 0L
    private var lastRebind = 0L
    private val acquisition = Acquisition()
    private val energy = EnergyStudy()
    private val gauge by lazy { getSystemService(BatteryManager::class.java) }
    private fun batterySample(elapsed: Long, level: Int) = BatterySample(
        elapsed,level,
        runCatching { gauge.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER) }.getOrDefault(-1),
        runCatching { gauge.isCharging }.getOrDefault(true),
        power.isInteractive,live.signalBand(elapsed),
    )
    private var lastAlert = 0L
    private var lowWarned = false
    private var signalWarned = false
    private var offCount = 0
    private var stats = PathStats()
    private val live
        get() = store.live.value

    private val session
        get() = store.data.current

    private var sessionId = ""
    private var lastKnown = -1L

    private fun holdWakeLock() {
        runCatching { wakeLock.acquire(6 * 3600 * 1000L) }
    }

    private fun releaseWakeLock() {
        runCatching { if (wakeLock.isHeld) wakeLock.release() }
    }

    private var motionEnabled=false
    private fun motionSensors(enable:Boolean) {
        if (enable==motionEnabled) return
        handset.clear()
        motionEnabled=enable
        for (kind in listOf(Sensor.TYPE_ACCELEROMETER,Sensor.TYPE_GYROSCOPE)) runCatching {
            sensors?.getDefaultSensor(kind)?.let { sensor->
                if (enable) sensors.registerListener(this,sensor,200_000,1_000_000)
                else sensors.unregisterListener(this,sensor)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun startSensors() {
        stopSensors()
        barometer.reset()
        steps.reset()
        handset.clear()
        // Permission can change between service startup and a resumed recording.
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            try {
                gps.registerGnssStatusCallback(skyCallback, Handler(Looper.getMainLooper()))
            } catch (_: SecurityException) {
                skyTime = -1L
            } catch (_: RuntimeException) {
                // Some devices do not provide satellite status. Keep location recording independent.
                skyTime = -1L
            }
        }
        motionSensors(store.data.profile.field.motion)
        runCatching {
            sensors?.getDefaultSensor(Sensor.TYPE_PRESSURE)?.let {
                sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
            }
            if (stepAllowed()) {
                val stepSensor =
                    sensors?.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
                        ?: sensors?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
                if (stepSensor != null) {
                    sensors.registerListener(this, stepSensor, SensorManager.SENSOR_DELAY_NORMAL)
                }
            }
        }
    }

    private fun stopSensors() {
        runCatching { sensors?.unregisterListener(this) }
        runCatching { gps.unregisterGnssStatusCallback(skyCallback) }
        skyTime=-1L
        motionEnabled=false
        handset.clear()
    }

    internal fun onPressureSample(hpa: Float, elapsedMs: Long = SystemClock.elapsedRealtime()) {
        barometer.onPressure(hpa.toDouble(), elapsedMs)
    }

    internal fun onStepSample(count: Int = 1, elapsedMs: Long = SystemClock.elapsedRealtime()) {
        steps.onStepDetected(count, elapsedMs)
        wakeFromSteps(elapsedMs)
    }

    internal fun onStepCountSample(total: Double, elapsedMs: Long = SystemClock.elapsedRealtime()) {
        steps.onStepCounter(total, elapsedMs)
        if (steps.isRecentlyStepping(elapsedMs)) wakeFromSteps(elapsedMs)
    }

    private fun wakeFromSteps(elapsedMs: Long) {
        val h = session ?: return
        if (h.paused || !running || h.id != sessionId) return
        if (steps.isRecentlyStepping(elapsedMs)) {
            lastMove = max(lastMove, elapsedMs)
            if (live.autoStopped) {
                lastTick = elapsedMs
                store.live.value =
                    live.copy(
                        autoStopped = false,
                        status = if (live.offRoute) "Di luar jalur" else "Merekam",
                    )
            }
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        val nowElapsed = SystemClock.elapsedRealtime()
        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER,Sensor.TYPE_GYROSCOPE -> if (event.values.size>=3 &&
                store.data.profile.field.motion) handset.update(event.sensor.type==Sensor.TYPE_GYROSCOPE,
                event.values[0],event.values[1],event.values[2],event.timestamp/1_000_000L)
            Sensor.TYPE_PRESSURE -> if (event.values.isNotEmpty()) onPressureSample(event.values[0], nowElapsed)
            Sensor.TYPE_STEP_DETECTOR ->
                onStepSample(event.values.firstOrNull()?.roundToInt()?.coerceAtLeast(1) ?: 1, nowElapsed)
            Sensor.TYPE_STEP_COUNTER ->
                if (event.values.isNotEmpty()) onStepCountSample(event.values[0].toDouble(), nowElapsed)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun promoteForeground() {
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(77, notice(), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(77, notice())
        }
    }

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        notifications.createNotificationChannel(
            NotificationChannel("tracking", "Rekaman jalur", NotificationManager.IMPORTANCE_LOW)
        )
        notifications.createNotificationChannel(
            NotificationChannel("warning", "Peringatan jalur", NotificationManager.IMPORTANCE_HIGH)
        )
    }

    private fun goHome() =
        PendingIntent.getActivity(
            this,
            0,
            packageManager
                .getLaunchIntentForPackage(packageName)!!
                .setAction("TRACK")
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun notice(): Notification {
        val h = session
        val paused = h?.paused == true
        val action = if (paused) "RESUME" else "PAUSE"
        val pi =
            PendingIntent.getService(
                this,
                1,
                Intent(this, TrackService::class.java).setAction(action),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        val builder =
            Notification.Builder(this, "tracking")
                .setSmallIcon(R.drawable.track_icon)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setContentIntent(goHome())
                .setContentTitle(h?.name ?: "Haula")
                .setContentText(
                    if (paused) "Dijeda • ${km(h?.length ?: 0.0)}"
                    else "${live.status}  •  ${km(h?.length ?: 0.0)}  •  ${clock(h?.activeTime ?: 0)}"
                )
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .addAction(
                    Notification.Action.Builder(
                            null as android.graphics.drawable.Icon?,
                            if (paused) "Lanjutkan" else "Jeda",
                            pi,
                        )
                        .build()
                )
        if (Build.VERSION.SDK_INT >= 31) {
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        }
        return builder.build()
    }

    private fun warning(text: String, id: Int = 78) {
        if (store.data.profile.voice && id in 78..85) voice.play(id)
        notifications.notify(
            id,
            Notification.Builder(this, "warning")
                .setSmallIcon(R.drawable.track_icon)
                .setContentTitle("Haula • Periksa perjalanan")
                .setContentText(text)
                .setContentIntent(goHome())
                .setAutoCancel(true)
                .build(),
        )
        if (store.data.profile.vibration) {
            @Suppress("DEPRECATION")
            getSystemService(Vibrator::class.java)
                .vibrate(VibrationEffect.createWaveform(vibrationForAlert(id), -1))
        }
    }

    private var forksEnabled=false
    private fun configureForks(enabled:Boolean) {
        forksEnabled=enabled
        branchJob?.cancel()
        branchJob=null
        branches=emptyList()
        fork=null
        val planned=course?.points.orEmpty()
        if (planned.size>=2 && enabled) branchJob=scope.launch {
            try { branches=assets.forks(planned).list }
            catch (e:CancellationException) { throw e }
            catch (_:Exception) { branches=emptyList() }
        }
    }

    private fun configureRoute(h: Hike) {
        reliable=h.reliable
        onCourse=h.onCourse
        val back = returnPath(live.points, h.returnCount)
        store.backtrack.value = back
        course = if (back.isNotEmpty()) Course(back)
            else store.data.trail(h.navigationId)?.points?.let(::Course)
        stops = emptyList()
        configureForks(store.data.profile.field.forks)
        schedule?.cancel()
        if (back.isEmpty()) store.data.trail(h.navigationId)?.let { trail ->
            schedule = scope.launch { stops = withContext(Dispatchers.Default) { itinerary(trail) } }
        }
        previous = null
        headingBase = null
        gate.reset()
        offCount = 0
        lastAlert = 0L
        notifications.cancel(78)
        val match = live.fix?.let { course?.locate(it,h.progressHint) }
        previous = match?.covered
        store.live.value = live.copy(
            progress = match, offRoute = false, fork=null,
            status = if (live.status == "Di luar jalur") "Merekam" else live.status
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == "FINISH") {
            tick()
            running = false
            gps.removeUpdates(this)
            stopSensors()
            releaseWakeLock()
            finishSession()
            stopSelf()
            return START_NOT_STICKY
        }
        if (!precise()) {
            store.error.value = "GPS berhenti. Periksa izin lokasi presisi lalu lanjutkan rekaman."
            releaseWakeLock()
            stopSelf()
            return START_NOT_STICKY
        }
        if (store.ready.value && session == null) {
            if (action != null) {
                store.error.value =
                    "GPS berhenti. Periksa izin lokasi presisi lalu lanjutkan rekaman."
            }
            releaseWakeLock()
            stopSelf()
            return START_NOT_STICKY
        }
        if (!running) {
            try {
                promoteForeground()
            } catch (e: Exception) {
                store.error.value =
                    "Android menolak layanan lokasi. Buka kembali Haula lalu lanjutkan."
                releaseWakeLock()
                stopSelf()
                return START_NOT_STICKY
            }
            running = true
            scope.launch {
                try {
                    withTimeoutOrNull(10_000L) { while (!store.ready.value) delay(25) }
                    val h = session
                    if (!running || h == null || !precise()) {
                        running = false
                        store.recording.value = false
                        releaseWakeLock()
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                        return@launch
                    }
                    val past = store.path(h.id)
                    if (!running || session?.id != h.id) return@launch
                    sessionId = h.id
                    stats = PathStats()
                    past.forEach(stats::add)
                    store.live.value =
                        Live(points = past, fix = past.lastOrNull(), battery = battery())
                    configureRoute(h)
                    if (h.paused && action != "START" && action != "RESUME") {
                        stopSensors()
                        releaseWakeLock()
                        syncTurnAlarm(h)
                        store.live.value =
                            live.copy(
                                status = "Dijeda",
                                acceptedAt = null,
                                speed = 0.0,
                                autoStopped = false,
                                powerSave = powerSaveOn(),
                            )
                        notifications.notify(77, notice())
                    } else {
                        // A short sticky restart still belongs to the current walk. A manual
                        // resume, missing timestamp, clock rollback or long outage starts anew.
                        // Compare service timestamps with service timestamps. Android GPS
                        // timestamps can differ from the wall clock of the process.
                        val gap = now() - h.last
                        rejoining = intent == null && past.isNotEmpty() && gap in 0..180000L
                        resumeSession(breakSegment = !rejoining)
                    }
                    store.recording.value = true
                    while (isActive && running) {
                        delay(10000)
                        tick()
                        if (session != null) notifications.notify(77, notice())
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    store.error.value = "GPS terhenti. " + e.message
                    releaseWakeLock()
                    stopSelf()
                }
            }
        } else {
            val h = session ?: return START_NOT_STICKY
            if (action == "OTHER_PASS") {
                val at = live.fix
                val hint = live.progress?.alternative
                if (!h.paused && at!=null && hint!=null && live.fixRemainingMs(SystemClock.elapsedRealtime())>0) {
                    val match = course?.locate(at,hint)
                    if (match!=null && abs(match.covered-hint)<25) {
                        previous = match.covered
                        headingBase = at
                        store.live.value = live.copy(progress=match)
                        store.updateHike(h.id) { it.copy(progressHint=match.covered) }
                    }
                }
            } else if (action=="EXIT" || action=="MAIN") {
                val next=h.switchTrail(action=="EXIT",store.data)
                if (next==null) store.error.value="GPX tujuan tidak tersedia."
                else {
                    store.save(next)
                    configureRoute(next)
                }
            } else if (action == "RETURN" || action == "OUTBOUND") {
                val count = if (action == "RETURN") live.points.size else 0
                if (action == "RETURN" && returnPath(live.points, count).isEmpty()) {
                    store.error.value = "Belum ada segmen jejak yang bisa diikuti."
                } else {
                    val next = h.copy(returnCount = count, onCourse=null, targetPin = "", progressHint=null,pinRadius=0,repeatPin=false,pinExited=false)
                    store.save(next)
                    configureRoute(next)
                }
            } else if (action == "PAUSE") {
                tick()
                store.updateHike(h.id) { it.copy(paused = true) }
                gps.removeUpdates(this)
                stopSensors()
                releaseWakeLock()
                syncTurnAlarm(session)
                store.live.value =
                    live.copy(
                        status = "Dijeda",
                        acceptedAt = null,
                        speed = 0.0,
                        autoStopped = false,
                        powerSave = powerSaveOn(),
                    )
                notifications.notify(77, notice())
                return START_NOT_STICKY
            } else if (action == "RESUME" || action == "START" && h.paused) {
                resumeSession(breakSegment = true)
            }
        }
        return START_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun resumeSession(breakSegment: Boolean = true) {
        val h = session ?: return
        val nowElapsed = SystemClock.elapsedRealtime()
        resumeAt = nowElapsed
        lastTick = nowElapsed
        lastMove = nowElapsed
        lastSignal = nowElapsed
        lastCallback = nowElapsed
        lastRebind = nowElapsed
        lastKnown = -1L
        precision.reset()
        heightFilter.reset()
        needSegment = breakSegment || live.points.isEmpty()
        clearGuidance(false)
        stopWarnedAt=0L
        holdWakeLock()
        startSensors()
        runCatching { notifications.cancel(86) }
        store.updateHike(h.id) {
            it.copy(
                paused = false,
                last = now(),
                segment = if (breakSegment || it.segment == 0) it.segment + 1 else it.segment,
            )
        }
        syncTurnAlarm(session)
        store.live.value =
            live.copy(
                status = if (gpsOn()) "Menunggu GPS" else "GPS nonaktif",
                autoStopped = false,
                offRoute = false,
                accuracy = null,
                insight=insight, fork=null,
                acceptedAt = null,
                powerSave = powerSaveOn(),
            )
        energy.reset(batterySample(nowElapsed,battery()))
        acquisition.reset(nowElapsed)
        requestGps(1)
        notifications.notify(77, notice())
    }

    @SuppressLint("MissingPermission")
    private fun requestGps(seconds: Int) {
        interval = seconds
        lastRebind = SystemClock.elapsedRealtime()
        store.live.value = live.copy(interval = interval)
        try {
            // Update the existing provider/listener pair without tearing down a
            // satellite search when switching between acquisition and cruise.
            if (Build.VERSION.SDK_INT >= 31) {
                val req =
                    LocationRequest.Builder(interval * 1000L)
                        .setQuality(LocationRequest.QUALITY_HIGH_ACCURACY)
                        .setMinUpdateIntervalMillis(min(interval * 1000L, 1000L))
                        .setMinUpdateDistanceMeters(0f)
                        .setMaxUpdateDelayMillis(0L)
                        .build()
                gps.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    req,
                    mainExecutor,
                    this,
                )
            } else {
                gps.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    interval * 1000L,
                    0f,
                    this,
                    Looper.getMainLooper(),
                )
            }
        } catch (e: Exception) {
            store.error.value = "GPS tidak tersedia. " + e.message
            releaseWakeLock()
            stopSelf()
        }
    }

    // Keep reports separate from urgent warnings and never play a sample
    // as a substitute for a spoken value. Persist the crossed boundary first.
    @SuppressLint("MissingPermission")
    private fun reportProgress(h: Hike, profile: Profile, battery: Int) {
        val report=nextReport(h,profile,battery,now()) ?: return
        store.updateHike(h.id) { it.copy(report=report) }
        if (!canShowReports()) return
        val text=report.label()
        try {
            notifications.notify(88,Notification.Builder(this,"tracking")
                .setSmallIcon(R.drawable.track_icon)
                .setContentTitle("Haula • Ringkasan perjalanan")
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setContentIntent(goHome())
                .setAutoCancel(true).build())
            if (profile.reportVibration && profile.vibration) {
                @Suppress("DEPRECATION")
                getSystemService(Vibrator::class.java).vibrate(VibrationEffect.createOneShot(90,VibrationEffect.DEFAULT_AMPLITUDE))
            }
        } catch (_: SecurityException) {
            // Permission may have been revoked between the check and notify().
        }
    }

    private fun tick() {
        val h = session ?: return
        if (lastTick == 0L || sessionId != h.id) return
        val settings = store.data.profile
        if (!settings.voice) voice.stop()
        val due = reminders(h, settings, now())
        if (due.isNotEmpty()) {
            due.forEach { warning(it.text, it.id) }
            store.updateHike(h.id) {
                it.copy(alerts = it.alerts + due.associate { r -> r.key to r.stamp })
            }
            if (due.any { it.key == "turn" }) syncTurnAlarm(null)
        }
        if (h.paused) {
            releaseWakeLock()
            return
        }
        motionSensors(settings.field.motion)
        if (settings.field.forks!=forksEnabled) configureForks(settings.field.forks)
        holdWakeLock()
        val elapsed = SystemClock.elapsedRealtime()
        val stale = elapsed - lastCallback > max(90000L, interval * 4000L)
        val auto =
            h.autoPause &&
                !stale &&
                live.points.isNotEmpty() &&
                elapsed - lastMove > max(60000L, interval * 2500L)
        val b = battery()
        reportProgress(h,settings,b)
        val screenOff = !power.isInteractive
        val idle = !screenOff && !stale && elapsed - lastMove > 180000L
        val normal = gpsInterval(h, settings, idle, live.offRoute, b)
        val recentSky=skyTime>=0 && elapsed-skyTime in 0..12000
        val target = acquisition.seconds(elapsed, normal, b in 0..settings.lowBattery || powerSaveOn(),
            powerMedian.takeIf { recentSky },usedSatellites.takeIf { recentSky })
        if (target != interval && (!screenOff || target < interval || interval == 1)) {
            requestGps(target)
        } else if (stale && gpsOn() && elapsed - lastRebind > max(90000L, interval * 4000L)) {
            requestGps(interval)
        }
        if (!lowWarned && b in 0..store.data.profile.lowBattery) {
            warning("Baterai $b%. Periksa sisa daya perangkat.", 79)
            lowWarned = true
        }
        if (stale && !signalWarned) {
            signalWarned = true
            clearGuidance(true)
            warning("Sinyal GPS hilang. Periksa lokasi dan izin.", 80)
            offCount = 0
        }
        val pauseAfter=settings.field.stopMinutes
        if (pauseAfter in 1..1440 && !stale && live.fixRemainingMs(elapsed)>0 &&
            live.points.isNotEmpty() && elapsed-lastMove>=pauseAfter*60000L && stopWarnedAt<lastMove) {
            warning("Tidak ada gerakan terdeteksi selama $pauseAfter menit. Periksa rekaman.",90)
            stopWarnedAt=elapsed
        }
        store.live.value =
            (if(stale)live.withoutGuidance("Sinyal hilang",insight) else live).copy(
                insight=insight, fork=fork, medianSignal=powerMedian.takeIf { recentSky },
                autoStopped = auto,
                battery = b,
                powerSave = powerSaveOn(),
                status =
                    when {
                        !gpsOn() -> "GPS nonaktif"
                        stale -> "Sinyal hilang"
                        auto -> "Jeda otomatis"
                        else -> live.status
                    },
                speed = if (stale || auto) 0.0 else live.speed,
                accuracy = if (stale) null else live.accuracy,
            )
        val delta = if (auto) 0 else (elapsed - lastTick).coerceAtLeast(0)
        val sample=batterySample(elapsed,b)
        val draw = energy.update(h.powerLog,sample)
        store.updateHike(h.id) { it.copy(last = now(), activeTime = it.activeTime + delta, powerLog = draw,
            powerReset=it.powerReset || sample.plugged || b>h.startBattery) }
        lastTick = elapsed
    }

    override fun onProviderDisabled(provider: String) {
        energy.mark(3)
        needSegment = true
        precision.reset()
        heightFilter.reset()
        clearGuidance(true)
        store.live.value = live.withoutGuidance("GPS nonaktif",insight)
    }

    override fun onProviderEnabled(provider: String) {
        if (running && session?.paused == false) {
            acquisition.reset(SystemClock.elapsedRealtime())
            if (interval != 1) requestGps(1)
        }
        clearGuidance(true)
        store.live.value = live.withoutGuidance("Menunggu GPS",insight)
    }

    @Deprecated("Legacy Android")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}

    private fun guidance(fix: Geo, accuracy: Double, elapsed: Long): Match? {
        if (signalWarned) {
            notifications.cancel(80)
            signalWarned = false
        }
        val h = session
        fork=null
        if (insight.strong && h!=null) reliable=fix
        if (!insight.usable) {
            forgetDirections()
            return null
        }
        if (fix.start) gate.reset()
        val target = if (h != null && h.pinRadius>0 && h.targetPin.isNotBlank())
            store.data.pins.find { it.id==h.targetPin } else null
        if (h == null || target == null) gate.reset() else {
            val time=now()
            when (gate.update(h,distance(fix,target.at),accuracy,time,elapsed,interval)) {
                PinEvent.ENTER -> {
                    warning("Dekat ${target.name} • radius ${h.pinRadius} m garis lurus",87)
                    store.updateHike(h.id) { it.copy(alerts=it.alerts+("target:"+target.id to time),pinExited=false) }
                }
                PinEvent.EXIT -> store.updateHike(h.id) { it.copy(pinExited=true) }
                PinEvent.NONE -> Unit
            }
        }
        val base = headingBase.takeIf { !fix.start && accuracy<=16.0 }
        val path=course ?: return null
        val closest=path.locate(fix,previous,base) ?: return null
        val direction=path.legEvidence(fix,base,closest,accuracy)
        val match=if(direction==0) closest else closest.copy(passEvidence=direction)
        if (base==null || distance(base,fix)>=max(12.0,accuracy)) headingBase=fix.takeIf { accuracy<=16.0 }
        previous = match.covered
        val evidence=railEvidence(offCount,match.offset,store.data.profile.offRoute.toDouble(),accuracy)
        if(evidence<2 && offCount>=2) notifications.cancel(78)
        offCount=evidence
        if (offCount >= 2 && (lastAlert == 0L || elapsed - lastAlert > 180000)) {
            val route = if (store.backtrack.value.isEmpty()) "GPX" else "jejak pulang"
            warning("Sekitar ${meters(match.offset)} dari $route. Periksa peta.")
            lastAlert = elapsed
        }
        if (h!=null && insight.strong && match.alternative==null && match.offset<=min(18.0,store.data.profile.offRoute)) {
            onCourse=fix
            if (store.data.profile.field.forks) {
                val next=branches.firstOrNull { it.ahead(match) }
                fork=next
                if (next!=null && next.along-match.covered<=65 && distance(fix,next.at)<90) {
                    val key="fork:${h.navigationId}:${h.returnCount}:${next.leg}:${next.along.roundToInt()}"
                    if (key !in h.alerts) {
                        warning("Simpang • ${next.label} dalam ${meters(next.along-match.covered)}. Periksa tanda.",89)
                        store.updateHike(h.id) { it.copy(alerts=it.alerts+(key to now())) }
                    }
                }
            }
        }
        if (evidence==0 && insight.usable && h != null && stops.isNotEmpty() && match.alternative==null) {
            val post = nextStop(stops, path.points, match)
            if (post != null && post.along - match.covered <= 75 && distance(fix,post.pin.at) <= 130) {
                val key = "pos:" + post.pin.id + ":" + post.index
                if (key !in h.alerts) {
                    warning("Mendekati ${post.pin.name} • ${meters(post.along-match.covered)} sepanjang jalur", 85)
                    store.updateHike(h.id) { it.copy(alerts = it.alerts + (key to now())) }
                }
            }
        }
        return match
    }

    override fun onLocationChanged(location: Location) {
        val h = session ?: return
        if (h.paused || !running || h.id != sessionId) return
        holdWakeLock()
        val elapsed = SystemClock.elapsedRealtime()
        val ts =
            if (location.elapsedRealtimeNanos > 0L) location.elapsedRealtimeNanos / 1_000_000L
            else elapsed
        if (ts > elapsed || ts < resumeAt - 10_000L || elapsed - ts > 900_000L || ts <= lastKnown) return
        // A restarted provider may immediately replay its last persisted fix
        // with a new elapsed timestamp. Never append it twice, even on RESUME.
        val last = live.points.lastOrNull()
        if (last != null && last.time>0 && location.time==last.time) return
        energy.mark(live.signalBand(elapsed))
        lastKnown = ts
        lastCallback = max(lastCallback, ts)
        if (signalWarned) {
            notifications.cancel(80)
            signalWarned = false
        }
        val accuracy = location.accuracy.toDouble()
        val rawGeo = Geo(location.latitude, location.longitude)
        if (!rawGeo.valid() || !accuracy.isFinite()) return
        // Base gap timing on observations, not callback arrival or the
        // previous plotted vertex. Delayed batches and rest breaks stay intact.
        val longBlackout=separateAfterGap(last,rawGeo,ts-lastSignal,interval,accuracy)
        val startSegment = last == null || needSegment || longBlackout ||
            rejoining && (last.time<=0L || location.time-last.time !in 1..180000L)
        val mslRaw = MslAltitude.resolve(this, location, scope)
        val verticalAcc = if (location.hasVerticalAccuracy()) location.verticalAccuracyMeters else 25f
        val baseline = last?.ele
        val altitude = mslRaw?.takeUnless {
            (location.hasVerticalAccuracy() && verticalAcc > 40f) ||
                (!startSegment && baseline != null && !last.estimated &&
                    abs(it - baseline) >
                        max(35.0, max(1.0, (location.time - last.time) / 1000.0) * 3))
        }
        val speed = location.speed.toDouble().takeIf { location.hasSpeed() && it.isFinite() && it>=0.0 }
        val speedError=if(location.hasSpeedAccuracy()) location.speedAccuracyMetersPerSecond.toDouble() else null
        val stepState = steps.consumeState(ts, speed)
        val p = Geo(location.latitude, location.longitude, altitude, location.time, startSegment)
        val sensorsEnabled=store.data.profile.field.motion
        val quiet=sensorsEnabled && handset.stationary(ts) && stepState!=StepState.STEPPING && (speed==null || speed<.55)
        val decision=precision.read(last,p,ts,accuracy,interval,
            if (quiet && stepState==StepState.UNKNOWN) StepState.STILL else stepState,speed,speedError)
        val reason=decision.reason
        if (!p.valid()) return
        val hasSky=skyTime>=0 && elapsed-skyTime in 0..12000
        if (elapsed-ts<=12_000L) {
            insight=window.read(p,accuracy,ts,interval,decision.live,quiet,
                if (sensorsEnabled) handset.label(ts) else "Pemeriksaan gerak mati",
                usedSatellites.takeIf { hasSky }, totalSatellites.takeIf { hasSky })
        } else { clearGuidance(true) }
        acquisition.sample(elapsed, decision.live, accuracy)
        val sample =
            Sample(
                hike = h.id,
                lat = p.lat,
                lon = p.lon,
                altitude = altitude,
                time = p.time,
                accuracy = accuracy,
                reason = reason.orEmpty(),
                start = p.start,
                rawAltitude = mslRaw,
                speed = speed,
            )
        if (reason != null) {
            if (decision.live) {
                lastSignal = max(lastSignal, ts)
                if(reason==SMALL_MOVE) lastMove=max(lastMove,ts)
                val auto =
                    h.autoPause &&
                        live.points.isNotEmpty() &&
                        !steps.isRecentlyStepping(ts) &&
                        elapsed - lastMove > max(60000L, interval * 2500L)
                val match = if (elapsed-ts<=12_000L) guidance(p, accuracy, elapsed) else null
                val highConf =
                    altitude != null &&
                        accuracy <= 15.0 &&
                        (!location.hasVerticalAccuracy() || verticalAcc <= 16f)
                val (baroEle, usingBaro) =
                    barometer.fuse(altitude ?: store.terrain?.elevation(p), highConf, ts)
                val stationaryFix =
                    when {
                        usingBaro && baroEle != null -> p.copy(ele = baroEle, estimated = false)
                        p.ele == null ->
                            p.copy(ele = last?.ele, estimated = last?.estimated == true)
                        else -> p
                    }
                store.live.value =
                    live.copy(
                        fix = stationaryFix,
                        acceptedAt = ts,
                        insight=insight, fork=fork, medianSignal=powerMedian.takeIf { hasSky },
                        progress = match,
                        offRoute = offCount >= 2,
                        autoStopped = auto,
                        accuracy = accuracy,
                        speed = decision.pace,
                        derivedPace = decision.derived,
                        barometric = usingBaro,
                        powerSave = powerSaveOn(),
                        status =
                            when {
                                offCount >= 2 -> "Di luar jalur"
                                auto -> "Jeda otomatis"
                                reason==SMALL_MOVE -> "Gerak kecil"
                                else -> "Diam"
                            },
                    )
            } else {
                forgetDirections()
                store.live.value = live.withoutGuidance(reason,insight).copy(accuracy=accuracy,
                    powerSave=powerSaveOn(),autoStopped=live.autoStopped)
            }
            energy.mark(live.signalBand(elapsed))
            store.updateHike(h.id,sample,::anchors)
            return
        }
        val wasAuto = live.autoStopped
        val demModel = store.terrain?.surfaceHeight(p)
        val highConf =
            altitude != null &&
                accuracy <= 15.0 &&
                (!location.hasVerticalAccuracy() || verticalAcc <= 16f)
        val (baroEle, usingBaro) = barometer.fuse(altitude ?: demModel, highConf, ts)
        val fix=heightFilter.read(p,baroEle.takeIf {usingBaro},demModel,
            if(location.hasVerticalAccuracy()) verticalAcc.toDouble() else null,last)
        lastSignal = max(lastSignal, ts)
        lastMove = max(lastMove, ts)
        needSegment = false
        rejoining = false
        stats.add(fix)
        val result = stats.result
        val match = if (elapsed-ts<=12_000L) guidance(fix, accuracy, elapsed) else null
        store.live.value =
            Live(
                live.points + fix,
                fix,
                accuracy,
                decision.pace,
                if (offCount >= 2) "Di luar jalur" else if(longBlackout) "Sinyal kembali • segmen baru" else "Merekam",
                match,
                offCount >= 2,
                false,
                battery(),
                interval,
                usingBaro,
                powerSaveOn(),
                acceptedAt = ts,
                derivedPace=decision.derived,
                insight=insight, fork=fork, medianSignal=powerMedian.takeIf { hasSky },
            )
        energy.mark(live.signalBand(elapsed))
        val delta = if (wasAuto) 0L else (elapsed - lastTick).coerceAtLeast(0L)
        lastTick = elapsed
        store.updateHike(
            h.id,
            sample.copy(altitude = fix.ele, start = fix.start, estimated = fix.estimated),
        ) {
            anchors(it).copy(
                last = now(),
                activeTime = it.activeTime + delta,
                length = result.distance,
                acceptedCount=live.points.size,
                progressHint = match?.covered ?: it.progressHint,
                up = result.up,
                down = result.down,
                top = result.high,
                bottom = result.low,
                moving = result.moving,
            )
        }
    }

    override fun onDestroy() {
        running = false
        store.recording.value = false
        scope.cancel()
        gps.removeUpdates(this)
        stopSensors()
        releaseWakeLock()
        voice.stop()
        for (id in 78..85) notifications.cancel(id)
        notifications.cancel(87)
        notifications.cancel(88)
        notifications.cancel(89)
        notifications.cancel(90)
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
}
