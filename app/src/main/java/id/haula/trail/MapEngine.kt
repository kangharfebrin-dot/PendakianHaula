package id.haula.trail

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import kotlin.math.*
import org.mapsforge.core.model.*
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.android.view.MapView
import org.mapsforge.map.layer.Layer
import org.mapsforge.map.layer.cache.InMemoryTileCache
import org.mapsforge.map.layer.queue.Job
import org.mapsforge.map.layer.renderer.TileRendererLayer
import org.mapsforge.map.reader.MapFile
import org.mapsforge.map.rendertheme.internal.MapsforgeThemes
import org.mapsforge.map.view.InputListener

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
    private val nightPaint = Paint().apply {
        colorFilter = android.graphics.ColorMatrixColorFilter(floatArrayOf(
            -.65f,0f,0f,0f,177f, 0f,-.62f,0f,0f,189f,
            0f,0f,-.58f,0f,174f, 0f,0f,0f,1f,0f
        ))
    }

    // Only allocate a diagonal buffer for the map following the compass.
    private fun resizeForHeading() {
        if (width <= 0 || height <= 0 || released) return
        val side = ceil(hypot(width.toDouble(),height.toDouble()) * 1.02).toInt()
        val size = if (headingMode) Dimension(side,side)
            else Dimension((width*1.15).toInt(),(height*1.15).toInt())
        if (frameBuffer.dimension != size) {
            frameBuffer.setDimension(size)
            layerManager.redrawLayers()
        }
    }

    fun setHeading(degrees: Float?) {
        if (released) return
        if (headingMode != (degrees != null)) {
            headingMode = degrees != null
            resizeForHeading()
        }
        val angle = degrees?.let { -it } ?: 0f
        if (angle != mapRotation.degrees) rotate(Rotation(angle,width*.5f,height*.5f))
    }

    private fun chooseTileSize() = (195 * dp).roundToInt().coerceIn(256, 512)

    init {
        addOnLayoutChangeListener { _,_,_,_,_,_,_,_,_ -> if (headingMode) resizeForHeading() }
        setBuiltInZoomControls(false)
        model.frameBufferModel.overdrawFactor = 1.15
        model.displayModel.setFixedTileSize(chooseTileSize())
        model.displayModel.backgroundColor = 0xffe8eadf.toInt()
        setZoomLevelMin(3)
        setZoomLevelMax(19)
        (mapScaleBar as? org.mapsforge.map.scalebar.DefaultMapScaleBar)?.setScaleBarMode(
            org.mapsforge.map.scalebar.DefaultMapScaleBar.ScaleBarMode.SINGLE
        )
        mapScaleBar?.setMarginVertical((32 * dp).toInt())
        mapScaleBar?.setMarginHorizontal((12 * dp).toInt())
        isClickable = true
        addInputListener(
            object : InputListener {
                override fun onMoveEvent() {
                    onMove()
                }

                override fun onZoomEvent() {}
            }
        )
        try {
            val file = MapFile(AssetSlice(ctx.assets, "indonesia.map"), 1L, "id")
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
            destroyAll()
        }
    }

    fun setScene(scene: Scene) {
        if (scene.profile.nightMap && !scene.dark) return setScene(scene.copy(dark=true))
        if (released || marks.scene == scene) return
        marks.scene = scene
        marks.requestRedraw()
    }

    val centerPoint
        get() = model.mapViewPosition.center.geo()

    val level
        get() = model.mapViewPosition.zoomLevel.toInt()

    fun move(p: Geo, z: Int = level) {
        if (!released && p.valid() &&
            (level != z || centerPoint.lat != p.lat || centerPoint.lon != p.lon))
            model.mapViewPosition.setMapPosition(
                MapPosition(p.ll(), z.coerceIn(3, 19).toByte()),
                false,
            )
    }

    fun zoomBy(delta: Int) {
        if (!released) setZoomLevel((level + delta).coerceIn(3, 19).toByte())
    }

    fun fit(points: List<Geo>) {
        if (points.isEmpty()) return
        if (width <= 0 || height <= 0) {
            post { if (!released && width > 0 && height > 0) fit(points) }
            return
        }
        val n = points.maxOf { it.lat }
        val s = points.minOf { it.lat }
        val e = points.maxOf { it.lon }
        val w = points.minOf { it.lon }
        val size = model.displayModel.tileSize
        val dx = abs(tileX(e, 0) - tileX(w, 0)) * size
        val dy = abs(tileY(n, 0) - tileY(s, 0)) * size
        val z =
            floor(log2(min(width * .75 / max(dx, .001), height * .62 / max(dy, .001))))
                .toInt()
                .coerceIn(3, 16)
        move(Geo((n + s) / 2, (w + e) / 2), if (points.size == 1) 14 else z)
    }
}

private class MarkLayer(val view: HaulaMap, val dp: Float) : Layer() {
    @Volatile var scene = Scene()
    private val brush =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    private val places by lazy { view.context.store.places.all }
    private val overview by lazy { Overview(view.context.assets) }
    private val relief by lazy { view.context.store.terrain?.let { Relief(it, dp) } }

    override fun onLongPress(tapLatLong: LatLong, layerXY: Point?, tapXY: Point): Boolean {
        view.onHold(tapLatLong.geo())
        return true
    }

    override fun onTap(tapLatLong: LatLong, layerXY: Point?, tapXY: Point): Boolean {
        val at = tapLatLong.geo()
        val limit =
            cos(at.lat * RAD) * 2 * PI * EARTH /
                (displayModel.tileSize * (1 shl view.level).toDouble()) * dp * 22
        val pin =
            scene.pins.minByOrNull { distance(it.at, at) }?.takeIf { distance(it.at, at) < limit }
        val place = if (pin == null && view.level >= 12 && scene.profile.showPlaces)
            view.context.store.places.nearby(at, limit).firstOrNull()?.first
        else null
        val peak =
            if (pin == null && place == null && view.level >= 10)
                scene.peaks
                    .asSequence().filter { abs(it.at.lat - at.lat) < limit / 110000 }
                    .minByOrNull { distance(it.at, at) }
                    ?.takeIf { distance(it.at, at) < limit }
            else null
        view.onSelect(at, pin ?: place, peak)
        return true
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
        if (z <= 6) overview.draw(out, origin, scale, dp, z, s.dark)
        if (z >= 10 && (s.profile.showContours || s.profile.showRelief))
            relief?.draw(out, z, tile, origin, s.profile.showRelief, s.profile.showContours)
        if (s.dark && z > 6) out.drawColor(0x30042523)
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
            brush.style = Paint.Style.STROKE
            brush.color = 0xddffffff.toInt()
            brush.strokeWidth = dp * (thickness + 1.65f)
            out.drawPath(line, brush)
            brush.color = color
            brush.strokeWidth = dp * thickness
            if (dash) brush.pathEffect = DashPathEffect(floatArrayOf(dp * 8, dp * 4), 0f)
            out.drawPath(line, brush)
            brush.pathEffect = null
        }
        fun slopes(points: List<Geo>) {
            val paths = Array(4) { Path() }
            for(i in 1 until points.size) {
                val p = points[i]
                if (p.start || p.ele == null) continue
                val prev = points[i-1]
                if (prev.ele == null) continue
                val ax = x(prev); val ay = y(prev); val bx = x(p); val by = y(p)
                if (max(ax,bx)<0 || max(ay,by)<0 || min(ax,bx)>out.width || min(ay,by)>out.height) continue
                val length = distance(prev,p)
                if (length < 1) continue
                val grade = (p.ele-prev.ele)/length
                val n = when { grade < -.05 -> 0; grade < .05 -> 1; grade < .15 -> 2; else -> 3 }
                paths[n].moveTo(ax,ay)
                paths[n].lineTo(bx,by)
            }
            val palette = intArrayOf(0xff216bd0.toInt(),0xff168265.toInt(),0xffe49a10.toInt(),0xffdb4330.toInt())
            brush.style = Paint.Style.STROKE
            brush.strokeWidth = dp*4.4f
            paths.forEachIndexed { index, path -> brush.color = palette[index]; out.drawPath(path,brush) }
        }
        fun dot(p: Geo, color: Int, r: Float) {
            if (!visible(p)) return
            brush.style = Paint.Style.FILL
            brush.color = -1
            out.drawCircle(x(p), y(p), dp * (r + 2), brush)
            brush.color = color
            out.drawCircle(x(p), y(p), dp * r, brush)
        }
        val labels = HashSet<Long>()
        fun label(p: Geo, name: String, color: Int, force: Boolean = false) {
            val left = x(p) + dp * 8
            val base = y(p) - dp * 5
            val id = (left / (dp * 76)).toLong() * 50000 + (base / (dp * 32)).toLong()
            if (!labels.add(id) && !force) return
            brush.typeface = Typeface.DEFAULT_BOLD
            brush.textSize = 11 * dp
            brush.style = Paint.Style.STROKE
            brush.strokeWidth = 3 * dp
            brush.color = 0xf9fffef0.toInt()
            out.drawText(name.take(36), left, base, brush)
            brush.style = Paint.Style.FILL
            brush.color = color
            out.drawText(name.take(36), left, base, brush)
        }
        for (r in s.other) route(r, 0x955e51a6.toInt(), 2f)
        route(s.secondary, 0xff7434a5.toInt(), 3f)
        route(s.reference, 0xffed671c.toInt(), 4.4f, true)
        if (s.profile.gradient) slopes(s.reference)
        route(s.path, 0xff00875e.toInt(), 3.7f)
        val journey = s.reference.ifEmpty { s.path }
        journey.firstOrNull()?.let { dot(it, 0xff213e35.toInt(), 5f) }
        journey.lastOrNull()?.let { dot(it, 0xffe15a1e.toInt(), 5f) }
        if (z >= 12 && s.profile.showPlaces) {
            for (p in places) {
                if (!visible(p.at)) continue
                val color = when (p.type) {
                    "Sumber air" -> 0xff116896
                    "Kemah", "Shelter" -> 0xff5a3678
                    else -> 0xff925026
                }.toInt()
                dot(p.at, color, 4f)
                if (z >= 13) label(p.at, p.name, color)
            }
        }
        s.pins.forEach { p ->
            if (visible(p.at)) {
                val c =
                    when (p.type) {
                        "Bahaya" -> 0xffbc3122
                        "Sumber air" -> 0xff006bb7
                        "Pos" -> 0xff9e561b
                        else -> 0xff174e43
                    }.toInt()
                dot(p.at, c, 5.5f)
                if (z >= 11) label(p.at, p.name, c)
            }
        }
        if (z >= 10)
            s.peaks.forEach { p ->
                if (visible(p.at)) {
                    val a = x(p.at)
                    val b = y(p.at)
                    val peak =
                        Path().apply {
                            moveTo(a, b - 6 * dp)
                            lineTo(a + 6 * dp, b + 5 * dp)
                            lineTo(a - 6 * dp, b + 5 * dp)
                            close()
                        }
                    brush.style = Paint.Style.FILL_AND_STROKE
                    brush.strokeWidth = 2.3f * dp
                    brush.color = -1
                    out.drawPath(peak, brush)
                    brush.style = Paint.Style.FILL
                    brush.color = 0xff5b4228.toInt()
                    out.drawPath(peak, brush)
                    if (z >= 12) label(p.at, p.name, brush.color)
                }
            }
        s.target?.let { dot(it, 0xffad3657.toInt(), 7f) }
        s.position?.let { p ->
            if (s.accuracy != null) {
                val radius = (s.accuracy * scale / (cos(p.lat * RAD) * 2 * PI * EARTH)).toFloat()
                brush.style = Paint.Style.FILL
                brush.color = 0x302672dc
                out.drawCircle(x(p), y(p), radius.coerceIn(0f, 6000f), brush)
            }
            dot(p, if (s.off) 0xffcf292c.toInt() else 0xff166be2.toInt(), 8f)
        }
    }
}
