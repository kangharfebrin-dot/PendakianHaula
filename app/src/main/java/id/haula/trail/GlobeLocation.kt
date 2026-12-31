package id.haula.trail

import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.*

internal data class OrbitFix(val at:Geo?, val metres:Double?,val stale:Boolean,val text:String)

/** Opt-in here. A running recording already supplies fixes, so the globe
 * never starts a second GPS receiver while a hike is in progress. */
@Composable
internal fun globePosition(control:OrbitControl):OrbitFix? {
    if (control.gpsRequest==0) return null
    val db=repo
    val hike=lib.current
    val recording=hike!=null
    val live=if (recording) db.live.collectAsStateWithLifecycle().value else null
    val search=watchPosition(!recording,mapOnly=true,request=control.gpsRequest)
    val fix=search.current ?: search.preview
    val target=if (recording) live?.fix else fix?.geo()
    val radius=if (recording) live?.accuracy else fix?.accuracy?.toDouble()
    val old=if (live!=null) !currentRecordedPosition(live) || hike?.paused==true else search.preview!=null
    val text=when {
        target==null -> live?.status ?: search.message
        old && recording -> "Posisi terakhir • "+dateText(target.time,"HH:mm:ss")
        old -> "Posisi terakhir • "+fixAge(search.ageSeconds)+" lalu"
        else -> "GPS ±"+meters(radius)+if(control.followFix) " • Ikuti lokasi" else " • Jelajah bebas"
    }
    var started by remember(control.gpsRequest) { mutableStateOf(false) }
    LaunchedEffect(control.gpsRequest,control.followFix,target?.lat,target?.lon,old) {
        if (!control.followFix || target==null || !target.valid()) return@LaunchedEffect
        if (started && (old || distance(target,control.pose.center)<max(1.0,(radius?:0.0)*.32))) return@LaunchedEffect
        control.fly(control.pose.fit(target,control.pose.level.coerceAtLeast(11.8),0.0),325,tracking=true)
        started=true
    }
    return OrbitFix(target,radius,old,text)
}

/** The true location is independent of the simulation. Off the visible
 * hemisphere, use an initial bearing rather than an inverted projection. */
internal fun DrawScope.globeMarker(fix:OrbitFix, cam:OrbitCamera, offset:Offset, scratch:DoubleArray) {
    val p=fix.at ?: return
    val unit=size.minDimension.toDouble()
    val sameSide=OrbitProjection(cam,unit).locate(p,scratch)
    val delta=if (sameSide) offset+Offset(scratch[0].toFloat(),scratch[1].toFloat()) else {
        val a=(bearing(cam.center,p)+cam.roll)*RAD
        Offset(sin(a).toFloat(),-cos(a).toFloat())*size.maxDimension
    }
    val dot=if(fix.stale) Color(0xffb76606) else Color(0xff1262de)
    if (!sameSide || abs(delta.x)>center.x || abs(delta.y)>center.y) {
        val reach=edgeFraction(delta.x,delta.y,center.x-min(center.x*.30f,74*density),
            center.y-min(center.y*.38f,154*density))
        val at=center+delta*reach
        val d=delta/delta.getDistance().coerceAtLeast(.01f)
        val cross=Offset(d.y,-d.x)*(5*density)
        drawCircle(Color.White,13*density,at)
        drawCircle(dot,11*density,at)
        for (i in intArrayOf(-1,1)) drawLine(Color.White,at-d*(3*density)+cross*i.toFloat(),at+d*(4*density),
            2.2f*density,StrokeCap.Round)
    } else {
        val at=center+delta
        val r=((fix.metres ?: 0.0)/cam.metres(unit)).toFloat().coerceIn(0f,6000f)
        if (r>9*density) {
            drawCircle(dot.copy(alpha=.18f),r,at)
            drawCircle(Color.White.copy(alpha=.6f),r,at,style=Stroke(width=density))
        }
        drawCircle(Color.White,10*density,at)
        drawCircle(dot,8*density,at)
        if (fix.stale) drawCircle(Color.White,4*density,at)
    }
}
