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
import org.mapsforge.core.graphics.TileBitmap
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
    val codeBox: List<Geo> = emptyList(),
    val zones: List<Geo> = emptyList(),
    val zoneRadius: Int = 0,
    val visits:List<VisitCell> = emptyList(),
    val companion:Geo? = null,
    val observedAt:Long?=null,
    val motionSpeed:Double?=null,
    val signalPower:Float?=null,
    val stepSketch:Boolean=false,
    val visual:Geo?=null,
    val suspect:Boolean=false,
) {
    internal val foregroundTrail get() = (mapTools || previewTools) && !ruler && !paper &&
        !profile.gradient && quality==null && path.isEmpty() && secondary.isEmpty() && highlight.isEmpty()
    internal val screenWays get() = (mapTools || previewTools) && !ruler && !paper &&
        (reference.isEmpty() || foregroundTrail) && path.isEmpty() && secondary.isEmpty() &&
        other.isEmpty() && highlight.isEmpty() && visits.isEmpty()
    internal val satellite get() = profile.field.satellite && !profile.field.trailOnly && !paper
    internal fun fieldLayers()=if (!profile.field.trailOnly || paper) this else
        copy(profile=profile.copy(showPlaces=false,showContours=true,showRelief=false,highlightPaths=true))

    // Only data painted into the north-up buffer can invalidate the expensive
    // background. The reticle, accuracy, fix status and distance rings are live.
    internal fun sameLayers(next: Scene): Boolean {
        val a = profile
        val b = next.profile
        if (satellite != next.satellite || a.showPeaks != b.showPeaks || a.showPlaces != b.showPlaces ||
            a.showRelief != b.showRelief || a.showContours != b.showContours ||
            a.highlightPaths != b.highlightPaths || a.gradient != b.gradient ||
            a.field.graphics.crisp != b.field.graphics.crisp) return false
        return copy(profile = b, position = next.position, accuracy = next.accuracy, off = next.off,
            lastKnown = next.lastKnown, rings = next.rings, frozen = next.frozen,
            observedAt=next.observedAt, motionSpeed=next.motionSpeed, signalPower=next.signalPower,
            stepSketch=next.stepSketch, visual=next.visual,suspect=next.suspect,
            companion=next.companion, codeBox = next.codeBox, zones = next.zones, zoneRadius = next.zoneRadius) == next
    }
}

// Mapsforge calls setWorkingSet before drawing each frame. If the set cannot fit,
// inserting one missing tile evicts another visible tile and starts an endless redraw.
internal class ViewportTileCache(private val backdrop: TileBackdrop? = null) : InMemoryTileCache(24) {
    // Only the layer manager calls getImmediately in a draw. Worker threads
    // use get/containsKey/put and never access these per-frame collections.
    private val gaps = ArrayList<Tile>()
    private val transitions=HashMap<Tile,Long>()
    private val fading=ArrayList<Tile>()
    var continuing=false
        private set
    private var now=0L
    private val gapMask = Path()
    private var zoom = -1
    private var refining=false
    val missing get() = gaps.isNotEmpty()

    fun beginFrame(level: Byte) {
        gaps.clear()
        fading.clear()
        continuing=false
        now=android.os.SystemClock.uptimeMillis()
        if(level.toInt()!=zoom) {
            refining=zoom>=0 && level.toInt()>zoom
            transitions.clear(); backdrop?.focus(level.toInt())
        }
        zoom = level.toInt()
    }

    // A prefetched tile may first be needed by a rotating edge before it
    // has ever been part of a normal draw. Retain only native base pixels.
    @Synchronized
    override fun put(key:Job, bitmap:TileBitmap) {
        super.put(key,bitmap)
        backdrop?.retain(key.tile,bitmap)
    }

    override fun getImmediately(key: Job): TileBitmap? {
        val image = super.getImmediately(key)
        if (backdrop != null && key.tile.zoomLevel.toInt() == zoom) {
            if (image == null) gaps.add(key.tile)
            else {
                backdrop.retain(key.tile,image)
                if(key.tile in transitions) fading.add(key.tile)
            }
        }
        return image
    }

    fun fillGaps(canvas: org.mapsforge.core.graphics.Canvas, origin: Point, context:Overview?=null,dp:Float=1f) {
        // A first jump from the national overview may have no native parent.
        // Draw only the missing rectangles, in the same Mercator projection,
        // before the cached ancestors and finer quadrants replace them.
        if (context!=null && gaps.isNotEmpty() && zoom in 7..9) {
            val out=AndroidGraphicFactory.getCanvas(canvas)
            val mask=gapMask.apply { rewind() }
            for (tile in gaps) {
                val s=tile.tileSize
                val x=(tile.tileX*s-origin.x).roundToInt().toFloat()
                val y=(tile.tileY*s-origin.y).roundToInt().toFloat()
                mask.addRect(x,y,x+s,y+s,Path.Direction.CW)
            }
            out.withSave {
                out.clipPath(mask)
                context.draw(out,origin,(1 shl zoom)*gaps[0].tileSize.toDouble(),dp,zoom,false,labels=false)
            }
        }
        if (backdrop!=null) {
            for(tile in fading) {
                val start=transitions[tile] ?: continue
                if(start<0) transitions[tile]=now
                val alpha=tileBlend(if(start<0) 0L else now-start)
                if(alpha>.05f && backdrop.draw(canvas,tile,origin,alpha)) continuing=true
                else transitions.remove(tile)
            }
            for(tile in gaps) {
                // A restored native tile is already sharp. Never cover it
                // with a coarser ancestor when returning to a previous scale.
                val refine=refining && transitions.size<64 && !backdrop.contains(tile)
                if(backdrop.draw(canvas,tile,origin) && refine) transitions[tile]=-1L
            }
            if(transitions.size>=64) transitions.keys.retainAll((fading+gaps).toSet())
        }
        gaps.clear()
    }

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
    @Volatile private var released = false
    @Volatile internal var prefetch=true
    @Volatile private var sleeping=false
    @Volatile private var vector=LeadVector()
    @Volatile private var zoomHint:Tile?=null
    @Volatile private var corridorIndex:Double?=null
    @Volatile private var outbound=true
    internal fun prepareZoom(at:Geo,z:Int) {
        if(!prefetch || z !in 7..19 || !at.valid()) return
        val last=(1 shl z)-1
        zoomHint=Tile(tileX(at.lon,z).toInt().coerceIn(0,last),tileY(at.lat,z).toInt().coerceIn(0,last),z.toByte(),plane.tile)
    }

    internal fun dormant(value:Boolean) {
        if(released || value==sleeping) return
        sleeping=value
        if(value) {
            vector=LeadVector()
            zoomHint=null
            gestures.cancelMotion()
            removeCallbacks(settle)
            removeCallbacks(reveal)
        } else {
            if(!detailReady || !marks.screenVectors) {
                marks.screenVectors=true
                marks.requestRedraw()
            }
            postInvalidateOnAnimation()
        }
    }
    @Volatile internal var timings:TileFrames?=null
        private set
    private var inputTime=0L
    internal var stats:FrameWindow?
        get() = timings?.target
        set(value) {
            if (timings?.target===value) return
            inputTime=0L
            timings=value?.let(::TileFrames)
        }
    private var acceleratedSurface = false
    private var touching = false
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
        val playback = clipWidth > 0
        clipWidth = w
        clipHeight = h
        // The two playback pages move from a route overview to the cursor.
        // Reserve the margin once, even when the visible panel resizes.
        if (playback != clipped) model.frameBufferModel.overdrawFactor = bufferFactor()
        marks.requestRedraw()
    }

    // AndroidView lives inside several scrolling Compose pages. Hand the complete
    // gesture to the map, including its first MOVE and second pinch pointer.
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (marks.scene.frozen) return true
        val action = event.actionMasked
        if(action==MotionEvent.ACTION_MOVE || action==MotionEvent.ACTION_DOWN) inputTime=event.eventTime
        if (action == MotionEvent.ACTION_DOWN) {
            touching = true
            touched = true
            waiting = null
            parent?.requestDisallowInterceptTouchEvent(true)
        }
        val handled = super.dispatchTouchEvent(event)
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL ||
            (action == MotionEvent.ACTION_DOWN && !handled)) {
            touching = false
            if (submitted !== plane) submitPlane()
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
        private set(value) {
            val changed = field.center != value.center
            field = value
            if (changed) onCenter?.invoke(value.center)
        }
    internal var onCenter: ((Geo) -> Unit)? = null
    internal val angle = androidx.compose.runtime.mutableFloatStateOf(0f)
    internal var onTurn: () -> Unit = {}
    internal val indicator get()=marks.scene.position
    internal val preview get()=marks.scene.lastKnown
    internal val mapTools get() = marks.scene.mapTools
    private val gestures = MapGestures(this)
    private val foreground = MapForeground(dp)
    private val ink = MapInk(dp)
    private val backdrop = (ctx.applicationContext as HaulaApp).baseTiles
    private val boundsOnScreen = android.graphics.Rect()
    private fun bufferFactor(): Double = when {
        !clipped -> 1.15
        Runtime.getRuntime().maxMemory() < (192L shl 20) -> 1.23
        else -> 1.40
    }
    private var turnBuffer: Dimension? = null
    private val wide get() = turnBuffer != null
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
        val side = turnSpan(width, height)
        val factor = bufferFactor()
        val size = Dimension(turnExtent(width, side, factor), turnExtent(height, side, factor))
        if (frameBuffer.dimension != size) {
            // Both buffers are recreated even if a late layout reset them
            // between two draws and the on-screen size looks unchanged.
            invalidatedImage = model.frameBufferModel.mapPosition
            frameBuffer.setDimension(size)
            layerManager.redrawLayers()
        }
        turnBuffer = size
    }

    // Composition, memory recovery and the renderer's own layout can all
    // occur after our first layout callback. Recheck at presentation time.
    // An established size is only restored when it has actually changed.
    private fun keepRotationRoom() {
        val expected = turnBuffer
        if (expected != null) {
            if (frameBuffer.dimension != expected) allowRotation()
        } else if (plane.angle != 0.0 || canPrepareTurn()) {
            allowRotation()
        }
    }

    private val settle = Runnable {
        if (!released && !sleeping) {
            marks.screenVectors=true
            marks.requestRedraw()
        }
    }
    private val reveal=Runnable { if(!released && !sleeping && !touching) marks.requestRedraw() }
    // Keep all touch samples for precise picking, but update the tile renderer
    // just once per display frame, even on high-rate touch panels.
    private var submitted = plane
    private var queued = false
    private val frame = Runnable { queued = false; submitPlane() }
    internal fun applyPlane(next: MapPlane, touch: Boolean = false) {
        if (released || !next.center.valid() || !next.zoom.isFinite() || !next.angle.isFinite()) return
        if(prefetch && !sleeping) vector=vector.next(plane,next,android.os.SystemClock.uptimeMillis())
        plane = next
        if (touch && isAttachedToWindow) {
            // Unaccelerated displays can rasterise public paths once on the
            // tile worker during a gesture. Switch back to crisp screen paths
            // as a complete frame, never half old and half new. Do not bake
            // GPX or location into those public ways.
            if (!acceleratedSurface && marks.scene.screenWays && marks.scene.profile.highlightPaths) {
                marks.screenVectors=false
                removeCallbacks(settle)
                postDelayed(settle,100L)
            }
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
        // Small drags need only a screen translation. Commit even a tiny
        // final displacement when the gesture ends, to keep picks precise.
        if (touching && previous.level==next.level && previous.angle==next.angle &&
            hypot(next.x-previous.x,next.y-previous.y)*next.scale < min(10.0*dp,.033*min(width,height))) {
            if (!drawing) invalidate()
            return
        }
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

    internal fun sketch(value:StepHint?) {
        if(foreground.hint!=value) { foreground.hint=value; invalidate() }
    }

    internal fun face(degrees: Float?,weak:Boolean=false) {
        if (foreground.bearing != degrees || foreground.weakBearing != weak) {
            foreground.weakBearing = weak
            foreground.bearing = degrees
            dirty(marks.scene.visual ?: marks.scene.position,null)
        }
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

    internal var magnify = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }
    internal var lensAt:Geo? = null
        set(value) { field=value; invalidate() }
    private val lensPen = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    override fun onDraw(canvas: Canvas) {
        // A hardware-accelerated window can also draw into a software Canvas.
        acceleratedSurface=canvas.isHardwareAccelerated
        keepRotationRoom()
        if (queued) submitPlane(drawing = true)
        drawPlane(canvas)
        drawWays(canvas)
        val track=marks.projection
        if (track!=null && track.source === marks.scene.reference && marks.scene.foregroundTrail) {
            foreground.route(canvas, plane, track, width, height, marks.scene)
        }
        drawInk(canvas)
        if (magnify || lensAt!=null) drawDetail(canvas)
        if (marks.scene.rings)
            foreground.rings(canvas,plane,width*.5f,height*.5f,min(viewportWidth,viewportHeight))
        foreground.draw(canvas, plane, width, height, marks.scene)
        if (foreground.animating) postInvalidateOnAnimation()
        timings?.drawn(inputTime)
    }

    private fun drawWays(canvas:Canvas) {
        val s=marks.scene
        if(frontVectors && s.screenWays && s.profile.highlightPaths && plane.level>=13)
            marks.lines.screen(canvas,plane,width,height,s.dark || s.satellite,s.profile.field.graphics.crisp)
    }

    private fun drawInk(canvas: Canvas) {
        val s = marks.scene
        ink.draw(canvas, frontLegend, plane, s, width, height, viewportWidth, viewportHeight, clipped)
        ink.endpoints(canvas, plane, s, width, height)
    }

    // Reuse the displayed frame without requesting a second tile set or copying a bitmap.
    private fun drawDetail(canvas: Canvas) {
        val x = width * .5f + (lensAt?.let { plane.px(it).toFloat() } ?: 0f)
        val y = height * .5f + (lensAt?.let { plane.py(it).toFloat() } ?: 0f)
        val h = minOf(40f * dp, height * .16f)
        val w = minOf(74f * dp, width * .30f)
        if (h < 12 * dp || w < 24 * dp) return
        val cy = if (y < 2*h+32*dp) y+h+24*dp else y-h-24*dp
        canvas.withSave {
            canvas.clipRect(x-w, cy-h, x+w, cy+h)
            canvas.translate(x, cy)
            canvas.scale(2f, 2f)
            canvas.translate(-x, -y)
            drawPlane(canvas)
            drawWays(canvas)
            val track = marks.projection
            if (track != null && track.source===marks.scene.reference && marks.scene.foregroundTrail)
                foreground.route(canvas, plane, track, width, height, marks.scene)
            drawInk(canvas)
        }
        for (pass in 0..1) {
            lensPen.color = if (pass == 0) 0xffffffff.toInt() else 0xff004f46.toInt()
            lensPen.strokeWidth = if (pass == 0) 4f * dp else 2f * dp
            canvas.drawRect(x-w, cy-h, x+w, cy+h, lensPen)
            canvas.drawLine(x-8*dp,cy,x+8*dp,cy,lensPen)
            canvas.drawLine(x,cy-8*dp,x,cy+8*dp,lensPen)
        }
    }

    // Called only from onDraw, with two different transforms when the lens is on.
    // View.draw() here would re-enter this view and duplicate the controls.
    @android.annotation.SuppressLint("WrongCall")
    private fun drawPlane(canvas: Canvas) {
        canvas.withSave {
            val factor = (plane.scale / (plane.tile * (1 shl plane.level).toDouble())).toFloat()
            canvas.rotate(plane.angle.toFloat(), width * .5f, height * .5f)
            canvas.scale(factor, factor, width * .5f, height * .5f)
            // A following camera moves by fractions of a pixel. Translate the
            // existing north-up buffer until it is time to request new geometry.
            if (plane !== submitted) {
                val units = plane.scale / factor
                canvas.translate(((submitted.x - plane.x) * units).toFloat(),
                    ((submitted.y - plane.y) * units).toFloat())
            }
            // Resizing both backing bitmaps discards the pixels while
            // Mapsforge still exposes the pose of the old front buffer.
            // A swap publishes a new MapPosition, even at the same centre.
            val size = frameBuffer.dimension
            if (size != previousSize) {
                previousSize = size
                invalidatedImage = model.frameBufferModel.mapPosition
            }
            super.onDraw(canvas)
            coverExposedEdges(canvas)
        }
    }

    // The foreground and taps must keep up with the gesture even if the map
    // worker is one frame behind. Fill only newly exposed strips from recent
    // geographic tiles. Never draw over a finished frame or reuse user marks.
    // Mapsforge publishes the actual displayed pose while swapping buffers.
    // A worker may start another frame immediately after that swap. Read
    // the completed layer metadata here, not the in-flight state on draw.
    private var front: MapPosition? = null
    private var frontSize: Dimension? = null
    private var frontComplete = false
    private var frontHighlight = false
    private var frontVectors=true
    private var frontDark = false
    private var frontLegend = MapLegend()
    private val onSwap = org.mapsforge.map.model.common.Observer {
        val position = model.frameBufferModel.mapPosition
        if (position != null && position !== front) {
            front = position
            frontSize = marks.finishedSize
            frontComplete = marks.nativeReady
            frontHighlight = marks.renderedHighlight
            frontVectors=marks.returnedVectors
            frontDark = marks.renderedDark
            frontLegend = marks.legend
            timings?.publish()
        }
    }
    internal val detailReady: Boolean
        get() = frontComplete && front !== invalidatedImage && frontSize == frameBuffer.dimension &&
            front?.zoomLevel?.toInt() == plane.level && frontHighlight == marks.scene.profile.highlightPaths &&
            frontDark == marks.scene.dark

    private var previousSize: Dimension? = null
    private var invalidatedImage: MapPosition? = null
    private fun coverExposedEdges(canvas: Canvas) {
        val pose = submitted
        val z = pose.level
        if (released) return
        val size = frameBuffer.dimension ?: return
        // After a long GPS jump the old national frame can magnify a
        // single pixel to cover the display. Draw any available local
        // tiles over that image as soon as workers have delivered them.
        val displayed=model.frameBufferModel.mapPosition
        // A worker may have finished a draw for the previous size after
        // setDimension. Its bitmap was discarded at the swap even though
        // a new pose is visible. Continue covering it until a valid swap.
        if (displayed!=null && frontSize!=size && displayed!==invalidatedImage) {
            invalidatedImage=displayed
            marks.requestRedraw()
        }
        val frame = displayed?.takeUnless {
            it === invalidatedImage || abs(z-it.zoomLevel.toInt())>2
        }
        if (frame != null) invalidatedImage = null
        val unit = pose.tile
        val side = 1 shl z
        val scale = unit.toDouble()*side
        val x0 = pose.x*scale - width*.5
        val y0 = pose.y*scale - height*.5
        val clip = boundsOnScreen
        if (!canvas.getClipBounds(clip)) return
        var paintedLeft = 0f
        var paintedTop = 0f
        // The displayed bitmap can be from another integral zoom. Its
        // bounds must undergo exactly the same scale as its texture.
        val ratio = if (frame==null) 1.0 else Math.scalb(1.0,z-frame.zoomLevel.toInt())
        val imageWidth = (size.width*ratio).toFloat()
        val imageHeight = (size.height*ratio).toFloat()
        if (frame != null) {
            val x = (tileX(frame.latLong.longitude,0)*scale - x0 - imageWidth*.5).toFloat()
            val y = (tileY(frame.latLong.latitude,0)*scale - y0 - imageHeight*.5).toFloat()
            if (x <= clip.left && y <= clip.top && x+imageWidth >= clip.right && y+imageHeight >= clip.bottom) return
            if (!canvas.clipOutRect(x,y,x+imageWidth,y+imageHeight)) return
            paintedLeft = x
            paintedTop = y
        }
        val origin = Point(x0,y0)
        if (z<=9) marks.readyOverview()?.draw(canvas,origin,scale,dp,z,marks.scene.dark,labels=false)
        if (z<=6) return
        val layer = AndroidGraphicFactory.createGraphicContext(canvas)
        val night = marks.scene.dark
        if (night) canvas.saveLayer(null,nightPaint)
        try {
            val west = floor((x0+clip.left)/unit).toInt().coerceAtLeast(0)
            val east = floor((x0+clip.right)/unit).toInt().coerceAtMost(side-1)
            val north = floor((y0+clip.top)/unit).toInt().coerceAtLeast(0)
            val south = floor((y0+clip.bottom)/unit).toInt().coerceAtMost(side-1)
            val terrain=if(z>=10 && marks.scene.profile.showRelief) marks.readyRelief() else null
            for (y in north..south) for (x in west..east) {
                val left = (x*unit-x0).toFloat()
                val top = (y*unit-y0).toFloat()
                if (frame != null && left >= paintedLeft && top >= paintedTop &&
                    left+unit <= paintedLeft+imageWidth && top+unit <= paintedTop+imageHeight) continue
                backdrop.draw(layer,Tile(x,y,z.toByte(),unit),origin,terrain=terrain)
            }
        } finally {
            if (night) canvas.restore()
            layer.destroy()
        }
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

    internal fun comparePositions(first: Geo?, second: Geo?) {
        if (released || (first == foreground.first && second == foreground.second)) return
        foreground.first = first
        foreground.second = second
        invalidate()
    }
    internal val displayedSample get() = foreground.sample
    private var followOrigin: MapPlane? = null
    private var followTime = Long.MIN_VALUE

    internal fun startFollow() {
        if (released) return
        gestures.cancelMotion()
        followOrigin = plane
        followTime = Long.MIN_VALUE
    }

    internal fun finishFollow() {
        corridorIndex=null
        playbackFollowing=false
        followOrigin = null
        if (!released && !queued && plane !== submitted) submitPlane()
    }

    private fun followPlane(next: MapPlane) {
        if (released || touching || !next.center.valid()) return
        plane = next
        // Stay within the frame buffer's overscan even in short landscape views.
        val margin = min(9.0 * dp, .038 * min(width, height))
        // Fractional zoom is a canvas transform. The north-up layer needs a
        // new tile set only on a level change or a significant translation.
        if (submitted.level != next.level || submitted.angle != next.angle ||
            hypot(next.x - submitted.x, next.y - submitted.y) * next.scale >= margin) submitPlane()
        else invalidate()
    }

    @Volatile private var leadPoint: Geo?=null
    private var originalZoom:Double?=null
    internal fun manualCamera() { originalZoom=null; priorTourZoom=null; leadPoint=null; corridorIndex=null }
    @Suppress("DEPRECATION")
    private fun dirty(from:Geo?,to:Geo?) {
        // Android can coalesce or widen the damage area. No tile request here.
        val at=from ?: to ?: return invalidate()
        val end=to ?: at
        val x=width*.5+plane.px(at); val y=height*.5+plane.py(at)
        val a=width*.5+plane.px(end); val b=height*.5+plane.py(end)
        val pad=48*dp
        if(x !in 0.0..width.toDouble() || a !in 0.0..width.toDouble() ||
            y !in 0.0..height.toDouble() || b !in 0.0..height.toDouble()) return invalidate()
        invalidate(floor(min(x,a)-pad).toInt(),floor(min(y,b)-pad).toInt(),
            ceil(max(x,a)+pad).toInt(),ceil(max(y,b)+pad).toInt())
    }

    internal suspend fun centerGps(p: Geo, first: Boolean, accuracy: Double?,
        advance:Geo?=null, focusMeters:Double?=null, north:Boolean=false): Boolean {
        while (!released && touching && first) androidx.compose.runtime.withFrameNanos { }
        if (released || touching || !p.valid()) return false
        leadPoint=advance ?: p
        val orient=first && north && plane.angle != 0.0
        if (orient) stopCompass()
        var from = plane
        val base=originalZoom ?: if (first) max(14.0,from.zoom) else from.zoom
        val close=focusMeters!=null && focusMeters in 0.0..125.0
        val z=if (close) {
            originalZoom=base
            max(base, 16.0 + ((125.0-focusMeters!!)/60.0).coerceIn(0.0,1.75))
        } else {
            originalZoom=null
            base
        }
        val aim=from.copy(zoom=z).lead(p,advance,viewportWidth,viewportHeight)
        val changed=abs(from.zoom-z)>.01
        if (!orient && !changed && (distance(from.center,aim)<.05 ||
            (!first && !from.needsGpsPan(aim,accuracy,dp,marks.scene.profile.cameraFloor)))) return true
        gestures.cancelMotion()
        if (first && level<14 || abs(from.px(p)) > viewportWidth || abs(from.py(p)) > viewportHeight) {
            // Draw the real destination immediately, then ease the final
            // short distance. No intermediate requests across the country.
            from=from.landing(aim,z,viewportWidth,viewportHeight)
            applyPlane(from)
            if (!orient && distance(from.center,aim)<.05) return true
        }
        val start = androidx.compose.runtime.withFrameNanos { it }
        val duration=if (first) 310_000_000L else if (changed) 520_000_000L else 360_000_000L
        var lastZoom=from.zoom
        try {
            do {
                val elapsed = androidx.compose.runtime.withFrameNanos { it } - start
                if (released || touching || plane.zoom != lastZoom) return false
                // The heading can change independently while the camera glides.
                val t=(elapsed.toDouble()/duration).coerceIn(0.0,1.0)
                val ease=t*t*(3-2*t)
                lastZoom=from.zoom+(z-from.zoom)*ease
                val angle=if(orient) from.angle*(1-ease) else plane.angle
                followPlane(from.copy(angle=angle,zoom=lastZoom).towards(aim,t))
            } while (elapsed < duration)
        } finally { finishFollow() }
        return true
    }

    private var priorTourZoom:Double?=null
    private var lastTourZoom=0.0
    internal var playbackFollowing=false
        private set

    internal fun playhead(point: RouteSample?, trail: List<Geo>? = null, follow: Boolean = false,
                          frame: Long = 0, heading: Double? = null, advance: Geo? = null,zoomBias:Double=0.0) {
        if (released) return
        playbackFollowing=point!=null && follow
        leadPoint=advance?.takeIf { playbackFollowing }
        val previous = foreground.sample
        if(previous!=null && point!=null && previous.index!=point.index)
            outbound=point.index>previous.index
        corridorIndex=point?.index?.takeIf { playbackFollowing }
        if (!follow && previous == point && foreground.replay === trail && foreground.heading == heading) return
        val sameTrace=foreground.replay === trail
        foreground.heading = heading
        foreground.sample = point
        foreground.replay = trail
        if (point != null && follow && viewportWidth > 0 && viewportHeight > 0 && !touching) {
            if (followTime == Long.MIN_VALUE) followTime = frame
            if(priorTourZoom==null || plane.zoom!=lastTourZoom) priorTourZoom=plane.zoom
            lastTourZoom=((priorTourZoom ?: plane.zoom)+zoomBias).coerceIn(MIN_ZOOM,MAX_ZOOM)
            val camera=if(plane.zoom==lastTourZoom) plane else plane.copy(zoom=lastTourZoom)
            val aim = camera.tourTarget(point.at,advance,viewportWidth,viewportHeight)
            val origin = followOrigin
            val progress = (frame - followTime) / 350_000_000.0
            // Never fly across unrecorded segments, or through miles of tiles
            // when rejoining from a distant manual inspection.
            if (origin != null && progress < 1.0 && previous?.segment == point.segment &&
                abs(origin.px(point.at)) < viewportWidth && abs(origin.py(point.at)) < viewportHeight) {
                followPlane(origin.copy(zoom = camera.zoom, angle = plane.angle).towards(aim, progress))
            } else {
                followOrigin = null
                followPlane(camera.towards(aim, 1.0))
            }
        } else if(point!=null && previous!=null && sameTrace && previous.segment==point.segment &&
            (trail==null || previous.index.toInt()==point.index.toInt())) dirty(previous.at,point.at)
        else invalidate()
    }

    private fun chooseTileSize() = (195 * dp).roundToInt().coerceIn(256, 512)

    // Rotation exposes the same diagonal in every power mode. Reserve that
    // area at the first layout, without adding predictive jobs in power saver.
    // Embedded maps and tight heaps keep their normal, smaller initial buffer.
    private fun canPrepareTurn(): Boolean {
        if (!mapTools || clipped) return false
        val heap = Runtime.getRuntime()
        val spare = heap.maxMemory() - heap.totalMemory() + heap.freeMemory()
        return canReserveTurn(width, height, heap.maxMemory(), spare)
    }

    init {
        addOnLayoutChangeListener { _,_,_,_,_,_,_,_,_ ->
            if (wide || plane.angle != 0.0 || canPrepareTurn()) allowRotation()
            if (width > 0 && height > 0) waiting?.let {
                waiting = null
                fit(it)
            }
        }
        setBuiltInZoomControls(false)
        model.frameBufferModel.addObserver(onSwap)
        model.frameBufferModel.overdrawFactor = 1.15
        model.displayModel.setFixedTileSize(chooseTileSize())
        model.displayModel.backgroundColor = 0xffe8eadf.toInt()
        setZoomLevelMin(3)
        setZoomLevelMax(19)
        setMapScaleBar(null)
        contentDescription = "Peta. Ketuk untuk memilih pusat peta."
        isClickable = true
        try {
            val file = NationalMap(AssetSlice(ctx.assets, "indonesia.map")) { ctx.store.catalogLabels.covers(it) }
            file.tileRead = marks.lines::collect
            val cache = ViewportTileCache(backdrop)
            val tiles =
                object : TileRendererLayer(
                    cache,
                    file,
                    model.mapViewPosition,
                    AndroidGraphicFactory.INSTANCE,
                ) {
                    // MapWorkerPool already requests a redraw after executeJob.
                    // Avoid a second redraw from inside the cache write lock.
                    override fun onChange() = Unit
                    private var lastX = Double.NaN
                    private var lastY = Double.NaN
                    private var lastZoom = -1
                    private var forwardX = 0.0
                    private var forwardY = 0.0
                    private val turn=TurnCover()
                    private val corridor=Corridor()
                    private var lastAhead=0L

                    // Submit a narrow leading strip only after the visible viewport has won.
                    // The queue deduplicates work. Never chase missing tiles on a stationary view.
                    private fun lead(z:Int, origin:Point, w:Int, h:Int, size:Int, ready:Boolean) {
                        val stepX=origin.x-lastX
                        val stepY=origin.y-lastY
                        val moved=max(abs(stepX),abs(stepY))
                        if (lastZoom!=z || moved>size*2.0) {
                            forwardX=0.0
                            forwardY=0.0
                        } else if (moved>=1.0) {
                            forwardX=stepX
                            forwardY=stepY
                        }
                        lastX=origin.x; lastY=origin.y; lastZoom=z
                        // Remember motion until visible tiles finish. Submitting a
                        // speculative strip while jobs are missing could evict them.
                        if (!ready || released || !prefetch || sleeping) return
                        val queue = jobQueue ?: return
                        var added=false
                        var remaining=5
                        fun prepare(tile:Tile) {
                            if(remaining<=0) return
                            val job=createJob(tile)
                            if(!cache.containsKey(job)) { queue.add(job); added=true; remaining-- }
                        }
                        zoomHint?.let { if(abs(it.zoomLevel.toInt()-z)<=1) prepare(it); zoomHint=null }
                        val time=android.os.SystemClock.uptimeMillis()
                        val predicted=vector.prediction(time,size*(1 shl z).toDouble(),size)
                        val index=corridorIndex
                        if(index!=null && time-lastAhead>=200L) {
                            lastAhead=time
                            for(tile in corridor.ahead(marks.scene.reference,index,!outbound,z,size,origin,w,h)) prepare(tile)
                        }
                        if (forwardX==0.0 && forwardY==0.0) {
                            if(marks.scene.mapTools || index!=null) {
                                val tiles=turn.around(z,origin,w,h,size)
                                if(tiles.isNotEmpty()) {
                                    backdrop.reserve(tiles)
                                    for (tile in tiles) prepare(tile)
                                }
                            }
                            if (added) queue.notifyWorkers()
                            return
                        }
                        var dx=forwardX
                        var dy=forwardY
                        forwardX=0.0
                        forwardY=0.0
                        leadPoint?.let { at ->
                            val x=tileX(at.lon,z)*size-origin.x-w*.5
                            val y=tileY(at.lat,z)*size-origin.y-h*.5
                            if (x*dx+y*dy>0 && abs(x)<w && abs(y)<h && max(abs(x),abs(y))>size*.15) {
                                dx=x*.25
                                dy=y*.25
                            }
                        }
                        if(predicted!=null && predicted.first*dx+predicted.second*dy>0) {
                            dx=predicted.first
                            dy=predicted.second
                        }
                        val across = abs(dx)>=abs(dy)
                        val bound = 1 shl z
                        for (i in intArrayOf(0,-1,1)) {
                            val x=if (across) floor((origin.x+if(dx>0) w-1.0 else 0.0)/size).toInt()+dx.sign.toInt()
                                else floor((origin.x+w*.5+dx*2)/size).toInt()+i
                            val y=if (!across) floor((origin.y+if(dy>0) h-1.0 else 0.0)/size).toInt()+dy.sign.toInt()
                                else floor((origin.y+h*.5+dy*2)/size).toInt()+i
                            if (x !in 0 until bound || y !in 0 until bound) continue
                            prepare(Tile(x,y,z.toByte(),size))
                            if(i==0 && max(abs(dx),abs(dy))>size) {
                                val a=if(across) x+dx.sign.toInt() else x
                                val b=if(across) y else y+dy.sign.toInt()
                                if(a in 0 until bound && b in 0 until bound) prepare(Tile(a,b,z.toByte(),size))
                            }
                        }
                        if (added) queue.notifyWorkers()
                    }

                    override fun draw(
                        box: BoundingBox,
                        zoom: Byte,
                        canvas: org.mapsforge.core.graphics.Canvas,
                        origin: Point,
                        rotation: Rotation,
                    ) {
                        val out = AndroidGraphicFactory.getCanvas(canvas)
                        timings?.begin(zoom.toInt(),origin.x,origin.y,out.width,out.height)
                        marks.nativeReady = zoom.toInt() <= 6
                        // The country overview covers this entire layer at low zoom.
                        if (zoom <= 6) return
                        val night = marks.scene.dark
                        if (night) out.saveLayer(null,nightPaint)
                        try {
                            val heap = Runtime.getRuntime()
                            backdrop.tune(heap.maxMemory() - heap.totalMemory() + heap.freeMemory())
                            // Protect the wide level from the first partial
                            // frame, before a rapid gesture queues a closer one.
                            backdrop.rememberArea(zoom.toInt(),origin,out.width,out.height,model.displayModel.tileSize)
                            cache.beginFrame(zoom)
                            super.draw(box, zoom, canvas, origin, rotation)
                            marks.nativeReady = !cache.missing
                            if (cache.missing) {
                                timings?.missing()
                                if (zoom >= 10) marks.prepareRelief(zoom.toInt(),origin,out.width,out.height)
                            }
                            val ready = !cache.missing && heap.maxMemory()-heap.totalMemory()+heap.freeMemory() > (64L shl 20)
                            cache.fillGaps(canvas,origin,if(cache.missing && zoom.toInt() in 7..9) marks.overview else null,dp)
                            if(cache.continuing) marks.nativeReady=false
                            if(cache.continuing && !sleeping && !released) {
                                removeCallbacks(reveal)
                                postDelayed(reveal,48L)
                            }
                            lead(zoom.toInt(),origin,out.width,out.height,model.displayModel.tileSize,ready)
                        } finally { if (night) out.restore() }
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
            removeCallbacks(reveal)
            gestures.release()
            model.frameBufferModel.removeObserver(onSwap)
            destroyAll()
        }
    }

    fun setScene(scene: Scene) {
        if (scene.profile.nightMap && !scene.dark) return setScene(scene.copy(dark=true))
        if (released || marks.scene == scene) return
        if (scene.frozen && !marks.scene.frozen) {
            touching = false
            gestures.release()
            stopCompass()
            applyPlane(plane.copy(angle = 0.0))
            parent?.requestDisallowInterceptTouchEvent(false)
        }
        val redraw = !marks.scene.sameLayers(scene)
        marks.scene = scene
        if (redraw) marks.requestRedraw()
        invalidate()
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
    @Volatile var nativeReady = false
    @Volatile var renderedHighlight = false
    @Volatile var screenVectors=true
    @Volatile var returnedVectors=false
    @Volatile var renderedDark = false
    @Volatile var finishedSize: Dimension? = null
        private set
    val lines = TrailLines(dp)
    @Volatile var projection: ProjectedTrack? = null
        private set
    private val labels = MapLabels()
    @Volatile var legend = MapLegend()
        private set
    private val brush =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    private val places by lazy { view.context.store.places.all }
    private fun peaksFor(data: Scene) = if (data.profile.showPeaks)
        data.peaks.ifEmpty { view.context.store.peaks.value } else emptyList()
    private val country = lazy { Overview(view.context.assets) }
    val overview by country
    fun readyOverview() = if (country.isInitialized()) country.value else null
    private val photos by lazy { view.context.store.earth?.let { EarthMap(it) } }
    private val reliefSource = lazy { view.context.store.terrain?.let { Relief(it, dp) } }
    private val relief by reliefSource
    fun readyRelief()=if(reliefSource.isInitialized()) reliefSource.value else null

    fun prepareRelief(z: Int, origin: Point, width: Int, height: Int) {
        val profile = scene.profile
        if (profile.showRelief || profile.showContours)
            relief?.prepare(z,displayModel.tileSize,origin,width,height)
    }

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
        val marks = ArrayList<MapStamp>()
        if (rotation.degrees == 0f)
            labels.reserveControls(s, out.width, out.height, view.viewportWidth, view.viewportHeight, view.clipped, dp)
        val reduceCatalog = s.reference.size > 1 && z < 15 && (s.previewTools || s.mapTools || view.clipped || s.paper)
        fun pin(p: Geo, symbol: MapSymbol, title: String?, factor: Float, catalog: Boolean = false) {
            val px = ux(x(p),y(p))
            val py = uy(x(p),y(p))
            if (catalog && reduceCatalog) {
                val half = dp * if (z < 14) 10f else 8f
                if (!labels.contour(px-half,py-half,half*2,half*2)) return
            } else labels.marker(px, py, 8f * dp * factor)
            marks += MapStamp(p, px, py, symbol, title, if (catalog && reduceCatalog) factor*.88f else factor)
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
            val altitude = p.referenceHeight ?: p.at.ele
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
        val guides = ArrayList<GuideStamp>()
        brush.typeface = Typeface.DEFAULT_BOLD
        if (s.guides && ref != null && z >= 9) {
            brush.textSize = 10.5f * dp
            ref.guides(scale, origin.x, origin.y, out.width, out.height, guideStep(z)) { g ->
                val title = if (g.distance == 0L) "" else trailDistance(g.distance.toDouble())
                val w = if (title.isEmpty()) 15*dp else brush.measureText(title) + 11*dp
                if (labels.contour(ux(g.x,g.y) - w*.5f, uy(g.x,g.y)-9*dp, w, 18*dp))
                    guides.add(GuideStamp((origin.x+g.x)/scale, (origin.y+g.y)/scale, g.ux, g.uy, title, w))
            }
        }
        // Reserve space against the contours here. The UI draws the same
        // names and guide symbols using the latest (possibly newer) pose.
        brush.textSize = 11.5f * dp
        for (mark in marks) {
            mark.measure(brush, dp)
            mark.place(labels, mark.x, mark.y, dp)
        }
        val contours=ArrayList<ContourStamp>()
        val earth=if(s.satellite) photos else null
        val fraction=(view.plane.zoom-z).coerceIn(0.0,1.0)
        if (z <= 6) overview.draw(out, origin, scale, dp, z, s.dark, earth, fraction=fraction)
        else earth?.draw(out,origin,scale,z,s.dark,fraction)
        if (z >= 10 && (s.profile.showContours || s.profile.showRelief))
            relief?.draw(out, z, tile, origin, s.profile.showRelief, s.profile.showContours, labels, s.dark || s.satellite, contours)
        if (s.dark && z > 6) out.drawColor(0x30042523)
        val vectors=s.screenWays && screenVectors
        if (s.profile.highlightPaths && !vectors) {
            val weight=if (s.screenWays) lineWeight(view.plane.metersPerPixel(view.centerPoint)*dp,
                z+fraction,dp) else 1f
            lines.draw(out,z,tile,origin,s.dark || s.satellite,fraction,s.profile.field.graphics.crisp,
                multiplier=weight)
        }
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
        if (s.visits.isNotEmpty()) {
            brush.style=Paint.Style.FILL
            for (cell in s.visits) {
                if (!visible(cell.at)) continue
                brush.color=when (cell.count) {
                    1 -> 0x9e006bbd.toInt()
                    2 -> 0xc2d66a00.toInt()
                    else -> 0xd4ba1764.toInt()
                }
                out.drawCircle(x(cell.at),y(cell.at),dp*(3f+cell.count.coerceAtMost(5)),brush)
            }
        }
        for (r in s.other) route(r, 0x955e51a6.toInt(), 2f)
        val paired = s.secondary.isNotEmpty() && s.path.isNotEmpty() && s.reference.isEmpty()
        route(s.secondary, 0xff7434a5.toInt(), if (paired) 6.2f else 3f)
        if (ref != null) {
            if (!s.foregroundTrail) reference(ref)
        } else route(s.reference, 0xffed671c.toInt(), 4.4f, true)
        if (s.ruler && s.reference.isNotEmpty()) {
            // Render the guide during the existing Mapsforge pass, without
            // pushing camera coordinates back into Scene on every pan.
            route(listOf(s.reference.last(), view.centerPoint), 0xff1b6274.toInt(), 2.5f, true)
        }
        route(s.path, 0xff00875e.toInt(), if (paired) 2.7f else 3.7f)
        if (s.highlight.isNotEmpty()) route(s.highlight, 0xff006694.toInt(), 5.3f)
        if (s.ruler) for (p in s.reference) dot(p, 0xffbb4e14.toInt(), 4.5f)
        legend = MapLegend(marks, guides, if (guides.isEmpty()) emptyList() else pts,contours)
        // A pending draw can finish after the frame buffer has been
        // resized. The published pose alone cannot identify that bitmap.
        val finished=finishedSize
        if (finished==null || finished.width!=out.width || finished.height!=out.height)
            finishedSize=Dimension(out.width,out.height)
        returnedVectors=vectors
        renderedHighlight = s.profile.highlightPaths
        renderedDark = s.dark
    }
}
