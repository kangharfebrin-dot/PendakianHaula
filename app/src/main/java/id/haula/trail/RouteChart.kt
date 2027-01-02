package id.haula.trail

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import kotlin.math.*

@Composable
internal fun rememberRouteIndex(points: List<Geo>): State<RouteIndex?> =
    produceState<RouteIndex?>(null, points) {
        value = null
        if (points.isNotEmpty()) value = withContext(Dispatchers.Default) {
            RouteIndex(points) { ensureActive() }
        }
    }

internal fun percentGrade(grade: Double?) =
    grade?.let { (if (it > 0) "+" else "") + num(it, 1) + "%" } ?: "—"

private fun RouteIndex.elevationY(h: Double, height: Float): Float {
    val bottom = totals.low ?: return height / 2
    val range = (totals.high ?: bottom) - bottom
    return if (range < .1) height / 2 else height * (.92 - .84 * (h-bottom) / range).toFloat()
}

/** Geometry depends on size and route only. Keep the cursor out of this drawing
 * cache so inspecting a point never reconstructs the entire GPX. */
@Composable
private fun ProfileTrace(route: RouteIndex, mini: Boolean) {
    val line = accent
    val grid = edge
    val separator = warn
    val dark = card.luminance() < .4f
    val cached = remember(route, mini, line, grid, separator, dark) {
        Modifier.drawWithCache {
            val shape = Path()
            val bands = Array(4) { Path() }
            val colors = if (dark) gradeNight else gradeColors
            var lastBand = -1
            var lastY = 0f
            val fill = Path()
            val breaks = mutableListOf<Float>()
            val ys = mutableListOf<Offset>()
            val w = size.width
            val h = size.height
            val dx = w / max(route.distance, .001)
            var firstX = -1f
            var lastX = -1f
            var single: Offset? = null
            fun end() {
                if (firstX >= 0) {
                    fill.lineTo(lastX, h)
                    fill.lineTo(firstX, h)
                    fill.close()
                    single?.let(ys::add)
                    firstX = -1f
                }
            }
            route.points.forEachIndexed { i, p ->
                val x = (route.course.cumulative[i] * dx).toFloat()
                if (p.start || p.ele == null) end()
                if (i > 0 && p.start && (breaks.isEmpty() || x - breaks.last() > 1f)) breaks.add(x)
                if (p.ele != null) {
                    val y = route.elevationY(p.ele, h)
                    if (firstX < 0) {
                        shape.moveTo(x,y)
                        fill.moveTo(x,y)
                        firstX = x
                        lastBand = -1
                        single = Offset(x,y)
                    } else {
                        val previous = route.points[i-1].ele
                        val length = route.course.cumulative[i]-route.course.cumulative[i-1]
                        val band = if (previous != null && length >= 1.0) gradeBand((p.ele-previous)/length) else -1
                        if (band >= 0) {
                            if (lastBand != band) bands[band].moveTo(lastX,lastY)
                            bands[band].lineTo(x,y)
                        }
                        lastBand = band
                        shape.lineTo(x,y)
                        fill.lineTo(x,y)
                        single = null
                    }
                    lastX = x
                    lastY = y
                }
            }
            end()
            val wash = Brush.verticalGradient(listOf(line.copy(alpha = .30f),line.copy(alpha = .03f)))
            val dash = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(),3.dp.toPx()))
            val stroke = Stroke(width = if (mini) 1.6.dp.toPx() else 2.25.dp.toPx(), join = StrokeJoin.Round)
            onDrawBehind {
                if (!mini) for (i in 0..2) {
                    val y = h * (.08f + .42f*i)
                    drawLine(grid, Offset(0f,y),Offset(w,y),1.dp.toPx(),pathEffect = dash)
                }
                drawPath(fill, wash)
                drawPath(shape, line, style = stroke)
                bands.forEachIndexed { i, path -> drawPath(path, Color(colors[i]), style = stroke) }
                for (at in ys) drawCircle(line, 1.8.dp.toPx(), at)
                for (x in breaks) drawLine(separator, Offset(x,0f),Offset(x,h),1.5.dp.toPx(),pathEffect = dash)
            }
        }
    }
    Spacer(Modifier.fillMaxSize().clipToBounds().then(cached))
}

internal fun profileStops(stops: List<Milestone>, part: RoutePart?) =
    (if (part == null) stops else stops.filter {
        it.leg == part.start.segment && it.along in part.start.along..part.end.along
    }).sortedBy { it.along }

@Composable
internal fun RouteChart(
    route: RouteIndex, sample: RouteSample?, height: Int = 90,
    head: State<RouteSample>? = null, offset: Double = 0.0, stops: List<Milestone> = emptyList(),
    openStop: (Milestone) -> Unit = {}, travel: RoutePlayer? = null, pick: (RouteSample) -> Unit,
) {
    val click by rememberUpdatedState(pick)
    val selectStop by rememberUpdatedState(openStop)
    val high = route.totals.high
    val low = route.totals.low
    val span = route.distance
    val pos = ((sample?.along ?: 0.0) / max(.001, span)).toFloat().coerceIn(0f,1f)
    val cursor = if (card.luminance() < .4f) Color(0xffff98ab) else Color(0xffa82850)
    val surface = card
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            if (low != null) Sub(meters(low) + " – " + meters(high))
            else Sub("Tanpa elevasi")
            Sub("Geser untuk menelusuri")
        }
        val touch = Modifier
            .semantics {
                contentDescription = "Profil elevasi jalur"
                progressBarRangeInfo = ProgressBarRangeInfo(pos, 0f..1f)
                setProgress { pct ->
                    if (!pct.isFinite()) false else {
                        click(route.at(pct.coerceIn(0f,1f) * span))
                        true
                    }
                }
            }
            .pointerInput(route, stops, offset) {
                detectTapGestures { touch ->
                    if (size.width <= 0) return@detectTapGestures
                    val here = (touch.x.toDouble() / size.width).coerceIn(0.0, 1.0) * span
                    val stop = if (touch.y <= 23.dp.toPx() && span > 0)
                        stops.minByOrNull { abs(it.along - offset - here) } else null
                    if (stop != null && abs(stop.along - offset - here) <= 16.dp.toPx() * span / size.width)
                        selectStop(stop)
                    else click(route.at(here))
                }
            }
            .pointerInput(route) {
                fun select(x: Float) = click(route.at((x / size.width).coerceIn(0f,1f)*span))
                detectHorizontalDragGestures(onDragStart = { select(it.x) }) { change,_ ->
                    change.consume()
                    select(change.position.x)
                }
            }
        Box(Modifier.fillMaxWidth().height(height.dp).then(touch)) {
            ProfileTrace(route, false)
            if (stops.isNotEmpty() && span > 0) {
                val tint = warn
                Spacer(Modifier.fillMaxSize().drawWithCache {
                    val pins = Path()
                    val radius = 4.dp.toPx()
                    var previous = -radius * 3
                    for (stop in stops) {
                        val x = ((stop.along - offset) / span * size.width).toFloat().coerceIn(0f, size.width)
                        if (x - previous < 2.4f * radius) continue
                        previous = x
                        pins.moveTo(x-radius, 1.dp.toPx())
                        pins.lineTo(x+radius, 1.dp.toPx())
                        pins.lineTo(x, 10.dp.toPx())
                        pins.close()
                    }
                    onDrawBehind { drawPath(pins, tint) }
                })
            }
            if (sample != null) Canvas(Modifier.fillMaxSize()) {
                val current = head?.value ?: sample
                val x = if (head == null) pos * size.width
                    else (((current.along - offset) / max(.001, span)).coerceIn(0.0, 1.0) * size.width).toFloat()
                val y = current.at.ele?.let { route.elevationY(it, size.height) }
                if (head!=null && span>0) {
                    val range=travel?.range()
                    val start=if(travel?.reverse==true) range?.end?.along ?: span+offset else range?.start?.along ?: offset
                    val endX=(((start-offset)/span).coerceIn(0.0,1.0)*size.width).toFloat()
                    val left=min(x,endX)
                    drawRect(cursor.copy(alpha=.075f),Offset(left,0f),androidx.compose.ui.geometry.Size(abs(x-endX),size.height))
                    drawLine(cursor.copy(alpha=.78f), Offset(endX,size.height),Offset(x,size.height),2.dp.toPx())
                }
                drawLine(cursor, Offset(x, 0f), Offset(x, size.height), 1.6.dp.toPx())
                if (y != null) {
                    drawCircle(surface, 6.dp.toPx(), Offset(x,y))
                    drawCircle(cursor, 4.dp.toPx(), Offset(x,y))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Sub("0 km")
            Sub(km(span / 2))
            Sub(km(span))
        }
    }
}

@Composable
internal fun RouteSparkline(route: RouteIndex) {
    if (route.highest >= 0 && route.distance > 0)
        Box(Modifier.fillMaxWidth().height(42.dp)) { ProfileTrace(route, true) }
}
