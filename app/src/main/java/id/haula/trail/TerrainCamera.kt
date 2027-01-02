package id.haula.trail

import kotlin.math.*

/** Logical pose is resolution-independent. Shifts are fractions of the shorter side. */
internal data class TerrainPose(
    val angle: Float = -26f,
    val tilt: Float = 39f,
    val zoom: Float = 1f,
    val x: Float = 0f,
    val y: Float = 0f,
) {
    fun orbit(dx: Float, dy: Float) = copy(
        angle = signedAngle(angle + dx * 180.0).toFloat(),
        tilt = (tilt - 100 * dy).coerceIn(12f, 86f),
    )

    /** Transform about the focal point, allowing a simultaneous pan, twist and pinch.
     * The rotation pivot is on the reference plane of the relief. */
    fun move(fx: Float, fy: Float, dx: Float, dy: Float, factor: Float, turn: Float): TerrainPose {
        if (!factor.isFinite() || factor <= 0 || !turn.isFinite() ||
            !fx.isFinite() || !fy.isFinite() || !dx.isFinite() || !dy.isFinite()) return this
        val z = (zoom * factor).coerceIn(.6f, 8f)
        val foreshorten = sin(tilt.coerceIn(12f,86f) * RAD).toFloat()
        val u = (x-fx) * z/zoom
        val v = (y-fy) * z/zoom / foreshorten
        val c = cos(turn * RAD).toFloat()
        val s = sin(turn * RAD).toFloat()
        val limit = .48f * z
        return copy(
            angle = signedAngle((angle + turn).toDouble()).toFloat(), zoom = z,
            x = (fx + dx + u*c - v*s).coerceIn(-limit,limit),
            y = (fy + dy + (u*s + v*c)*foreshorten).coerceIn(-limit,limit),
        )
    }

    fun zoomBy(factor: Float) = move(0f,0f,0f,0f,factor,0f)
}

/** The hand-off starts from the last image the user saw, including pan.
 * Never interpolate across distinct GPX legs or a distant block change. */
internal data class TerrainReturn(val start:TerrainPose, val origin:Geo, val segment:Int,
                                  val progress:Float=0f) {
    private val t=progress.coerceIn(0f,1f).let { it*it*(3-2*it) }
    fun view(target:TerrainPose):TerrainPose = target.copy(
        angle=signedAngle(start.angle+signedAngle(target.angle.toDouble()-start.angle)*t).toFloat(),
        tilt=start.tilt+(target.tilt-start.tilt)*t, zoom=start.zoom+(target.zoom-start.zoom)*t,
        x=start.x+(target.x-start.x)*t,y=start.y+(target.y-start.y)*t)
    fun pivot(pos:RouteSample):Geo {
        val p=pos.at
        if (pos.segment!=segment || distance(p,origin)>FLY_RADIUS*.45 || t>=1) return p
        return Geo(origin.lat+(p.lat-origin.lat)*t,signedAngle(origin.lon+signedAngle(p.lon-origin.lon)*t))
    }
}

internal data class TerrainRaster(val width: Int, val height: Int, val preview: Boolean = false) {
    companion object {
        // Bound both the long side and the number of pixels on tall phones and tablets.
        fun fit(width: Int, height: Int, preview: Boolean, zoom: Float, extraDetail: Boolean = false, motionEdge: Int = 528,ultra:Boolean=false): TerrainRaster {
            val w = width.coerceAtLeast(1)
            val h = height.coerceAtLeast(1)
            // Spend the extra pixels only when looking close up on a dense
            // display. The interactive budget depends on the rolling render cost.
            val close = !preview && extraDetail && zoom >= 2.5f && max(w,h) >= 1440
            val target = if (preview) motionEdge.toDouble().coerceIn(400.0,1440.0) else
                max(1160.0, max(w,h) * (1.15 + min(zoom,4f) * .1)).coerceAtMost(if(close && ultra) 3072.0 else if (close) 2560.0 else 2048.0)
            val maxPixels = if (preview) min(if(motionEdge>960) 1_180_000.0 else 650_000.0,target*target*.878)
                else if(close && ultra) 4_450_000.0 else if (close) 3_300_000.0 else 2_560_000.0
            val scale = min(target / max(w,h), sqrt(maxPixels / (w.toDouble()*h)))
            return TerrainRaster(max(1,(w*scale).toInt()),max(1,(h*scale).toInt()),preview)
        }
    }
}

/** Adjust only presentation. Never thin a GPX, alter the DEM or lower the
 * recording rate. Hysteresis prevents one GC pause changing every frame. */
internal class RenderBudget(private val targetMs:Long=33L) {
    var level = 0
        private set
    private var boosted=false
    val boost get()=boosted && level==0
    private var streak=0
    private var slow = 0
    private var fast = 0

    fun observe(nanos: Long) {
        if (nanos <= 0L) return
        val period=when { targetMs<=16 -> 16_666_667L; targetMs<=33 -> 33_333_333L; else -> 50_000_000L }
        slow = if (nanos > period*1.08) slow+1 else 0
        fast = if (nanos < period*.74) fast+1 else 0
        if (slow >= 3 || fast >= 12) {
            boosted = fast>=12 && level==0
            streak=if(boosted) min(3,streak+1) else 0
            level = (level + if (slow >= 3) 1 else -1).coerceIn(0,2)
            slow = 0
            fast = 0
        }
    }

    fun choose(w: Int,h: Int,preview: Boolean,zoom: Float,heapMb: Long,freeMb: Long,
               lowRam: Boolean,saving: Boolean,quality:Int=0): TerrainRaster {
        val lean = lowRam || heapMb < 192 || freeMb < 48
        val cap=when {
            lean -> 480
            saving || quality==1 -> if(!saving && boosted) 600 else 540
            quality==4 && streak>=2 && freeMb>=150 && heapMb>=320 -> 1440
            quality==4 && boosted && freeMb>=100 -> 1080
            quality==4 -> 960
            quality==3 && boosted && freeMb>=100 -> 1080
            quality==2 && boosted && freeMb>=80 -> 900
            quality==3 || quality==0 && boosted && freeMb>=96 -> 900
            else -> 720
        }
        val edge=when(level) { 2->min(492,cap); 1->min(600,cap); else->cap }
        val normal = TerrainRaster.fit(w,h,preview,zoom,!lowRam && heapMb>=256 && freeMb>=72,edge,
            quality==4 && !saving && !lowRam && freeMb>=160 && heapMb>=320)
        val scale = when {
            preview -> 1.0
            lean -> min(1.0, sqrt((if (freeMb < 24) 520_000.0 else 1_240_000.0) /
                (normal.width.toDouble()*normal.height)))
            else -> 1.0
        }
        if (scale == 1.0) return normal
        return TerrainRaster(max(1,(normal.width*scale).roundToInt()),
            max(1,(normal.height*scale).roundToInt()),preview)
    }
}

internal fun contourInterval(radius: Double, zoom: Float, detailed: Boolean): Int {
    val visible = radius / zoom
    return when {
        visible >= 14_000 -> 200
        visible >= 5_000 || !detailed && visible >= 2_000 -> 100
        visible >= 2_000 || !detailed -> 50
        visible >= 800 -> 25
        else -> 10
    }
}
