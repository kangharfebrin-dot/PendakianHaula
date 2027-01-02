package id.haula.trail

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.*
import kotlin.math.*
import kotlinx.coroutines.flow.collect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

@Composable
internal fun rememberOrbitCoverage(points:List<Geo>):OrbitCoverage? {
    val db=repo
    return key(points) {
        val stats by produceState<OrbitCoverage?>(null) {
            if(points.size>=2) value=withContext(Dispatchers.Default) {
                db.earth?.let {orbitCoverage(points,it.areas) {ensureActive()}}
            }
        }
        stats
    }
}

@Composable
internal fun OrbitLink(title:String,id:String,points:List<Geo>,flat:Boolean=false) {
    val v=hub
    val stats=rememberOrbitCoverage(points)
    Item(title,stats?.label() ?: "Jelajahi jalur di globe",I.Public,
        mod=if(flat)Modifier else Modifier.clip(round).background(card).padding(horizontal=14.dp,vertical=3.dp)) {
        v.push(Screen.EARTH_VIEW,id,"jalur")
    }
}

@Composable
internal fun OrbitCoverageDetails(stats:OrbitCoverage,visit:(Geo)->Unit) {
    Cap("Cakupan jalur")
    Txt(stats.label(),14,ink,bold)
    if(stats.length>=1.0) {
        Gauge(stats.inside,stats.length)
        Sub("Di dalam area citra • "+trailDistance(stats.inside))
        Sub("Di luar area citra • "+trailDistance(stats.length-stats.inside))
        Sub("Persentase berdasarkan panjang garis GPX. Awan, bayangan dan perubahan lapangan tetap mungkin terlihat.")
        stats.sample?.let {spot->Link("Lihat bagian jalur di foto"){visit(spot)}}
        for (t in stats.areas) Item(t.name,t.yearsLabel+" • 20 m/px",I.Terrain){ visit(t.center) }
    }
    Line()
}

@Composable
internal fun OrbitRuler(camera:OrbitCamera,short:Double,modifier:Modifier) {
    val density=androidx.compose.ui.platform.LocalDensity.current.density
    val m=camera.metres(short)*density
    val reach=92*m
    val scale=10.0.pow(floor(log10(max(1.0,reach))))
    val len=scale*when { reach>=scale*5->5;reach>=scale*2->2;else->1 }
    val label=if(len>=1000)"${(len/1000).roundToInt()} km" else "${len.roundToInt()} m"
    Column(modifier.clip(small).background(Color(0xcd0a2029)).padding(horizontal=9.dp,vertical=5.dp),
        horizontalAlignment=Alignment.CenterHorizontally) {
        Txt(label,11,white,bold)
        Canvas(Modifier.width((len/m).dp).height(5.dp)) {
            val y=size.height-density
            drawLine(white,Offset(0f,y),Offset(size.width,y),density*1.45f)
            for(i in 0..2) {
                val x=size.width*i*.5f
                drawLine(white,Offset(x,if(i==1)y*.45f else 0f),Offset(x,y),density*1.8f)
            }
        }
    }
}

/** Between anchor updates, OrbitView translates the georeferenced image. The
 * projection error for that small displacement is sub-pixel at trail scales. */
@Composable
internal fun OrbitFollow(control:OrbitControl,player:RoutePlayer) {
    val density=androidx.compose.ui.platform.LocalDensity.current.density
    SideEffect { player.maxSpeed=min(90.0,44*control.pose.metres(control.short)*density) }
    DisposableEffect(control,player) {
        player.onFollow={control.join(player)}
        onDispose { player.onFollow=null }
    }
    LaunchedEffect(player,player.playing,player.following,control.joining) {
        if(!player.following || control.joining)return@LaunchedEffect
        var segment=-1
        androidx.compose.runtime.snapshotFlow { player.head.value }.collect { point->
            val next=player.playing && segment==point.segment
            val aim=if(next) player.cameraAim ?: point.at else point.at
            if (!control.touching && !control.joining &&
                (!next || distance(control.pose.center,aim)>control.pose.shortSide()*(if(control.pose.lean>0) .009 else .048))) {
                if(!next && segment<0 && control.pose.level<6) control.focus(aim)
                else control.moveTo(aim,player.zoomBias)
            }
            segment=point.segment
        }
    }
}

@Composable
internal fun OrbitTripBar(control:OrbitControl,index:RouteIndex,player:RoutePlayer,short:Boolean,
                          coverage:OrbitCoverage?,info:()->Unit,close:()->Unit) {
    val sample=player.readout
    val progress=player.position()
    val display=androidx.compose.ui.platform.LocalDensity.current
    val inline=short && control.size.width>540*display.density
    val compact=control.size.width<360*display.density || display.fontScale>1.2f
    @Composable fun seek(modifier:Modifier) {
        Slider(progress.fraction,
            { f->
                val dest=player.atFraction(f)
                player.seek(dest)
                player.follow()
                control.focus(dest.at)
            },modifier.semantics {contentDescription="Jarak tur Bumi"})
    }
    Column(Modifier.fillMaxWidth().background(card,round).padding(horizontal=5.dp,vertical=3.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(3.dp)) {
            Glyph(if (player.playing) I.Pause else I.PlayArrow,if (player.playing)"Jeda tur" else "Putar tur",
                accent,MaterialTheme.colorScheme.onPrimary,48) {
                if(!player.playing && !player.stayFree) control.focus(player.head.value.at)
                player.toggle()
            }
            Column(Modifier.weight(1f).clip(small).clickable(onClickLabel="Cakupan jalur",onClick=info)
                .padding(horizontal=if (compact) 1.dp else 4.dp,vertical=5.dp),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                val distanceText=trailDistance(progress.passed)+" / "+trailDistance(progress.length)
                Txt(if(compact) trailDistance(progress.passed) else distanceText,12,ink,bold,
                    Modifier.semantics { contentDescription=distanceText },lines=1)
                val elev=sample.at.ele?.let{meters(it)+" • "}.orEmpty()
                Txt(player.nextCheck?.let { it.pin.name+" • "+trailDistance(kotlin.math.abs(it.along-sample.along)) } ?: (elev+"Citra "+(coverage?.percent?:"…")),11,muted,lines=1)
            }
            if(inline) seek(Modifier.weight(1.3f).padding(horizontal=5.dp))
            SpeedButton(player)
            if(player.following) Glyph(I.GpsFixed,"Lepas kamera tur",accent,MaterialTheme.colorScheme.onPrimary,48){
                control.focus(player.head.value.at)
                player.freeCamera()
            }
            else Glyph(I.MyLocation,"Ikuti tur",soft,accent,48){player.follow()}
            Glyph(I.Close,"Tutup tur",Color.Transparent,accent,48,close)
        }
        if(!inline) seek(Modifier.fillMaxWidth().padding(horizontal=10.dp))
    }
}
