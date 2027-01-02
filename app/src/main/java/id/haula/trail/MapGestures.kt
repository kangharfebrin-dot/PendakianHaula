package id.haula.trail

import android.animation.ValueAnimator
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import kotlin.math.*

/** One recogniser owns the whole contact sequence, including transitions 1→2→1.
 * The Android detector handles timeouts. We own the geometry and the inertial tail. */
internal class MapGestures(private val view: HaulaMap) : GestureDetector.SimpleOnGestureListener() {
    private val detector = GestureDetector(view.context, this)
    private val slop = ViewConfiguration.get(view.context).scaledTouchSlop.toDouble()
    private val density = view.resources.displayMetrics.density
    private var animation: ValueAnimator? = null
    private var many = false
    private var moved = false
    private var held = false
    private var quick = false
    private var twisting = false
    private var twoTap = false
    var onConfirmed: (Geo) -> Unit = {}
    private var x = 0.0
    private var y = 0.0
    private var span = 0.0
    private var bearing = 0.0
    private var firstX = 0.0
    private var firstY = 0.0
    private var tapX = 0.0
    private var tapY = 0.0

    fun cancelMotion() {
        animation?.cancel()
        animation = null
    }

    fun release() {
        cancelMotion()
        cancelDetector()
    }

    private fun cancelDetector() {
        val e = MotionEvent.obtain(0, 0, MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
        detector.onTouchEvent(e)
        e.recycle()
    }

    private fun animate(ms: Long, tap:Boolean=false, draw: (Double) -> Unit) {
        cancelMotion()
        animation = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = ms
            interpolator = if(tap) android.view.animation.LinearInterpolator() else DecelerateInterpolator(1.55f)
            addUpdateListener { draw((it.animatedValue as Float).toDouble()) }
            start()
        }
    }

    fun zoomBy(delta: Int, fx: Double = 0.0, fy: Double = 0.0) {
        if (!view.playbackFollowing) view.onMove()
        val start = view.plane
        val to = (start.zoom + delta).coerceIn(MIN_ZOOM, MAX_ZOOM)
        if (start.zoom == to) return
        view.prepareZoom(start.at(fx,fy),to.toInt())
        animate((235+45*abs(start.zoom-to)).toLong().coerceAtMost(430L),tap=true) { t ->
            val zoom = start.zoom + (to - start.zoom) * easeTap(t)
            view.applyPlane(start.transform(fx, fy, fx, fy, zoom, view.plane.angle))
        }
    }

    fun north() {
        val start = view.plane.angle
        if (start == 0.0) return
        animate(235) { t -> view.applyPlane(view.plane.copy(angle = start * (1 - t))) }
    }

    private fun moving() {
        twoTap = false
        if (!moved) {
            moved = true
            view.onMove()
        }
    }

    override fun onDown(e: MotionEvent) = true
    override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
        if (!many && !held && !moved) {
            onConfirmed(view.coordinate(e.x.toDouble(), e.y.toDouble()))
        }
        return true
    }

    override fun onLongPress(e: MotionEvent) {
        if (held || quick || moved || many) return
        held = true
        val at=view.coordinate(e.x.toDouble(), e.y.toDouble())
        if (view.mapTools) view.lensAt=at else view.onHold(at)
    }

    override fun onDoubleTapEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> quick = true
            MotionEvent.ACTION_UP -> if (!moved && !many)
                zoomBy(1, firstX - view.width * .5, firstY - view.height * .5)
        }
        return true
    }

    override fun onFling(a: MotionEvent?, b: MotionEvent, vx: Float, vy: Float): Boolean {
        if (many || held || quick || !moved || hypot(vx, vy) < density * 210) return false
        val speed = hypot(vx, vy) / density
        val (ms,travel)=coast(speed.toDouble())
        var last = 0.0
        animate(ms) { t ->
            view.applyPlane(view.plane.pan(vx * travel * (t - last), vy * travel * (t - last)))
            last = t
        }
        return true
    }

    private fun pair(e: MotionEvent, reset: Boolean) {
        // Use pointer IDs for a stable orientation when Android reorders indices.
        val i = if (e.getPointerId(0) < e.getPointerId(1)) 0 else 1
        val dx = (e.getX(1-i) - e.getX(i)).toDouble()
        val dy = (e.getY(1-i) - e.getY(i)).toDouble()
        val nx = e.getX(i) + dx * .5
        val ny = e.getY(i) + dy * .5
        val length = hypot(dx, dy)
        val angle = atan2(dy, dx) / RAD
        if (reset || min(length, span) < max(5.0, slop * .7)) {
            x = nx
            y = ny
            bearing = angle
            span = length
            tapX = x
            tapY = y
            twisting = false
            return
        }
        val turn = signedAngle(angle - bearing)
        val pinch = abs(length - span)
        if (!twisting && abs(turn) >= 3.0) {
            twisting = true
            view.manualTurn()
        }
        if (twoTap && !twisting && pinch < slop && hypot(nx - x, ny - y) < slop) return
        if (view.playbackFollowing && hypot(nx-tapX,ny-tapY)<slop*3) {
            twoTap=false
        } else moving()
        val current = view.plane
        val halfW = view.width * .5
        val halfH = view.height * .5
        val target=current.zoom+log2(length/span)
        if(floor(target)!=floor(current.zoom)) view.prepareZoom(current.at(x-halfW,y-halfH),floor(target).toInt())
        view.applyPlane(current.transform(
            if(view.playbackFollowing && !moved) 0.0 else x-halfW,
            if(view.playbackFollowing && !moved) 0.0 else y-halfH,
            if(view.playbackFollowing && !moved) 0.0 else nx-halfW,
            if(view.playbackFollowing && !moved) 0.0 else ny-halfH,
            target,
            current.angle + if (twisting) turn else 0.0,
        ), touch = true)
        x = nx
        y = ny
        if (twisting) bearing = angle
        span = length
    }

    private fun single(e: MotionEvent) {
        val nx = e.x.toDouble()
        val ny = e.y.toDouble()
        if (!moved && hypot(nx - x, ny - y) < slop) return
        moving()
        val plane = view.plane
        if (quick) {
            val px = firstX - view.width * .5
            val py = firstY - view.height * .5
            view.applyPlane(plane.transform(px, py, px, py, plane.zoom + (ny - y) / (150 * density)), touch = true)
        } else view.applyPlane(plane.pan(nx - x, ny - y), touch = true)
        x = nx
        y = ny
    }

    fun handle(e: MotionEvent): Boolean {
        if (view.lensAt!=null) {
            when(e.actionMasked) {
                MotionEvent.ACTION_MOVE -> view.lensAt=view.coordinate(e.x.toDouble(),e.y.toDouble())
                MotionEvent.ACTION_UP -> {
                    val at=view.lensAt
                    view.lensAt=null
                    if(at!=null) view.onHold(at)
                }
                MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_DOWN -> view.lensAt=null
            }
        }
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                cancelMotion()
                many = false
                quick = false
                held = false
                moved = false
                twoTap = false
                x = e.x.toDouble()
                y = e.y.toDouble()
                firstX = x
                firstY = y
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (!many) cancelDetector()
                quick = false
                twoTap = !many && !moved && !held && e.pointerCount == 2
                many = true
                if (e.pointerCount == 2) pair(e, true)
            }
            MotionEvent.ACTION_MOVE -> if (!held) {
                when (e.pointerCount) {
                    1 -> single(e)
                    2 -> pair(e, false)
                }
            }
            MotionEvent.ACTION_POINTER_UP -> {
                if (e.pointerCount == 2) {
                    val i = 1 - e.actionIndex
                    x = e.getX(i).toDouble()
                    y = e.getY(i).toDouble()
                } else if (e.pointerCount == 3) span = 0.0
            }
            MotionEvent.ACTION_UP -> if (twoTap && e.eventTime - e.downTime <= 300)
                zoomBy(-1, tapX - view.width * .5, tapY - view.height * .5)
            MotionEvent.ACTION_CANCEL -> twoTap = false
        }
        if (!many) detector.onTouchEvent(e)
        return true
    }
}
