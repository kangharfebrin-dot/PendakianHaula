package id.haula.trail

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.core.content.edit
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** A fraction of a segment disambiguates identical coordinates on a return
 * journey. Keep this in the navigation scope, separate from disk bookmarks. */
internal class TourTransfer {
    private var routeKey:String?=null
    private var saved:DoubleArray?=null
    fun capture(player:RoutePlayer) {
        val route=player.route ?: return
        routeKey=route.bookmarkKey
        saved=player.state()
    }
    fun take(route:RouteIndex):DoubleArray?=saved?.takeIf { routeKey==route.bookmarkKey }
}

internal class RoutePlayer(initial: RouteSample, speed: Int = 0,initialFree:Boolean=false) {
    var route:RouteIndex?=null
    var reverse by mutableStateOf(false)
    var legOnly by mutableIntStateOf(-1)
    var autoPause by mutableStateOf(false)
    var checkpoints by mutableStateOf<List<Milestone>>(emptyList())
    var bookmark by mutableStateOf<RouteSample?>(null)
    var nextCheck:Milestone? by mutableStateOf(null)
    var releasedAt by mutableLongStateOf(0L)
    var autoReturnAllowed by mutableStateOf(true)
    var stayFree by mutableStateOf(initialFree)
    var touching by mutableStateOf(false)
    var intervalMs = 16L
    var savePosition:((RouteSample)->Unit)?=null
    var onFollow:(()->Unit)?=null
    var focusAhead=true
    var cameraAim:Geo?=null
    private var changed=false
    private var lastSave=0L

    fun state()=doubleArrayOf(head.value.index,rate.toDouble(),if(loop)1.0 else 0.0,
        if(reverse)1.0 else 0.0,legOnly.toDouble(),if(autoPause)1.0 else 0.0)

    fun upcoming(p:RouteSample):Milestone? =
        if (reverse) checkpoints.lastOrNull { it.leg==p.segment && it.along < p.along-.01 }
        else checkpoints.firstOrNull { it.leg==p.segment && it.along > p.along+.01 }

    fun chooseLeg(n:Int) {
        val index=route ?: return
        if (n !in 0 until index.segments) return
        legOnly=n
        val leg=index.segment(n)
        seek(if(reverse) leg.end else leg.start,true)
        follow()
    }

    fun resumeMark() {
        val pos=bookmark ?: return
        legOnly=-1
        seek(pos,true)
        follow()
    }

    private fun persist() {
        if (changed) { savePosition?.invoke(head.value); changed=false }
    }
    // Canvas reads head only during draw. Text, coordinate formatters and
    // the rest of the page don't need to recompose on every display frame.
    val head = mutableStateOf(initial)
    var readout by mutableStateOf(initial)
        private set
    var playing by mutableStateOf(false)
        private set
    var following by mutableStateOf(!initialFree)
        private set
    var rate by mutableIntStateOf(speed)
    var loop by mutableStateOf(false)
    var maxSpeed = Double.POSITIVE_INFINITY
    var waitingForScene = false
    private var map: HaulaMap? = null
    private var trace: List<Geo>? = null
    private var lastText = 0L

    fun attach(view: HaulaMap?, trail: List<Geo>?) {
        if (map !== view) map?.finishFollow()
        map = view
        trace = trail
        view?.playhead(head.value, trail)
        if (view!=null && playing && following) view.startFollow()
    }

    fun stop() {
        map?.finishFollow()
        playing = false
        readout = head.value
        persist()
    }

    fun toggle() {
        if (playing) stop() else start(followCamera=!stayFree)
    }

    fun start(followCamera:Boolean) {
        playing=true
        if (followCamera) follow() else freeCamera()
    }

    fun freeCamera() {
        releasedAt++ // Reset the inactivity timeout even within one clock tick.
        following = false
        map?.finishFollow()
    }

    fun follow() {
        stayFree=false
        val resume = !following
        map?.startFollow()
        following = true
        if (resume) onFollow?.invoke()
    }

    fun seek(sample: RouteSample,center:Boolean=false) {
        stop()
        cameraAim=sample.at
        head.value = sample
        changed=true
        if (sample.segment!=legOnly) legOnly=-1
        readout = sample
        nextCheck = upcoming(sample)
        map?.playhead(sample, trace)
        if (center) map?.move(sample.at)
    }

    suspend fun run(clock: PlaybackClock) {
        lastText = 0L
        var lastImage=0L
        var prior=clock.point
        var stop=upcoming(prior)
        var heading:Double?=null
        while (playing && !clock.done) {
            withFrameNanos { frame ->
                if (!playing || waitingForScene || (lastImage>0L &&
                    frame-lastImage<(intervalMs*1_000_000L-900_000L))) return@withFrameNanos
                val dt=if(lastImage==0L) 1.0 else ((frame-lastImage)/1e9).coerceIn(0.0,.1)
                lastImage=frame
                val view = map
                val limit = if (view == null) maxSpeed/maxOf(1.0,playRates[rate])
                    else minOf(maxSpeed,64 * view.resources.displayMetrics.density * view.plane.metersPerPixel(clock.point.at)) / maxOf(1.0,playRates[rate])
                var next = clock.frame(frame, playRates[rate], limit)
                if (next.segment!=prior.segment || nextCheck!=stop && lastText==0L) {
                    stop=upcoming(next); heading=null
                }
                val goal=stop
                var arrived=false
                if (goal!=null && goal.leg==next.segment &&
                    (if(reverse) next.along<=goal.along else next.along>=goal.along)) {
                    if (autoPause) {
                        next=route?.at(goal.along,goal.leg) ?: next
                        arrived=true
                    }
                    stop=upcoming(next)
                }
                changed=true
                head.value = next
                val direction=clock.heading()
                val old=heading
                heading=if(direction==null || old==null) direction
                    else azimuth(old+signedAngle(direction-old)*(1-kotlin.math.exp(-dt*7)))
                val ahead = if(focusAhead && following)
                    route?.ahead(next,reverse,32.0)?.at else null
                cameraAim=if (ahead==null) next.at else Geo(next.at.lat+(ahead.lat-next.at.lat)*.7,
                    next.at.lon+signedAngle(ahead.lon-next.at.lon)*.7)
                view?.playhead(next, trace, follow = following, frame = frame, heading = heading, advance=ahead)
                prior=next
                if (frame-lastSave>5_000_000_000L) { lastSave=frame; persist() }
                if (arrived) { nextCheck=goal; stop(); return@withFrameNanos }
                if (lastText == 0L || frame - lastText >= 120_000_000L ||
                    next.segment != readout.segment || clock.done) {
                    lastText = frame
                    readout = next
                    nextCheck=stop
                }
            }
        }
    }
}

/** Watch the whole gesture including a held second finger. The observer
 * does not consume events that belong to a map, chart or slider. */
internal fun Modifier.tourTouch(player:RoutePlayer?):Modifier {
    if (player==null) return this
    return pointerInput(player) {
        try {
            awaitPointerEventScope {
                while (true) {
                    val event=awaitPointerEvent(PointerEventPass.Initial)
                    player.touching=event.changes.any { it.pressed }
                }
            }
        } finally { player.touching=false }
    }
}

@Composable
internal fun rememberPlayer(route: RouteIndex, initial: Double, map: HaulaMap?,
                            part: RoutePart? = null, replay: Boolean = false, pins:List<Pin> = emptyList(),
    knownStops:List<Milestone>?=null): RoutePlayer {
    val ctx=LocalContext.current
    val g=lib.profile.field.graphics
    val reduced=reducedGraphics(g)
    val d=hub.dest
    val prefs=remember(ctx) { ctx.getSharedPreferences("tourPositions",0) }
    val key=route.bookmarkKey
    val initialFree=!replay && (g.camera==0 || g.camera==5)
    val carried=remember(route,d.key) { d.transfer?.take(route) }
    fun restore(a:DoubleArray):RoutePlayer {
        val speed=a.getOrNull(1)?.toInt()?.takeIf { it in 0..6 || (it==7 && route.timed) } ?: 0
        return RoutePlayer(route.point(a[0]),speed,initialFree).also {
            it.loop=a.getOrNull(2)==1.0
            it.reverse=a.getOrNull(3)==1.0
            it.legOnly=a.getOrNull(4)?.toInt()?.takeIf { n->n in 0 until route.segments } ?: -1
            it.autoPause=a.getOrNull(5)==1.0
        }
    }
    val saver = remember(route,carried) {
        Saver<RoutePlayer,DoubleArray>(save={ it.state() },restore={ restore(carried ?: it) })
    }
    val player=rememberSaveable(route,saver=saver) {
        if (carried!=null) restore(carried) else
            RoutePlayer(route.point(initial),d.tourRate?.takeIf { it in 0..6 || it==7 && route.timed } ?: g.rate.coerceIn(0,6),initialFree).also {
                it.reverse=d.backward
                it.loop=d.looping
                it.autoPause=d.pauseAtPost
            }
    }
    player.route=route
    player.focusAhead=!replay
    player.intervalMs=g.intervalMs(reduced)
    LaunchedEffect(player,pins,knownStops) {
        player.checkpoints=knownStops ?: if (pins.isEmpty()) emptyList() else withContext(Dispatchers.Default) {
            nearRoute(route.points,pins,100.0,repeated=true).sortedBy { it.along }
        }
        player.nextCheck=player.upcoming(player.readout)
    }
    LaunchedEffect(player,player.following,player.releasedAt,player.playing,g.autoFollow,player.autoReturnAllowed,player.touching,player.stayFree) {
        if (g.autoFollow && player.autoReturnAllowed && !player.stayFree && !player.following && player.playing && !player.touching) {
            delay(8000)
            if (!player.touching && player.playing && !player.following && player.autoReturnAllowed) player.follow()
        }
    }
    DisposableEffect(player,prefs) {
        val saved=Double.fromBits(prefs.getLong(key,(-1.0).toBits()))
        player.bookmark=saved.takeIf { it.isFinite() && it>0 && it<route.last }?.let(route::point)
        player.savePosition={ p->
            prefs.edit { putLong(key,p.index.toBits()) }
        }
        onDispose {
            player.stop()
            d.transfer?.capture(player)
            player.savePosition=null
        }
    }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(player, map, replay) {
        player.attach(map, if (replay) route.points else null)
        if (carried!=null && map?.restoredView==true && !map.plane.fits(player.head.value.at,map.width,map.height))
            map.move(player.head.value.at)
        onDispose { player.attach(null,null) }
    }
    DisposableEffect(player, owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) player.stop()
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            player.stop()
        }
    }
    LaunchedEffect(player, player.playing, part, player.legOnly, player.reverse,player.rate,player.checkpoints) {
        if (player.playing) {
            val range=if(player.legOnly in 0 until route.segments) route.segment(player.legOnly) else part
            val distance=range?.length ?: route.distance
            do {
                player.run(PlaybackClock(route,range,player.head.value,player.reverse,player.rate==7))
            } while (player.playing && distance>0 && player.loop)
            player.stop()
        }
    }
    return player
}

@Composable
internal fun FollowPlayer(player: RoutePlayer) {
    FilledTonalButton(onClick = player::follow,
        modifier = Modifier.heightIn(min = 48.dp),
        contentPadding = PaddingValues(horizontal = 12.dp),
        colors = ButtonDefaults.filledTonalButtonColors(containerColor = card, contentColor = accent)) {
        Ic(I.MyLocation, accent, 19, "Ikuti indikator")
        Spacer(Modifier.width(6.dp))
        Txt("Ikuti", 13, accent, bold)
    }
}

@Composable
internal fun SpeedButton(player: RoutePlayer, replay: Boolean = false) {
    var show by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { show = true }, modifier = Modifier.sizeIn(minWidth = 56.dp, minHeight = 48.dp),
            contentPadding = PaddingValues(horizontal = 6.dp)) {
            Ic(I.Speed, accent, 18, "Kecepatan putar")
            Spacer(Modifier.width(4.dp))
            Txt(playLabels[player.rate], 13, accent, bold)
        }
        DropdownMenu(show, { show = false }) {
            val route=player.route
            fun close() { show=false }
            if (player.bookmark!=null) DropdownMenuItem(text={Txt("Lanjut • "+trailDistance(player.bookmark!!.along))},
                onClick={player.resumeMark();close()})
            DropdownMenuItem(text={Txt("Putar terbalik",14,ink,bold)},
                trailingIcon={if(player.reverse) Ic(I.Check,accent)},
                onClick={player.reverse=!player.reverse; player.nextCheck=player.upcoming(player.readout);close()})
            if (player.checkpoints.isNotEmpty()) DropdownMenuItem(text={Txt("Jeda otomatis di pos",14,ink,bold)},
                trailingIcon={if(player.autoPause) Ic(I.Check,accent)},
                onClick={player.autoPause=!player.autoPause;close()})
            if (route!=null && route.segments>1) {
                val n=player.readout.segment
                DropdownMenuItem(text={Txt(if(player.legOnly<0) "Hanya segmen ${n+1}" else "Semua segmen")},
                    onClick={if (player.legOnly<0) player.chooseLeg(n) else player.legOnly=-1;close()})
                for (j in listOf(n-1,n+1)) if(j in 0 until route.segments)
                    DropdownMenuItem(text={Txt("Putar segmen ${j+1}")},onClick={player.chooseLeg(j);close()})
            }
            DropdownMenuItem(text={ Txt("Ulangi otomatis",14,ink,bold) },
                trailingIcon={ if (player.loop) Ic(I.Check,accent) },
                onClick={player.loop=!player.loop;show=false})
            for (i in speedOrder + if (route?.timed==true) listOf(7) else emptyList()) {
                DropdownMenuItem(text = { Txt(playLabels[i], 15, ink, bold) },
                    trailingIcon = { if (player.rate == i) Ic(I.Check, accent) },
                    onClick = { player.rate = i; show = false })
            }
        }
    }
}
