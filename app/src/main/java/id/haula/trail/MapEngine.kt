package id.haula.trail

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.view.MotionEvent
import androidx.core.graphics.withSave
import kotlin.math.*
import org.mapsforge.core.model.*
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.android.view.MapView
import org.mapsforge.map.layer.Layer
import org.mapsforge.map.layer.cache.InMemoryTileCache
import org.mapsforge.map.layer.queue.Job
import org.mapsforge.map.layer.renderer.TileRendererLayer
import org.mapsforge.map.rendertheme.internal.MapsforgeThemes

fun Geo.ll() = LatLong(lat, lon)

fun LatLong.geo() = Geo(latitude, longitude)

data class Scene(
    val profile: Profile = Profile(),
    val reference: List<Geo> = emptyList(),
    val path: List<Geo> = emptyList(),
    val other: List<List<Geo>> = emptyList(),
    val pins: List<Pin> = emptyList(),
    val peaks: List<Peak> = emptyList(),
    val position: Geo? = null,
    val accuracy: Double? = null,
    val target: Geo? = null,
    val dark: Boolean = false,
    val off: Boolean = false,
    val secondary: List<Geo> = emptyList(),
    val lastKnown: Boolean = false,
    val ruler: Boolean = false,
    val mapTools: Boolean = false,
    val immersive: Boolean = false,
    val highlight: List<Geo> = emptyList(),
    val previewTools: Boolean = false,
    val guides: Boolean = false,
    val rings: Boolean = false,
    val quality: QualityTrace? = null,
    val paper: Boolean = false,
    val frozen: Boolean = false,
)

// Mapsforge calls setWorkingSet before drawing each frame. If the set cannot fit,
// inserting one missing tile evicts another visible tile and starts an endless redraw.
internal class ViewportTileCache : InMemoryTileCache(24) {
    @Synchronized
    override fun setWorkingSet(jobs: MutableSet<Job>) {
        // Allow a margin for parent tiles during zoom and pending worker results.
        val required = jobs.size + max(8, jobs.size / 3)
        if (capacity < required) setCapacity(required)
        super.setWorkingSet(jobs)
    }
}

class HaulaMap(ctx: Context) : MapView(ctx) {
    private val dp = resources.displayMetrics.density
    private val marks = MarkLayer(this, dp)
    var onHold: (Geo) -> Unit = {}
    var onSelect: (Geo, Pin?, Peak?) -> Unit = { _, _, _ -> }
    var onMove: () -> Unit = {}
    var failure: String? = null
    private var released = false
    private var headingMode = false
    private var touched = false
    internal var restoredView = false
    private var waiting: List<Geo>? = null
    @Volatile private var clipWidth = 0
    @Volatile private var clipHeight = 0
    val viewportWidth get() = clipWidth.takeIf { it > 0 } ?: width
    val viewportHeight get() = clipHeight.takeIf { it > 0 } ?: height
    val clipped get() = clipWidth > 0
    internal fun viewport(w: Int, h: Int) {
        if (clipWidth == w && clipHeight == h) return
        clipWidth = w
        clipHeight = h
        marks.requestRedraw()
    }

    // AndroidView lives inside several scrolling Compose pages. Hand the complete
    // gesture to the map, including its first MOVE and second pinch pointer.
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (marks.scene.frozen) return true
        val action = event.actionMasked
        if (action == MotionEvent.ACTION_DOWN) {
            touched = true
            waiting = null
            parent?.requestDisallowInterceptTouchEvent(true)
        }
        val handled = super.dispatchTouchEvent(event)
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL ||
            (action == MotionEvent.ACTION_DOWN && !handled)) {
            parent?.requestDisallowInterceptTouchEvent(false)
        }
        return handled
    }

    internal fun fitOnLoad(points: List<Geo>) {
        if (!touched && !restoredView) fit(points)
    }
    private val nightPaint = Paint().apply {
        colorFilter = android.graphics.ColorMatrixColorFilter(floatArrayOf(
            -.65f,0f,0f,0f,177f, 0f,-.62f,0f,0f,189f,
            0f,0f,-.58f,0f,174f, 0f,0f,0f,1f,0f
        ))
    }

    @Volatile internal var plane = MapPlane(Geo(0.0, 0.0), MIN_ZOOM, 0.0, chooseTileSize())
        private set
    internal val angle = androidx.compose.runtime.mutableFloatStateOf(0f)
    internal var onTurn: () -> Unit = {}
    internal var onContact: () -> Unit = {}
    private val gestures = MapGestures(this)
    private val foreground = MapForeground(dp)
    private var wide = false
    private var pendingBearing = false
    private var bearingTime = 0L
    private var desiredAngle = 0.0
    private val compassTick = object : Runnable {
        override fun run() {
            pendingBearing = false
            if (!headingMode || released) return
            val now = android.os.SystemClock.uptimeMillis()
            val diff = signedAngle(desiredAngle - plane.angle)
            val fraction = 1 - exp(-(now - bearingTime).coerceIn(1, 50) / 78.0)
            bearingTime = now
            if (abs(diff) < .18) applyPlane(plane.copy(angle = desiredAngle))
            else {
                applyPlane(plane.copy(angle = signedAngle(plane.angle + diff * fraction)))
                pendingBearing = true
                postOnAnimation(this)
            }
        }
    }

    // Keep Mapsforge north-up. Rotate and magnify the latest bitmap on the UI
    // frame, independently of the tile workers. Expand at most once per size.
    private fun allowRotation() {
        if (width <= 0 || height <= 0 || released) return
        val side = ceil(hypot(width.toDouble(), height.toDouble()) * 1.02).toInt()
        val size = Dimension(max(side, (width*1.15).toInt()), max(side, (height*1.15).toInt()))
        if (frameBuffer.dimension != size) {
            frameBuffer.setDimension(size)
            layerManager.redrawLayers()
        }
        wide = true
    }

    private val settle = Runnable { if (!released) marks.requestRedraw() }
    // Keep all touch samples for precise picking, but update the tile renderer
    // just once per display frame, even on high-rate touch panels.
    private var submitted = plane
    private var queued = false
    private val frame = Runnable { queued = false; submitPlane() }
    internal fun applyPlane(next: MapPlane, touch: Boolean = false) {
        if (released || !next.center.valid() || !next.zoom.isFinite() || !next.angle.isFinite()) return
        plane = next
        if (touch && isAttachedToWindow) {
            if (!queued) {
                queued = true
                postOnAnimation(frame)
            }
        } else submitPlane()
    }

    private fun submitPlane(drawing: Boolean = false) {
        if (queued) {
            removeCallbacks(frame)
            queued = false
        }
        val next = plane
        val previous = submitted
        if (released || previous === next) return
        submitted = next
        if (next.angle != 0.0 && !wide) allowRotation()
        if (next.angle != previous.angle) {
            angle.floatValue = next.angle.toFloat()
        }
        if (previous.zoom != next.zoom || previous.angle != next.angle) {
            // Counter-rotate the catalog and its labels after the gesture. No
            // reason to rebuild contour geometry for every touch sample.
            removeCallbacks(settle)
            postDelayed(settle, 95L)
        }
        val pos = model.mapViewPosition
        if (pos.zoomLevel.toInt() != next.level)
            pos.setMapPosition(MapPosition(next.center.ll(), next.level.toByte()), false)
        else if (previous.center.lat != next.center.lat || previous.center.lon != next.center.lon)
            pos.setCenter(next.center.ll())
        if (!drawing) invalidate()
    }

    internal fun manualTurn() {
        stopCompass()
        onTurn()
    }

    private fun stopCompass() {
        headingMode = false
        removeCallbacks(compassTick)
        pendingBearing = false
    }

    internal fun north() {
        manualTurn()
        gestures.north()
    }

    fun setHeading(degrees: Float?) {
        if (released) return
        if (degrees == null || !degrees.isFinite()) {
            if (headingMode) {
                stopCompass()
                gestures.north()
            }
            return
        }
        desiredAngle = signedAngle(-degrees.toDouble())
        if (!headingMode) {
            gestures.cancelMotion()
            headingMode = true
            bearingTime = android.os.SystemClock.uptimeMillis()
        }
        if (!pendingBearing && abs(signedAngle(desiredAngle - plane.angle)) >= .18) {
            pendingBearing = true
            postOnAnimation(compassTick)
        }
    }

    internal fun restore(center: Geo, zoom: Double, rotation: Double) {
        if (zoom.isFinite() && rotation.isFinite())
            applyPlane(plane.copy(center = center, zoom = zoom.coerceIn(MIN_ZOOM, MAX_ZOOM),
                angle = signedAngle(rotation)))
    }

    internal fun scaleMargins(left: Float, bottom: Float) {
        foreground.left = left
        foreground.bottom = bottom
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (queued) submitPlane(drawing = true)
        canvas.withSave {
            val factor = (plane.scale / (plane.tile * (1 shl plane.level).toDouble())).toFloat()
            canvas.rotate(plane.angle.toFloat(), width * .5f, height * .5f)
            canvas.scale(factor, factor, width * .5f, height * .5f)
            super.onDraw(canvas)
        }
        if (marks.scene.rings)
            foreground.rings(canvas,plane,width*.5f,height*.5f,min(viewportWidth,viewportHeight))
        foreground.draw(canvas, plane, width, height)
    }

    internal fun coordinate(x: Double, y: Double) = plane.at(x - width*.5, y - height*.5)
    private var tap: Geo? = null
    internal fun detailAt(p: Geo) = if (marks.scene.profile.highlightPaths)
        marks.lines.nearest(p,plane) else null

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (released || !isClickable) return false
        if (marks.scene.frozen) return true
        if (queued && event.actionMasked != MotionEvent.ACTION_MOVE) submitPlane()
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            gestures.onConfirmed = { point ->
                tap = point
                performClick()
            }
        }
        return gestures.handle(event)
    }

    // Keyboard and accessibility clicks use the map centre. Touch clicks wait
    // for confirmation so a double tap never also selects a point.
    override fun performClick(): Boolean {
        if (released || !isClickable) return false
        val point = tap ?: centerPoint
        tap = null
        super.performClick()
        marks.select(point)
        return true
    }

    internal val displayedSample get() = foreground.sample
    internal fun playhead(point: RouteSample?, trail: List<Geo>? = null, follow: Boolean = false) {
        if (released) return
        val previous = foreground.sample
        if (!follow && previous == point && foreground.replay === trail) return
        foreground.sample = point
        foreground.replay = trail
        if (point != null && follow && viewportWidth > 0 && viewportHeight > 0 &&
            !plane.fits(point.at, viewportWidth, viewportHeight)) {
            val x = plane.px(point.at)
            val y = plane.py(point.at)
            // Follow only at the edge. A complete overview stays still. Never fly
            // across a break to a position for which there is no recorded path.
            if (previous?.segment != point.segment ||
                abs(x) > viewportWidth * .49 || abs(y) > viewportHeight * .49) move(point.at)
            else {
                val w = viewportWidth * .34
                val h = viewportHeight * .27
                applyPlane(plane.pan(x.coerceIn(-w, w) - x, y.coerceIn(-h, h) - y))
            }
        }
        invalidate()
    }

    private fun chooseTileSize() = (195 * dp).roundToInt().coerceIn(256, 512)

    init {
        addOnLayoutChangeListener { _,_,_,_,_,_,_,_,_ ->
            if (wide || plane.angle != 0.0) allowRotation()
            if (width > 0 && height > 0) waiting?.let {
                waiting = null
                fit(it)
            }
        }
        setBuiltInZoomControls(false)
        model.frameBufferModel.overdrawFactor = 1.15
        model.displayModel.setFixedTileSize(chooseTileSize())
        model.displayModel.backgroundColor = 0xffe8eadf.toInt()
        setZoomLevelMin(3)
        setZoomLevelMax(19)
        setMapScaleBar(null)
        contentDescription = "Peta offline. Klik untuk memilih pusat peta."
        isClickable = true
        try {
            val file = NationalMap(AssetSlice(ctx.assets, "indonesia.map")) { ctx.store.catalogLabels.covers(it) }
            file.tileRead = marks.lines::collect
            val cache = ViewportTileCache()
            val tiles =
                object : TileRendererLayer(
                    cache,
                    file,
                    model.mapViewPosition,
                    AndroidGraphicFactory.INSTANCE,
                ) {
                    override fun draw(
                        box: BoundingBox,
                        zoom: Byte,
                        canvas: org.mapsforge.core.graphics.Canvas,
                        origin: Point,
                        rotation: Rotation,
                    ) {
                        // The country overview covers this entire layer at low zoom.
                        if (zoom <= 6) return
                        val out = AndroidGraphicFactory.getCanvas(canvas)
                        val night = marks.scene.dark
                        if (night) out.saveLayer(null,nightPaint)
                        try { super.draw(box, zoom, canvas, origin, rotation) }
                        finally { if (night) out.restore() }
                    }
                }
            tiles.setXmlRenderTheme(MapsforgeThemes.DEFAULT)
            addLayer(tiles)
        } catch (e: Exception) {
            failure = "Peta dasar tidak terbaca. " + e.message
            android.util.Log.e("HaulaMap", "Open failed", e)
        }
        addLayer(marks)
    }

    fun release() {
        if (!released) {
            released = true
            removeCallbacks(frame)
            queued = false
            stopCompass()
            removeCallbacks(settle)
            gestures.release()
            destroyAll()
        }
    }

    fun setScene(scene: Scene) {
        if (scene.profile.nightMap && !scene.dark) return setScene(scene.copy(dark=true))
        if (released || marks.scene == scene) return
        if (scene.frozen && !marks.scene.frozen) {
            gestures.release()
            stopCompass()
            applyPlane(plane.copy(angle = 0.0))
            parent?.requestDisallowInterceptTouchEvent(false)
        }
        marks.scene = scene
        marks.requestRedraw()
    }

    val centerPoint get() = plane.center
    val level get() = plane.level

    fun move(p: Geo, z: Int? = null) {
        if (released || !p.valid()) return
        gestures.cancelMotion()
        val zoom = z?.toDouble()?.coerceIn(MIN_ZOOM, MAX_ZOOM) ?: plane.zoom
        applyPlane(plane.copy(center = Geo(p.lat,p.lon), zoom = zoom))
    }

    internal fun touchRadius(at: Geo) = plane.metersPerPixel(at) * dp * 24

    fun zoomBy(delta: Int) {
        if (!released) {
            touched = true
            waiting = null
            gestures.zoomBy(delta)
        }
    }

    fun fit(points: List<Geo>) {
        if (released || points.isEmpty()) return
        if (width <= 0 || height <= 0) {
            waiting = points
            return
        }
        if (!headingMode && plane.angle != 0.0) applyPlane(plane.copy(angle = 0.0))
        val n = points.maxOf { it.lat }
        val s = points.minOf { it.lat }
        val e = points.maxOf { it.lon }
        val w = points.minOf { it.lon }
        val size = model.displayModel.tileSize
        val dx = abs(tileX(e, 0) - tileX(w, 0)) * size
        val dy = abs(tileY(n, 0) - tileY(s, 0)) * size
        val z =
            floor(log2(min(viewportWidth * .75 / max(dx, .001), viewportHeight * .62 / max(dy, .001))))
                .toInt()
                .coerceIn(3, 19)
        val midY = (tileY(n, 0) + tileY(s, 0)) * .5
        val midLat = atan(sinh(PI * (1 - midY * 2))) / RAD
        move(Geo(midLat, (w + e) / 2), if (dx == 0.0 && dy == 0.0) 15 else z)
    }
}

private class MarkLayer(val view: HaulaMap, val dp: Float) : Layer() {
    @Volatile var scene = Scene()
    val lines = TrailLines(dp)
    private var projection: ProjectedTrack? = null
    private val labels = MapLabels()
    private val symbols = MapSymbols()
    private data class VisibleMark(val x: Float, val y: Float, val symbol: MapSymbol, var title: String?, val scale: Float) {
        var textX = 0f
        var baseline = -1f
    }
    private val brush =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    private val places by lazy { view.context.store.places.all }
    private fun peaksFor(data: Scene) = if (data.profile.showPeaks)
        data.peaks.ifEmpty { view.context.store.peaks.value } else emptyList()
    private val overview by lazy { Overview(view.context.assets) }
    private val relief by lazy { view.context.store.terrain?.let { Relief(it, dp) } }

    fun select(at: Geo) {
        val limit = view.plane.metersPerPixel(at) * dp * 22
        val s = scene
        val place = if (view.level >= 12 && s.profile.showPlaces)
            view.context.store.places.nearby(at, limit).firstOrNull()?.first
        else null
        val (pin, peak) = nearestFeature(at, limit, s.pins,
            if (view.level >= 10) peaksFor(s) else emptyList(), place)
        view.onSelect(at, pin, peak)
    }

    override fun draw(
        bounds: BoundingBox,
        zoomLevel: Byte,
        canvas: org.mapsforge.core.graphics.Canvas,
        origin: Point,
        rotation: Rotation,
    ) {
        val s = scene
        val out = AndroidGraphicFactory.getCanvas(canvas)
        val z = zoomLevel.toInt()
        val tile = displayModel.tileSize
        val scale = (1 shl z) * tile.toDouble()
        fun x(p: Geo) = (tileX(p.lon, 0) * scale - origin.x).toFloat()
        fun y(p: Geo) = (tileY(p.lat, 0) * scale - origin.y).toFloat()
        fun visible(p: Geo) =
            p.lat in bounds.minLatitude..bounds.maxLatitude &&
                p.lon in bounds.minLongitude..bounds.maxLongitude
        val pose = view.plane
        val angle = pose.angle.toFloat()
        val factor = (pose.scale / (pose.tile * (1 shl pose.level).toDouble())).toFloat()
        val c = pose.cosA.toFloat() * factor
        val t = pose.sinA.toFloat() * factor
        val cx = out.width * .5f
        val cy = out.height * .5f
        fun ux(px: Float, py: Float) = cx + (px-cx)*c - (py-cy)*t
        fun uy(px: Float, py: Float) = cy + (py-cy)*c + (px-cx)*t
        fun marker(p: Geo, radius: Float) {
            val px = x(p)
            val py = y(p)
            labels.marker(ux(px,py),uy(px,py),radius)
        }
        // Reserve symbols first, then place user labels before the catalog.
        // Screen-relative hit boxes also cover labels near a grid boundary.
        labels.reset(out.width, out.height, dp)
        val marks = ArrayList<VisibleMark>()
        if (rotation.degrees == 0f && view.viewportWidth > 0 && view.viewportHeight > 0) {
            val left = (out.width - view.viewportWidth) / 2f
            val top = (out.height - view.viewportHeight) / 2f
            // Mapsforge includes an off-screen buffer. Prefer a complete label in the viewport.
            labels.avoid(0f, 0f, left + 2 * dp, out.height.toFloat())
            labels.avoid(left + view.viewportWidth - 2 * dp, 0f, left + 2 * dp, out.height.toFloat())
            labels.avoid(0f, 0f, out.width.toFloat(), top + 2 * dp)
            labels.avoid(0f, top + view.viewportHeight - 2 * dp, out.width.toFloat(), top + 2 * dp)
            // Keep mountain names clear of the control strip and center target.
            if (s.mapTools) {
                if (!s.immersive) {
                    labels.avoid(left, top, view.viewportWidth.toFloat(), 68 * dp)
                    labels.avoid(left, top + view.viewportHeight - 75*dp, view.viewportWidth.toFloat(), 75 * dp)
                }
                val compact = view.viewportHeight / dp < (if (s.immersive) 366 else 510)
                if (compact) {
                    labels.avoid(left, out.height / 2f - 28*dp, 174*dp, 56*dp)
                    labels.avoid(left + view.viewportWidth - 116*dp, out.height / 2f - 28*dp, 116*dp, 56*dp)
                } else {
                    labels.avoid(left, out.height / 2f - 112*dp, 66*dp, 224*dp)
                    val controls = (if (s.immersive) 182 else 254) * dp
                    labels.avoid(left + view.viewportWidth - 65*dp, top, 65*dp, controls)
                    labels.avoid(left + view.viewportWidth - 65*dp, top + view.viewportHeight - controls, 65*dp, controls)
                }
                val footer = top + view.viewportHeight - (if (s.immersive) 12 else 72) * dp
                labels.avoid(left, footer - 26*dp, 204*dp, 32*dp)
                val scaleLeft = if (compact && view.viewportWidth / dp >= 500) 184*dp else 0f
                labels.avoid(left + scaleLeft, footer - 54*dp, 134*dp, 30*dp)
            }
            if (s.previewTools || view.clipped) {
                val offset = if (view.clipped) 70 * dp else 0f
                if (view.clipped) {
                    labels.avoid(left, top, view.viewportWidth.toFloat(), offset)
                    labels.avoid(left,out.height / 2f - 25*dp,62*dp,50*dp)
                }
                if (view.clipped && view.viewportHeight / dp < 294)
                    labels.avoid(left + view.viewportWidth - 213*dp, top + offset, 213*dp, 51*dp)
                else labels.avoid(left + view.viewportWidth - 65*dp, top + offset, 65*dp, 211*dp)
                labels.avoid(left, top + view.viewportHeight - 35*dp, 207*dp, 35*dp)
                labels.avoid(left, top + view.viewportHeight - 68*dp, 135*dp, 35*dp)
            }
            if (s.ruler) {
                labels.marker(out.width / 2f, out.height / 2f, 18 * dp)
                labels.avoid(left + view.viewportWidth - 65 * dp, out.height / 2f - 81*dp, 65*dp, 162*dp)
            }
        }
        val reduceCatalog = s.reference.size > 1 && z < 15 && (s.previewTools || view.clipped || s.paper)
        fun pin(p: Geo, symbol: MapSymbol, title: String?, factor: Float, catalog: Boolean = false) {
            val px = ux(x(p),y(p))
            val py = uy(x(p),y(p))
            if (catalog && reduceCatalog) {
                val half = dp * if (z < 14) 10f else 8f
                if (!labels.contour(px-half,py-half,half*2,half*2)) return
            } else labels.marker(px, py, 8f * dp * factor)
            marks += VisibleMark(px, py, symbol, title, if (catalog && reduceCatalog) factor*.88f else factor)
        }
        for (p in s.pins) if (visible(p.at)) {
            pin(p.at, MapSymbol.from(p.type), if (z >= 11) p.name else null, 1.12f)
        }
        if (reduceCatalog) {
            // Preserve the GPX and every personal pin. Space out only nearby
            // catalog symbols until there is room for all of them at z15.
            s.reference.firstOrNull()?.let { marker(it,dp*11) }
            s.reference.lastOrNull()?.let { marker(it,dp*11) }
        }
        if (z >= 10) for (p in peaksFor(s)) if (visible(p.at)) {
            val altitude = p.at.ele
            val name = when {
                z < 12 -> null
                altitude == null || altitude.roundToInt().toString() in p.name -> p.name
                else -> p.name.take(24) + " · " + altitude.roundToInt() + " m"
            }
            pin(p.at, MapSymbol.Peak, name, if (z >= 12) 1f else .76f, catalog = true)
        }
        if (z >= 12 && s.profile.showPlaces) for (p in places) if (visible(p.at)) {
            val generic = p.name.equals(p.type, true) || p.name.equals("camp", true)
            val caption = p.name.takeIf { z >= 13 && (!generic || z >= 16) }
            pin(p.at, MapSymbol.from(p.type), caption, if (z >= 14) 1f else .82f, catalog = true)
        }
        val journey = s.reference.ifEmpty { s.path }
        fun reserveDot(at: Geo) { marker(at, dp * 8) }
        if (s.ruler) journey.forEach(::reserveDot)
        else {
            journey.firstOrNull()?.let(::reserveDot)
            journey.lastOrNull()?.let(::reserveDot)
        }
        s.position?.let { marker(it, dp * 11) }
        s.target?.let { marker(it, dp * 10) }
        val pts = s.reference
        val ref = when {
            s.ruler || pts.size < 2 -> null
            projection?.source === pts -> projection
            else -> ProjectedTrack(pts)
        }
        projection = ref
        val guides = mutableListOf<Pair<TrackGuide,String>>()
        if (s.guides && ref != null && z >= 9) {
            brush.textSize = 10.5f*dp
            ref.guides(scale, origin.x, origin.y, out.width, out.height, guideStep(z)) { g ->
                val title = if (g.distance == 0L) "" else trailDistance(g.distance.toDouble())
                val w = if (title.isEmpty()) 15*dp else brush.measureText(title) + 11*dp
                if (labels.contour(ux(g.x,g.y) - w*.5f, uy(g.x,g.y)-9*dp, w, 18*dp))
                    guides.add(g to title)
            }
        }
        brush.typeface = Typeface.DEFAULT_BOLD
        brush.textSize = 11.5f * dp
        for (mark in marks) {
            val name = mark.title?.take(36) ?: continue
            val w = brush.measureText(name) + dp * 5
            val gap = 12 * dp * mark.scale
            if (!labels.place(mark.x, mark.y, w, 17 * dp, gap)) {
                // Keep the summit identifiable on narrow screens even if its height cannot fit.
                if (mark.symbol != MapSymbol.Peak || " · " !in name) continue
                val short = name.substringBefore(" · ").removePrefix("Gunung ")
                if (!labels.place(mark.x, mark.y, brush.measureText(short) + dp * 5, 17 * dp, gap)) continue
                mark.title = short
            }
            mark.textX = labels.left + dp * 2.5f
            mark.baseline = labels.top + dp * 12.5f
        }
        if (z <= 6) overview.draw(out, origin, scale, dp, z, s.dark)
        if (z >= 10 && (s.profile.showContours || s.profile.showRelief))
            relief?.draw(out, z, tile, origin, s.profile.showRelief, s.profile.showContours, labels, s.dark)
        if (s.dark && z > 6) out.drawColor(0x30042523)
        if (s.profile.highlightPaths) lines.draw(out, z, tile, origin, s.dark)
        fun stroke(line: Path, color: Int, thickness: Float, dash: Boolean, darkOutline: Boolean = false) {
            brush.style = Paint.Style.STROKE
            brush.color = if (darkOutline) 0xed102329.toInt() else 0xddffffff.toInt()
            brush.strokeWidth = dp * (thickness + 1.65f)
            out.drawPath(line, brush)
            brush.color = color
            brush.strokeWidth = dp * thickness
            if (dash) brush.pathEffect = DashPathEffect(floatArrayOf(dp * 8, dp * 4), 0f)
            out.drawPath(line, brush)
            brush.pathEffect = null
        }
        fun route(pts: List<Geo>, color: Int, thickness: Float, dash: Boolean = false) {
            if (pts.isEmpty()) return
            val line = Path()
            var px = 0f
            var py = 0f
            var connected = false
            pts.forEachIndexed { i, p ->
                val xx = x(p)
                val yy = y(p)
                if (i == 0 || p.start) {
                    connected = false
                    val isolated = i == pts.lastIndex || pts[i + 1].start
                    if (isolated && xx >= 0 && yy >= 0 && xx <= out.width && yy <= out.height) {
                        line.moveTo(xx, yy)
                        line.lineTo(xx + 0.01f, yy)
                    }
                } else {
                    val skip =
                        (xx < 0 && px < 0) ||
                            (yy < 0 && py < 0) ||
                            (xx > out.width && px > out.width) ||
                            (yy > out.height && py > out.height)
                    if (skip) connected = false
                    else {
                        if (!connected) line.moveTo(px, py)
                        line.lineTo(xx, yy)
                        connected = true
                    }
                }
                px = xx
                py = yy
            }
            stroke(line,color,thickness,dash)
        }
        fun reference(track: ProjectedTrack) {
            val quality = s.quality?.bands?.takeIf { it.size == pts.size }
            val paths = if (s.profile.gradient || quality != null) Array(4) { Path() } else null
            var previousBand = -1
            val line = Path()
            var connected = -1
            track.visible(scale, origin.x, origin.y, out.width, out.height) { first, last ->
                var px = if (first == 0) 0f else (track.x[first-1]*scale-origin.x).toFloat()
                var py = if (first == 0) 0f else (track.y[first-1]*scale-origin.y).toFloat()
                for (i in first until last) {
                    val x = (track.x[i]*scale-origin.x).toFloat()
                    val y = (track.y[i]*scale-origin.y).toFloat()
                    if (i == 0 || pts[i].start) {
                        if ((i == pts.lastIndex || pts[i+1].start) && x >= 0 && y >= 0 && x <= out.width && y <= out.height) {
                            line.moveTo(x,y)
                            line.lineTo(x+.01f,y)
                        }
                    } else if ((quality == null || quality[i] >= 0) && max(px,x) >= 0 && max(py,y) >= 0 &&
                        min(px,x) <= out.width && min(py,y) <= out.height) {
                        val joined = connected == i-1
                        if (!joined) line.moveTo(px,py)
                        line.lineTo(x,y)
                        connected = i
                        val band = (quality?.get(i) ?: track.grade[i]).toInt()
                        if (paths != null && band >= 0) {
                            if (!joined || previousBand != band) paths[band].moveTo(px,py)
                            paths[band].lineTo(x,y)
                        }
                        previousBand = band
                    }
                    px = x
                    py = y
                }
            }
            if (s.paper) stroke(line,0xff10191a.toInt(),3.6f,false)
            else if (quality == null) stroke(line,if (s.dark) 0xffff9c63.toInt() else 0xffe25815.toInt(),4.4f,true,darkOutline=s.dark)
            else stroke(line,0xffeff3ee.toInt(),4.4f,false)
            paths?.forEachIndexed { i, path ->
                if (quality != null) {
                    brush.color = qualityColors[i]
                    if (i > 0) brush.pathEffect = DashPathEffect(floatArrayOf(dp * when(i) {
                        1 -> 14f
                        2 -> 5f
                        else -> .35f
                    }, dp*6f),0f)
                } else brush.color = if (s.dark) gradeNight[i] else gradeColors[i]
                out.drawPath(path,brush)
                brush.pathEffect = null
            }
        }
        fun dot(p: Geo, color: Int, r: Float) {
            if (!visible(p)) return
            brush.style = Paint.Style.FILL
            brush.color = -1
            out.drawCircle(x(p), y(p), dp * (r + 2), brush)
            brush.color = color
            out.drawCircle(x(p), y(p), dp * r, brush)
        }
        for (r in s.other) route(r, 0x955e51a6.toInt(), 2f)
        route(s.secondary, 0xff7434a5.toInt(), 3f)
        if (ref != null) reference(ref) else route(s.reference, 0xffed671c.toInt(), 4.4f, true)
        if (s.ruler && s.reference.isNotEmpty()) {
            // Render the guide during the existing Mapsforge pass, without
            // pushing camera coordinates back into Scene on every pan.
            route(listOf(s.reference.last(), view.centerPoint), 0xff1b6274.toInt(), 2.5f, true)
        }
        route(s.path, 0xff00875e.toInt(), 3.7f)
        if (s.highlight.isNotEmpty()) route(s.highlight, 0xff006694.toInt(), 5.3f)
        if (guides.isNotEmpty()) {
            brush.textSize = 10.5f*dp
            brush.typeface = Typeface.DEFAULT_BOLD
            val color = if (s.dark) 0xffcff59d.toInt() else 0xff123d39.toInt()
            val paper = if (s.dark) 0xff123d39.toInt() else 0xfffffff6.toInt()
            val arrow = Path()
            for ((g,name) in guides) {
                if (name.isEmpty()) {
                    val u = g.ux*dp
                    val v = g.uy*dp
                    arrow.rewind()
                    arrow.moveTo(g.x-4*u-4*v,g.y-4*v+4*u)
                    arrow.lineTo(g.x+3*u,g.y+3*v)
                    arrow.lineTo(g.x-4*u+4*v,g.y-4*v-4*u)
                    brush.style = Paint.Style.STROKE
                    brush.color = paper
                    brush.strokeWidth = dp*4.6f
                    out.drawPath(arrow,brush)
                    brush.color = color
                    brush.strokeWidth = dp*2.1f
                    out.drawPath(arrow,brush)
                } else {
                    out.withSave {
                        out.rotate(-angle, g.x, g.y)
                        out.scale(1f/factor, 1f/factor, g.x, g.y)
                        val w = brush.measureText(name)*.5f
                        brush.style = Paint.Style.FILL
                        brush.color = paper
                        out.drawRoundRect(g.x-w-5*dp,g.y-9*dp,g.x+w+5*dp,g.y+9*dp,6*dp,6*dp,brush)
                        brush.color = color
                        out.drawRoundRect(g.x-w-4*dp,g.y-8*dp,g.x+w+4*dp,g.y+8*dp,5*dp,5*dp,brush)
                        brush.color = paper
                        out.drawText(name,g.x-w,g.y+3.5f*dp,brush)
                    }
                }
            }
        }
        out.withSave {
            out.rotate(-angle, cx, cy)
            out.scale(1f/factor, 1f/factor, cx, cy)
            for (i in marks.indices.reversed()) {
                val mark = marks[i]
                symbols.draw(out, mark.x, mark.y, dp * mark.scale, mark.symbol, s.dark)
            }
            brush.typeface = Typeface.DEFAULT_BOLD
            brush.textSize = 11.5f * dp
            for (mark in marks) {
                if (mark.baseline < 0f) continue
                val name = mark.title?.take(36) ?: continue
                val left = mark.textX
                val baseline = mark.baseline
                brush.style = Paint.Style.STROKE
                brush.strokeWidth = 3.4f * dp
                brush.color = if (s.dark) 0xfa102625.toInt() else 0xfcfffef7.toInt()
                out.drawText(name, left, baseline, brush)
                brush.style = Paint.Style.FILL
                brush.color = if (s.dark) mark.symbol.light else mark.symbol.color
                out.drawText(name, left, baseline, brush)
            }
        }
        // Route endpoints must stay visible when exactly on a summit, camp or water marker.
        if (s.ruler) for (p in s.reference) dot(p, 0xffbb4e14.toInt(), 4.5f)
        journey.firstOrNull()?.let { dot(it, 0xff213e35.toInt(), 5f) }
        journey.lastOrNull()?.let { dot(it, 0xffe15a1e.toInt(), 5f) }
        s.target?.let { dot(it, 0xffad3657.toInt(), 7f) }
        s.position?.let { p ->
            if (s.accuracy != null) {
                val radius = (s.accuracy * scale / (cos(p.lat * RAD) * 2 * PI * EARTH)).toFloat()
                brush.style = Paint.Style.FILL
                brush.color = if (s.lastKnown) 0x30d68922 else 0x302672dc
                out.drawCircle(x(p), y(p), radius.coerceIn(0f, 6000f), brush)
            }
            dot(p, when { s.lastKnown -> 0xffc9770c.toInt(); s.off -> 0xffcf292c.toInt(); else -> 0xff166be2.toInt() }, 8f)
        }
    }
}
