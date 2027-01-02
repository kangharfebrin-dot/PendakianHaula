package id.haula.trail

import android.graphics.Bitmap
import android.graphics.Picture
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.core.graphics.createBitmap
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.math.*

private val orbitSaver=Saver<OrbitCamera,DoubleArray>(
    save={doubleArrayOf(it.lat,it.lon,it.level,it.roll,it.pitch)},
    restore={OrbitCamera(it[0],it[1],it[2],it[3],it.getOrNull(4) ?: 0.0)}
)
internal class OrbitControl(private val scope:CoroutineScope,private val camera:MutableState<OrbitCamera>) {
    var pose by camera
        private set
    var drawn by mutableStateOf<OrbitCamera?>(null)
    var size by mutableStateOf(IntSize.Zero)
    var sharp by mutableStateOf(false)
    var shaded by mutableStateOf(false)
    var failed by mutableStateOf(false)
    private var flight:Job?=null
    var circling by mutableStateOf(false)
        private set
    var joining by mutableStateOf(false)
        private set
    var offset=Offset.Zero
    var still:(()->SceneCarry?)?=null
    var interacted=0L
    var touching=false
    var gpsRequest by mutableIntStateOf(0)
    var followFix by mutableStateOf(false)
    var intervalMs=16L
    var destinationLabel by mutableStateOf("")
        private set
    var photoRelief by mutableStateOf(false)
    private var autoLevel:Double?=null
    fun adjust(level:Double=pose.level,pitch:Double=pose.pitch) {
        halt();followFix=false
        pose=pose.copy(level=level.coerceIn(0.0,14.0),pitch=pitch.coerceIn(0.0,56.0))
    }
    fun visit(areas:List<EarthTile>) {
        if(areas.isEmpty()) return
        halt()
        followFix=false
        flight=scope.launch {
            val gate=FrameGate()
            circling=true
            for((i,area) in areas.withIndex()) {
                destinationLabel="${i+1}/${areas.size} • ${area.name}"
                val source=pose
                val goal=destination(area.center).copy(pitch=if(pose.pitch>0) pose.pitch else 24.0)
                val ms=source.durationTo(goal,1450)
                val start=withFrameNanos { it }
                do {
                    val now=withFrameNanos { it }
                    val t=(now-start)/1e6/ms
                    if(t>=1 || gate.allow(now,intervalMs)) pose=source.between(goal,t)
                } while(t<1)
                val arrival=withFrameNanos { it }
                do {
                    val now=withFrameNanos { it }
                    val seconds=(now-arrival)/1e9
                    if(gate.allow(now,intervalMs)) pose=goal.orbit(seconds)
                } while(seconds<4.5)
            }
            destinationLabel=""
            circling=false
        }
    }
    fun orbit() {
        followFix=false
        if(circling) { halt();return }
        halt()
        circling=true
        val from=drawn ?: pose
        flight=scope.launch {
            var elapsed=0.0
            val gate=FrameGate()
            var last=withFrameNanos{it}
            while(isActive) {
                val now=withFrameNanos{it}
                if (!gate.allow(now,intervalMs)) continue
                elapsed+=min(60_000_000L,now-last)*1e-9
                pose=from.orbit(elapsed)
                last=now
            }
        }
    }
    fun join(player:RoutePlayer) {
        halt()
        joining=true
        val from=drawn?:pose
        flight=scope.launch {
            val start=withFrameNanos{it}
            do {
                val f=withFrameNanos { (it-start)/345e6 }
                val aim=player.head.value.at
                pose=from.between(from.fit(aim,from.level.coerceAtLeast(11.8)),f)
            } while(f<1.0)
            joining=false
        }
    }
    val short get()=min(size.width,size.height).coerceAtLeast(1).toDouble()
    fun halt(){flight?.cancel();flight=null;circling=false;joining=false;destinationLabel="";autoLevel=null}
    fun fly(target:OrbitCamera,ms:Long=690,tracking:Boolean=false) {
        if (!tracking) followFix=false
        halt()
        val from=drawn ?: pose
        val duration=if(tracking || ms<500) ms else from.durationTo(target,ms)
        flight=scope.launch {
            val gate=FrameGate()
            val start=withFrameNanos { it }
            do {
                val now=withFrameNanos { it }
                val t=(now-start)/1e6/duration
                if(t>=1 || gate.allow(now,intervalMs)) pose=from.between(target,t)
            } while(t<1.0)
        }
    }
    fun destination(at:Geo):OrbitCamera {
        val wide=max(size.width,size.height).coerceAtLeast(1)
        // Leave margin for the controls without exposing the 11.52 km tile seams.
        val span=(short/wide*12650.0).coerceIn(4800.0,8950.0)
        return pose.panorama(at,span)
    }
    fun zoom(by:Double) = fly(pose.fit(pose.center,pose.level+by),325)
    fun move(x:Double,y:Double,dx:Double,dy:Double,scale:Double,turn:Double){
        halt()
        pose=pose.move(x,y,dx,dy,scale,turn)
    }
    fun coast(vx:Double,vy:Double) {
        halt()
        val speed=hypot(vx,vy)
        if (speed<.24)return
        val factor=min(1.0,2.5/speed)
        flight=scope.launch {
            val start=withFrameNanos {it}
            var prev=0.0
            do {
                val t=withFrameNanos { min(1.0,(it-start)/320e6) }
                val x=.105*(1-(1-t).pow(3))*factor
                pose=pose.move(0.0,0.0,vx*(x-prev),vy*(x-prev),1.0,0.0)
                prev=x
            }while(t<1)
        }
    }
    fun moveTo(p:Geo,bias:Double=0.0) {
        val z=autoLevel ?: pose.level.coerceAtLeast(6.0).also { autoLevel=it }
        pose=pose.fit(p,(z+bias).coerceIn(6.0,14.0))
    }
    fun focus(p:Geo) {
        halt()
        pose=pose.fit(p,pose.level.coerceAtLeast(11.8))
    }
    fun hit(x:Float,y:Float):Geo? {
        val displayed=drawn?:return null
        return OrbitProjection(displayed,short).hit(x-size.width*.5-offset.x,y-size.height*.5-offset.y)
    }
}

@Composable
internal fun rememberOrbit(initial:OrbitCamera):OrbitControl {
    val camera=rememberSaveable(stateSaver=orbitSaver){mutableStateOf(initial)}
    val scope=rememberCoroutineScope()
    val relief=lib.profile.field.graphics.shadow==2
    return remember { OrbitControl(scope,camera).also { it.photoRelief=relief } }
}

private fun Modifier.orbitMotion(control:OrbitControl,explore:State<()->Unit>)=pointerInput(control) {
    awaitEachGesture {
        val first=awaitFirstDown(requireUnconsumed=false)
        try {
            if (!control.followFix) control.halt()
            control.touching=true
            var free=false
            var time=first.uptimeMillis
            var prev=Offset.Zero
            var velocity=Offset.Zero
            var dragging=false
            var multi=false
            var released=0L
            do {
                val e=awaitPointerEvent()
                val count=e.changes.count { it.pressed }
                val now=e.changes.first().uptimeMillis
                if(count==0) { released=now-time;control.touching=false;break }
                if(count>=2) multi=true
                val centre=e.calculateCentroid(useCurrent=false)
                if (!centre.isSpecified)continue
                val d=e.calculatePan()
                prev+=d
                if(multi || prev.getDistance()>viewConfiguration.touchSlop)dragging=true
                if(dragging) {
                    if(!free && prev.getDistance()>viewConfiguration.touchSlop * if(multi) 3f else 1f) {
                        free=true
                        explore.value()
                    }
                    control.interacted=now
                    val unit=control.short
                    val scale=e.calculateZoom().toDouble()
                    val rotation=e.calculateRotation().toDouble()
                    if(d!=Offset.Zero || scale!=1.0 || rotation!=0.0){
                        control.move((centre.x-size.width*.5)/unit,(centre.y-size.height*.5)/unit,
                            d.x/unit,d.y/unit,scale,rotation)
                        val dt=(now-time).coerceAtLeast(7)
                        velocity=velocity*.42f+d*(580.0/(unit*dt)).toFloat()
                        time=now
                    }
                    e.changes.forEach { if(it.positionChanged())it.consume() }
                }
            }while(count>0)
            if(dragging && !multi && released<65) control.coast(velocity.x.toDouble(),velocity.y.toDouble())
        } finally { control.touching=false }
    }
}

private data class OrbitViewFrame(val pose:OrbitCamera,val size:IntSize,val names:Boolean,
                                  val plain:Boolean,val gps:Boolean)
private data class OrbitImage(val picture:ImageBitmap, val pose:OrbitCamera, val pad:Int, val shaded:Boolean,
    val ink:Picture,val world:Bitmap?=null,val started:Long=0L,val detail:Boolean=false,
    val region:Bitmap?=null,val sun:OrbitLight?=null)
private val islands=listOf(
    "SUMATRA" to Geo(-.8,101.3),"JAWA" to Geo(-7.4,110.2),
    "KALIMANTAN" to Geo(-.3,113.6), "SULAWESI" to Geo(-2.1,121.3),
    "PAPUA" to Geo(-4.6,137.2),"MALUKU" to Geo(-2.3,129.3),
    "NUSA TENGGARA" to Geo(-9.0,120.2),"BALI" to Geo(-8.35,115.25)
)

private fun decorateGlobe(c:android.graphics.Canvas,atlas:EarthAtlas,cam:OrbitCamera,dp:Float,labels:Boolean,
                           path:List<Geo>,pins:List<Pin>,peaks:List<Peak>,blocks:OrbitBlocks,crisp:Boolean,
    pad:Int,plain:Boolean,touring:Boolean,gps:Boolean,height:((Geo)->Double?)?,check:()->Unit) {
    val proj=OrbitProjection(cam,min(c.width,c.height).toDouble())
    val out=DoubleArray(2)
    val cx=c.width*.5f; val cy=c.height*.5f
    val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface=Typeface.DEFAULT_BOLD
        textAlign=Paint.Align.CENTER
        strokeCap=Paint.Cap.ROUND
        strokeJoin=Paint.Join.ROUND
    }
    if(path.size>1){
        val trace=Path()
        var pen=false; var x0=0f;var y0=0f
        var end=-1
        blocks.visible(cam,c.width,c.height) { a,b ->
        if(end!=a) pen=false
        end=b
        check()
        for(i in a until b) {
            val p=path[i]
            if (!proj.locate(p,out)) { pen=false;continue }
            val x=cx+out[0].toFloat()
            val y=cy+out[1].toFloat()
            if (!pen||p.start)trace.moveTo(x,y)
            else {
                if(abs(x-x0)+abs(y-y0)<.53f && i!=path.lastIndex)continue
                trace.lineTo(x,y)
            }
            pen=true;x0=x;y0=y
        }
        }
        paint.style=Paint.Style.STROKE
        paint.strokeWidth=(if(crisp) 5.8f else 4.5f)*dp;paint.color=0xfafbfff2.toInt();c.drawPath(trace,paint)
        paint.strokeWidth=3.1f*dp;paint.color=0xffea5120.toInt();c.drawPath(trace,paint)
    }
    if (!labels)return
    // Reserve the parts of the *visible* viewport occupied by search,
    // controls and the player, not the padded size of the photo layer.
    val taken=ArrayList<RectF>()
    val wDp=(c.width-2*pad)/dp
    val hDp=(c.height-2*pad)/dp
    val short=hDp<515
    val guard=if(touring) min(pad*.48f,24f*dp) else 0f
    fun reserve(l:Float,t:Float,r:Float,b:Float) {
        taken.add(RectF(pad+l*dp-guard,pad+t*dp-guard,pad+r*dp+guard,pad+b*dp+guard))
    }
    if (plain) reserve(wDp-66,0f,wDp,66f)
    else {
        reserve(0f,0f,min(wDp,640f),67f)
        reserve(wDp-66,67f,wDp,if(hDp>365)223f else 116f)
        if(!short) reserve(0f,67f,min(wDp-66,278f),108f)
        if(cam.level>=2.5) reserve(0f,if(short)67f else 108f,135f,if(short)106f else 143f)
        if(gps) reserve(8f,if(short)110f else 148f,wDp-70,if(short)158f else 196f)
        if(!touring) reserve(0f,hDp*.5f-28,65f,hDp*.5f+28)
        val bottom=if(!short) 204f else if(!touring) 77f else if(wDp>540) 141f else 192f
        reserve(max(0f,wDp/2-325),hDp-bottom,wDp/2+325,hDp)
    }
    fun caption(p:Geo,name:String,mode:Int){
        if(!proj.locate(p,out))return
        val x=cx+out[0].toFloat();val y=cy+out[1].toFloat()
        if(x<4*dp||x>c.width-4*dp||y<0||y>c.height)return
        if(mode in 1..2 && height!=null && occludedPeak(cam,p,height)) return
        val isArea=mode==0
        val amber=mode==2
        val pin=mode==3
        val size=if(isArea)10.3f else 12.2f
        paint.textSize=dp*size
        val s=name.removePrefix("Gunung ").take(28)
        val w=paint.measureText(s)+dp*15
        val gap=if(isArea)0f else dp*9
        val box=RectF(x-w/2,y-gap-17*dp,x+w/2,y-gap+5*dp)
        val footprint=RectF(box).apply { if (!isArea) bottom+=12*dp }
        if (box.left<pad || box.top<pad || box.right>c.width-pad || footprint.bottom>c.height-pad) return
        if (taken.any { RectF.intersects(it,footprint) }) return
        taken.add(footprint)
        paint.style=Paint.Style.FILL
        if(!isArea) {
            paint.color=0xe6122328.toInt()
            c.drawRoundRect(box,dp*6,dp*6,paint)
            paint.color=0xff082027.toInt();c.drawCircle(x,y,6*dp,paint)
            paint.color=if(pin)0xff9feef4.toInt() else if(amber)0xffffaa68.toInt() else 0xffdffb8a.toInt()
            c.drawCircle(x,y,4*dp,paint)
        }else {
            paint.style=Paint.Style.STROKE
            paint.strokeWidth=2.8f*dp;paint.color=0xca142b29.toInt()
            c.drawText(s,x,y-gap-2*dp,paint)
            paint.style=Paint.Style.FILL
        }
        paint.color=if(isArea)0xffecf3ef.toInt() else -1
        c.drawText(s,x,y-gap-2*dp,paint)
    }
    if(cam.level<1.23)caption(Geo(-2.8,118.0),"Indonesia",1)
    if(cam.level>=4.7) {
        val center=cam.center
        val range=cam.shortSide()*max(c.width,c.height)/min(c.width,c.height)
        val near=pins.asSequence().filter { abs(it.at.lat-cam.lat)*110000<=range }
            .map { it to distance(it.at,center) }.filter { it.second<range }
            .sortedBy { it.second }.take(120)
        for((p,_) in near)caption(p.at,p.name,3)
    }
    if(cam.level>=2.2)for(t in atlas.areas.sortedBy {distance(it.center,cam.center)})
        caption(t.center,t.name,if(t.contains(cam.center) && cam.level>6)2 else 1)
    if(cam.level>=8.5 && peaks.isNotEmpty()) {
        val center=cam.center
        val range=cam.shortSide()*max(c.width,c.height)/min(c.width,c.height)
        val start=peaks.binarySearchBy(center.lat-range/109000) { it.at.lat }.let { if(it<0) -it-1 else it }
        val top=center.lat+range/109000
        val nearby=ArrayList<Peak>()
        for(i in start until peaks.size) {
            val p=peaks[i]
            if (p.at.lat>top) break
            if (abs(p.at.lon-center.lon)*104000>range) continue
            if (p.name.isBlank() || p.at.ele==null && cam.level<10) continue
            nearby.add(p)
        }
        // Personal and GPX pins win over gazetteer entries. Stable ordering
        // by summit height avoids swapping names during a small pan.
        nearby.sortByDescending { it.at.ele }
        for(p in nearby.take(55)) {
            if (atlas.areas.any { it.name.removePrefix("Gunung ")==p.name.removePrefix("Gunung ") &&
                    distance(it.center,p.at)<1000 }) continue
            caption(p.at,p.name,1)
        }
    }
    if(cam.level in 1.23..5.6)for((name,p) in islands)caption(p,name,0)
}

/** Touch and camera updates never wait on asset decoding. At most one preview
 * is in flight. Cancel a pending sharp frame when a gesture supersedes it. */
@Composable
internal fun OrbitView(control:OrbitControl,atlas:EarthAtlas,path:List<Geo>,pins:List<Pin>,
                       labels:Boolean,player:RoutePlayer?,fix:OrbitFix?,plain:Boolean,openPin:(Geo)->Unit) {
    var image by remember { mutableStateOf<OrbitImage?>(null) }
    val store=repo
    val scale=LocalDensity.current.density
    val names=rememberUpdatedState(labels)
    val hidden=rememberUpdatedState(plain)
    val gpsVisible=rememberUpdatedState(fix!=null)
    val peaks by store.peaks.collectAsState()
    val visiblePeaks=if(lib.profile.showPeaks) peaks else emptyList()
    val g=lib.profile.field.graphics
    val pressure=graphicsPressure(g,MapTask.EARTH)
    val busy by store.recording.collectAsStateWithLifecycle()
    val reduced=pressure>=2
    val quality=if(reduced) 1 else g.quality
    SideEffect { control.intervalMs=g.intervalAt(pressure) }
    val small=Runtime.getRuntime().maxMemory()<230L*1024*1024
    val pinPress=rememberUpdatedState(openPin)
    val explore=rememberUpdatedState {
        control.followFix=false
        if (player!=null && player.following) {
            player.freeCamera()
        }
    }
    val gpsCursor=remember { DoubleArray(2) }
    val cursor=remember { DoubleArray(2) }
    val aimCursor=remember { DoubleArray(2) }
    val overscan=player!=null
    val gpu=remember { SurfaceFilter() }
    val stats=activeFrames(if(player==null) MapTask.EARTH else MapTask.EARTH_TOUR)
    val lightingMinute by produceState(0L,g.sun) {
        if(g.sun) while(isActive) {
            value=System.currentTimeMillis()/60_000L
            delay(60_100L-System.currentTimeMillis()%60_000L)
        } else value=0L
    }
    val relief=control.photoRelief
    val textures=remember(atlas) { OrbitTextures(atlas) }
    LaunchedEffect(atlas,path,pins,visiblePeaks,control,scale,overscan,g,pressure,busy,lightingMinute,relief) {
        val ordered=withContext(Dispatchers.Default) { visiblePeaks.sortedBy { it.at.lat } }
        val blocks=withContext(Dispatchers.Default) { OrbitBlocks(path) }
        val budget=RenderBudget(g.intervalAt(pressure))
        val draft=DraftImage()
        val work=OrbitRaster()
        var sharp:Job?=null
        fun current()=OrbitViewFrame(control.pose,control.size,names.value,hidden.value,gpsVisible.value)
        suspend fun draw(f:OrbitViewFrame,fast:Boolean)=withContext(DrawingQueue.active(busy)){
            val started=System.nanoTime()
            // In a tour keep a small overscan margin. Individual display frames
            // can follow the cursor without decoding a new globe at 60/120 Hz.
            val short=min(f.size.width,f.size.height)
            val pad=if(overscan && f.pose.level>=6 && f.pose.lean==0.0) (short*.125).toInt() else 0
            val eye=if(pad==0) f.pose else f.pose.copy(level=f.pose.level-log2(1.0+pad*2.0/short))
            val w=f.size.width+2*pad
            val adaptive=if(fast && pressure==1) 2 else if(quality==0 && fast) when(budget.level) {2->1;1->2;else->0} else quality
            val runtime=Runtime.getRuntime()
            val room=(runtime.maxMemory()-runtime.totalMemory()+runtime.freeMemory()) shr 20
            val useGpu=android.os.Build.VERSION.SDK_INT>=33 && eye.level<=3.45 && !small && !reduced && room>=78
            val world=if(useGpu) textures.world() else null
            val region=if(useGpu && eye.level>.65) textures.mosaics(
                orbitStep(eye.level,short,false).coerceAtLeast(if(room<124) 4 else 2)){ensureActive()} else null
            if(!useGpu && (eye.level>5 || reduced || room<55)) textures.trim()
            val cheap=fast && gpu.sphereReady && useGpu
            val sz=if (cheap) orbitSize(w,f.size.height+2*pad,true,true)
                else orbitSize(w,f.size.height+2*pad,fast,small,adaptive,eye,budget.boost && room>=112 && !busy)
            val light=if(g.sun && lightingMinute>0) orbitLight(eye,lightingMinute) else null
            val argb=work.pixels(atlas,eye,sz,fast,light){ensureActive()}
            val shaded=if((g.shadow==0 && !relief) || fast || eye.level<6.5)false else try {
                store.terrain?.let { t->shadeOrbit(argb,sz,eye,t,atlas.areas,relief,light){ensureActive()} }==true
            } catch(e:CancellationException){throw e} catch(_:Exception){false}
            ensureActive()
            val bmp=draft.take(sz.width,sz.height)
            bmp.setPixels(argb,0,sz.width,0,0,sz.width,sz.height)
            val ink=Picture()
            val layer=ink.beginRecording(w,f.size.height+2*pad)
            try { decorateGlobe(layer,atlas,eye,scale,f.names,path,pins,ordered,blocks,g.crisp,
                pad,f.plain,overscan,f.gps,if(!fast && eye.lean>=18 && eye.level>=8.45) {
                    { p-> store.terrain?.surfaceHeight(p) }
                } else null){ensureActive()} }
            finally { ink.endRecording() }
            if(fast) budget.observe(System.nanoTime()-started)
            OrbitImage(bmp.asImageBitmap(),f.pose,pad,shaded,ink,world,started,!fast,region,light)
        }
        try {
            snapshotFlow { current() }.filter { it.size.width>0 && it.size.height>0 }.conflate().collect { f->
                sharp?.cancelAndJoin()
                control.sharp=false
                val tick=android.os.SystemClock.uptimeMillis()
                val preview=draw(f,true)
                draft.publish(preview.picture.asAndroidBitmap())
                image=preview
                control.drawn=preview.pose
                control.shaded=false
                control.failed=false
                val rest=control.intervalMs-(android.os.SystemClock.uptimeMillis()-tick)
                if(rest>0) delay(rest)
                sharp=launch {
                    delay(if(busy) 165 else 90)
                    if(current()!=f)return@launch
                    val result=draw(f,false)
                    if(current()==f) {
                        draft.publish(result.picture.asAndroidBitmap())
                        image=result
                        control.drawn=f.pose
                        control.shaded=result.shaded
                        control.sharp=true
                        if(!small && pressure==0 && !busy && quality!=1 && !overscan) {
                            delay(480)
                            if(current()==f && !control.touching && !control.circling) {
                                withContext(DrawingQueue.spare) {
                                    val vm=Runtime.getRuntime()
                                    val room=(vm.maxMemory()-vm.totalMemory()+vm.freeMemory()) shr 20
                                    atlas.nextSheet(f.pose,room)?.let { (tile,step)->
                                        ensureActive()
                                        // One optional decode. A failed warm-up never discards a good view.
                                        try { atlas.read(tile,step) }
                                        catch(cancel:CancellationException) { throw cancel }
                                        catch(_:Exception) { }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } catch (e:CancellationException){throw e}
        catch (_:Exception) {control.failed=true}
    }
    DisposableEffect(control) {
        control.still={
            image?.let { frame ->
                SceneCarry.of(frame.picture.asAndroidBitmap(),frame.ink,control.offset.x,control.offset.y)
            }
        }
        onDispose { control.still=null;control.halt();control.touching=false }
    }
    Canvas(Modifier.fillMaxSize().semantics {
        stateDescription=when {
            control.failed -> "Citra tidak tersedia"
            control.sharp && control.pose==control.drawn -> "Citra siap"
            else -> "Menyesuaikan tampilan"
        }
    }.onSizeChanged {control.size=it}
        .pointerInput(control,atlas){
            detectTapGestures(onLongPress={p->control.hit(p.x,p.y)?.let(pinPress.value)},
                onDoubleTap={p->control.hit(p.x,p.y)?.let { at->
                    control.fly(control.pose.fit(at,control.pose.level+1.7),450)
                }},onTap={p->
                    val point=control.hit(p.x,p.y)?:return@detectTapGestures
                    val eye=control.drawn?:return@detectTapGestures
                    val pick=if(eye.level<2.2||!names.value)null else atlas.areas.minByOrNull {distance(it.center,point)}
                        ?.takeIf {distance(it.center,point)<eye.metres(control.short)*scale*24}
                    if(pick!=null)control.fly(control.destination(pick.center),920)
                    else if(eye.level<1.35 && distance(point,Geo(-2.8,118.0))<eye.metres(control.short)*scale*28)
                        control.fly(indonesiaCamera(),780)
                    else if(player?.following!=true && !control.followFix) control.fly(eye.fit(point,eye.level),345)
                })
        }.orbitMotion(control,explore),contentDescription="Globe interaktif") {
        val frame=image
        val subject=frame?.pose?:OrbitCamera()
        val r=subject.radius(size.minDimension.toDouble()).toFloat()
        drawRect(Brush.verticalGradient(listOf(Color(0xff071620),Color(0xff030a13))))
        if(r<size.maxDimension){
            for(i in 1..142) {
                val x=(i*3179%701)/701f*size.width
                val y=(i*i*1427%1301)/1301f*size.height
                drawCircle(Color.White.copy(alpha=.14f+(i%5)*.048f),(.35f+i%3*.19f)*density,Offset(x,y))
            }
            drawCircle(Brush.radialGradient(.0f to Color.Transparent,.90f to Color.Transparent,
                .916f to Color(0x654ccaff).copy(alpha=(.39f*(1f-subject.level.toFloat()/3.15f)).coerceIn(0f,.39f)),
                1f to Color.Transparent,radius=r*1.095f),r*1.095f)
        }
        val moving=player?.head?.value?.at
        val visible=moving!=null && OrbitProjection(subject,size.minDimension.toDouble()).locate(moving,cursor)
        val follow=visible && player?.following==true
        var shift=Offset.Zero
        control.offset=Offset.Zero
        if(frame!=null) {
            val pad=frame.pad
            if(follow && pad>0 && !control.joining && !control.touching) {
                val aim=player?.cameraAim ?: moving
                if(OrbitProjection(subject,size.minDimension.toDouble()).locate(aim,aimCursor)) {
                    shift=Offset(-aimCursor[0].toFloat().coerceIn(-pad.toFloat(),pad.toFloat()),
                        -aimCursor[1].toFloat().coerceIn(-pad.toFloat(),pad.toFloat()))
                    control.offset=shift
                }
            }
            withTransform({
                translate(shift.x-pad,shift.y-pad)
            }) {
                val w=size.width.roundToInt()+2*pad
                val h=size.height.roundToInt()+2*pad
                drawIntoCanvas { target ->
                    gpu.draw(target.nativeCanvas,frame.picture.asAndroidBitmap(),w,h,
                        if (quality==1) 0f else .19f,frame.world,subject,frame.region,frame.sun)
                    target.nativeCanvas.drawPicture(frame.ink)
                    stats?.picture(frame.started,System.nanoTime()-frame.started,frame.detail,control.interacted)
                }
            }
        }
        if(visible) {
            val marker=center+shift+Offset(cursor[0].toFloat(),cursor[1].toFloat())
            drawCircle(Color(0xa5252030),11*density,marker)
            drawCircle(Color.White,9*density,marker)
            drawCircle(Color(0xffad2952),6.5f*density,marker)
            drawCircle(Color.White,2.1f*density,marker)
        }
        if(fix?.at!=null) globeMarker(fix,subject,shift,gpsCursor)
        if(subject.level>=3.8 && !follow && !control.followFix) {
            val line=1.35f*density
            for(i in 0..3) {
                val dx=cos(i*PI/2).toFloat()*density
                val dy=sin(i*PI/2).toFloat()*density
                val from=center+Offset(4*dx,4*dy)
                val to=center+Offset(11*dx,11*dy)
                drawLine(Color.Black.copy(.55f),from,to,line*2.4f)
                drawLine(Color.White,from,to,line)
            }
        }
    }
}
