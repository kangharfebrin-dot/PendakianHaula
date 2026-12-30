package id.haula.trail

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

internal class RoutePlayer(initial: RouteSample, speed: Int = 1) {
    // Canvas reads head only during draw. Text, coordinate formatters and
    // the rest of the page don't need to recompose on every display frame.
    val head = mutableStateOf(initial)
    var readout by mutableStateOf(initial)
        private set
    var playing by mutableStateOf(false)
        private set
    var following by mutableStateOf(true)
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
    }

    fun toggle() {
        if (playing) stop() else {
            playing = true
            follow()
        }
    }

    fun freeCamera() {
        following = false
        map?.finishFollow()
    }

    fun follow() {
        map?.startFollow()
        following = true
    }

    fun seek(sample: RouteSample,center:Boolean=false) {
        stop()
        head.value = sample
        readout = sample
        map?.playhead(sample, trace)
        if (center) map?.move(sample.at)
    }

    suspend fun run(clock: PlaybackClock) {
        lastText = 0L
        while (playing && !clock.done) {
            withFrameNanos { frame ->
                if (!playing || waitingForScene) return@withFrameNanos
                val view = map
                val limit = if (view == null) maxSpeed/maxOf(1.0,playRates[rate])
                    else minOf(maxSpeed,64 * view.resources.displayMetrics.density * view.plane.metersPerPixel(clock.point.at)) / maxOf(1.0,playRates[rate])
                val next = clock.frame(frame, playRates[rate], limit)
                head.value = next
                view?.playhead(next, trace, follow = following, frame = frame, heading = clock.heading())
                if (lastText == 0L || frame - lastText >= 120_000_000L ||
                    next.segment != readout.segment || clock.done) {
                    lastText = frame
                    readout = next
                }
            }
        }
    }
}

@Composable
internal fun rememberPlayer(route: RouteIndex, initial: Double, map: HaulaMap?,
                            part: RoutePart? = null, replay: Boolean = false): RoutePlayer {
    val saver = remember(route) {
        Saver<RoutePlayer, DoubleArray>(
            save = { doubleArrayOf(it.head.value.index, it.rate.toDouble(),if(it.loop) 1.0 else 0.0) },
            restore = { a->RoutePlayer(route.point(a[0]),a[1].toInt().coerceIn(playRates.indices)).also {it.loop=a.getOrNull(2)==1.0} },
        )
    }
    val player = rememberSaveable(route, saver = saver) { RoutePlayer(route.point(initial)) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(player, map, replay) {
        player.attach(map, if (replay) route.points else null)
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
    LaunchedEffect(player, player.playing, part) {
        if (player.playing) {
            val distance=part?.length ?: route.distance
            do {
                player.run(PlaybackClock(route,part,player.head.value))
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
            DropdownMenuItem(text={ Txt("Ulangi otomatis",14,ink,bold) },
                trailingIcon={ if (player.loop) Ic(I.Check,accent) },
                onClick={player.loop=!player.loop;show=false})
            for (i in if (replay) listOf(5,0,1,2,3,4) else listOf(5,0,1,2)) {
                DropdownMenuItem(text = { Txt(playLabels[i], 15, ink, bold) },
                    trailingIcon = { if (player.rate == i) Ic(I.Check, accent) },
                    onClick = { player.rate = i; show = false })
            }
        }
    }
}
