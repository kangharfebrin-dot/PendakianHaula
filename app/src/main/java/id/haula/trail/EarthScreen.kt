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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.*
import kotlin.math.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.graphics.vector.ImageVector

private val space=Color(0xeb0a2029)
private val ice=Color(0xffc3dddf)
private val rock=Color(0xff1f3940)
private fun Geo.inAtlas()=lat in -12.0..7.0 && lon in 94.0..142.0

@Composable
private fun OrbitSearch(atlas:EarthAtlas,close:()->Unit,open:(Geo)->Unit,
                        route:(Trail)->Unit) {
    val library=lib
    val peaks by repo.peaks.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    val filter=query.trim()
    val areas=remember(filter,atlas){atlas.areas.filter {it.name.contains(filter,true)}}
    val more=remember(peaks,filter) {
        if(filter.isEmpty())emptyList() else peaks.asSequence().filter {it.matches(filter) &&
            areas.none { a -> distance(a.center,it.at)<100 } }.take(35).toList()
    }
    val pins=remember(library.pins,filter) {library.pins.filter { it.name.contains(filter,true) }.take(14)}
    val routes=remember(library.trails,filter) {library.trails.filter {it.points.size>=2 && it.name.contains(filter,true)}.take(16)}
    val coordinate=parseCoordinates(filter)
    androidx.activity.compose.BackHandler {close()}
    Column(Modifier.fillMaxSize().background(card).imePadding().padding(horizontal=16.dp),
        verticalArrangement=tight) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Title("Jelajahi Bumi",Modifier.weight(1f))
            Glyph(I.Close,"Tutup pencarian Bumi",click=close)
        }
        Field("Gunung, jalur, titik atau koordinat",query,hint="Coba Merbabu") {query=it.take(96)}
        LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(bottom=32.dp)) {
            if(coordinate!=null) item { Item("Terbang ke koordinat",coords(coordinate),I.MyLocation){open(coordinate)} }
            if(areas.isNotEmpty()) {
                item { Cap("Citra detail • ${areas.size} gunung") }
                items(areas) { Item(it.name,"Sentinel-2 • "+it.yearsLabel,I.Terrain,"20 m"){open(it.center)} }
            }
            if(routes.isNotEmpty()){
                item { Cap("Koleksi jalur") }
                items(routes){ Item(it.name,"${it.points.size} titik",I.Route){route(it)} }
            }
            if(pins.isNotEmpty()){
                item {Cap("Titik saya")}
                items(pins){Item(it.name,it.type,I.Place){open(it.at)}}
            }
            if(more.isNotEmpty()){
                item { Cap("Katalog gunung") }
                items(more){Item(it.name,it.region,I.Terrain){open(it.at)}}
            }
            if(coordinate==null && areas.isEmpty() && routes.isEmpty() && pins.isEmpty() && more.isEmpty())
                item { Note("Tidak ada kecocokan. Coba nama gunung, koordinat desimal atau Plus Code lengkap.") }
        }
    }
}

@Composable
private fun RowScope.OrbitAction(title:String,icon:ImageVector,active:Boolean=false,click:()->Unit) {
    Column(Modifier.weight(when(title){"Indonesia","Medan 3D" -> 1.28f; "Gunung","Peta 2D" -> 1.08f;else -> .88f})
        .clip(small).background(if(active) Lime else Color.Transparent)
        .clickable(onClick=click).padding(vertical=7.dp),
        verticalArrangement=Arrangement.spacedBy(3.dp),horizontalAlignment=Alignment.CenterHorizontally){
        val fg=if(active)Deep else white
        Ic(icon,fg,21)
        Txt(title,11,fg,bold,lines=1)
    }
}

@Composable
internal fun EarthScreen(d:Destination) {
    val v=hub
    val db=repo
    val data=lib
    val loading by produceState<Result<EarthAtlas>?>(null,db) {
        value=withContext(Dispatchers.IO) {runCatching {checkNotNull(db.earth)}}
    }
    val atlas=loading?.getOrNull()
    if(atlas==null) {
        Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
            if(loading==null) CircularProgressIndicator() else Column(Modifier.padding(18.dp)) {
                Note("Citra tidak terbaca. Peta jalur tetap tersedia.",true)
                Action("Kembali",I.Map){v.back()}
            }
        }
        return
    }
    var id by rememberSaveable {mutableStateOf(d.id)}
    val session=data.hikes.find {it.id==id}
    val trail=data.trail(session?.navigationId?:id)
    val saved by produceState<List<Geo>>(emptyList(),session?.id,session?.end) {
        value=if(session!=null && session.done)db.path(session.id) else emptyList()
    }
    val points=if(session?.done==true && saved.size>1)saved else if(session?.done==true && saved.isEmpty()) emptyList() else trail?.points.orEmpty()
    val control=rememberOrbit(remember(d) {
        val p=d.at ?: v.mapCenter
        when {
            d.viewAngle!=null -> OrbitCamera().panorama(p,d.viewSpan?.coerceIn(900.0,15_000_000.0)
                ?: if(d.extra=="dekat")10500.0 else 14_000_000.0).copy(roll=d.viewAngle,pitch=d.viewPitch?.coerceIn(0.0,56.0) ?: 0.0)
            d.extra=="dekat" -> OrbitCamera().panorama(p,10500.0)
            d.extra=="jalur" && points.isNotEmpty() -> orbitRouteCamera(points)
            else -> OrbitCamera(p.lat,p.lon)
        }
    })
    var fitted by rememberSaveable {mutableStateOf(d.extra!="jalur" || points.isNotEmpty())}
    LaunchedEffect(points) {
        if (!fitted && points.isNotEmpty()) {
            fitted=true
            control.fly(orbitRouteCamera(points),820)
        }
    }
    var search by rememberSaveable {mutableStateOf(d.tool=="E02")}
    var labels by rememberSaveable {mutableStateOf(true)}
    var tuning by rememberSaveable { mutableStateOf(false) }
    var tools by rememberSaveable {mutableStateOf(d.tool=="E05")}
    var plain by rememberSaveable {mutableStateOf(data.profile.field.graphics.full)}
    val routeCover=rememberOrbitCoverage(points)
    val flight=key(id) {rememberFlightRoute(points,if(id==d.id)d else d.copy(routeCursor=null))}
    val index=flight?.first
    var touring by rememberSaveable(id) {mutableStateOf(id==d.id && (d.tool=="E06" || d.routeCursor!=null))}
    val player=if(flight!=null)key(id) {rememberPlayer(flight.first,flight.second,null,pins=trail?.pins.orEmpty())} else null
    val initialCamera=lib.profile.field.graphics.camera
    val active=player?.takeIf { touring }
    if(active!=null) OrbitFollow(control,active)
    val gps=globePosition(control)
    LaunchedEffect(active) { if(active!=null) control.followFix=false }
    val camera=control.drawn ?: control.pose
    val point=if(active?.following==true)active.readout.at else camera.center
    val close=camera.level>=6.45
    val local=remember(point,close) {if(close) atlas.area(point) else null}
    val altitude by produceState<Pair<Geo,Double?>?>(null,point,control.sharp) {
        if(control.sharp && close && point.inAtlas() && active?.playing!=true) {
            value=point to withContext(Dispatchers.IO) {db.terrain?.surfaceHeight(point)}
        }
    }
    val place=when{
        camera.level<1.15 -> "Bumi"
        local!=null -> local.name
        close -> coords(point)
        point.inAtlas() -> "Kepulauan Indonesia"
        else -> "Tampilan global"
    }
    val source=when{
        local!=null -> "Sentinel-2  •  ${local.yearsLabel}  •  20 m/px"
        close && control.shaded -> "Relief • Blue Marble 2004"
        point.inAtlas() && camera.level>1.23 -> "Blue Marble  •  2004  •  ±1,26 km/px"
        else -> "Blue Marble  •  2004"
    }
    val refs=remember(data.pins,trail,data.profile) {
        mapPins(data.pins,trail?.pins.orEmpty(),data.profile,null)
    }
    fun free(){active?.freeCamera()}
    fun pause(){active?.stop();control.halt()}
    fun details(){pause();tools=true}
    fun browse(){pause();search=true}
    fun endTour(){pause();touring=false}
    fun choose(p:Geo) {free();search=false;tools=false;control.fly(control.destination(p),1150)}
    fun track() {control.fly(orbitRouteCamera(points,control.size.width.toDouble()/max(1,control.size.height)),880)}
    fun save(p:Geo) {
        pause()
        if(p.inAtlas())v.push(Screen.PIN,at=p) else v.message="Penanda Haula tersedia di wilayah Indonesia."
    }
    fun openLayer(three:Boolean) {
        control.halt()
        if (!point.inAtlas()) {
            browse()
            return
        }
        val aim=if(active?.following==true)active.head.value.at else point
        val page=when {three->Screen.TERRAIN;active!=null->Screen.EXPLORE;else->Screen.MAP}
        val label=when {three->"Pusat peta";active==null->"Satelit dan jalur";session?.done==true->"rekaman";else->""}
        v.changeView(page,id,aim,label,camera.roll,camera.shortSide(),active,camera.lean.takeIf { three && it>0 },
            if(three && close) control.still?.invoke() else null)
    }
    MeasureMapFrames(if(active!=null)MapTask.EARTH_TOUR else MapTask.EARTH)
    androidx.activity.compose.BackHandler(touring && !plain && !search){endTour()}
    androidx.activity.compose.BackHandler(plain && !search){plain=false}
    androidx.activity.compose.BackHandler(tuning){tuning=false}
    val idle=idleControls()
    BoxWithConstraints(Modifier.fillMaxSize().background(space).tourTouch(active).revealOnTouch(idle)) {
        val height=maxHeight
        val short=height<515.dp
        val zoomKeys=height>365.dp
        val narrow=maxWidth<365.dp
        Box(Modifier.fillMaxSize().then(if(search || tools)Modifier.clearAndSetSemantics {} else Modifier)) {
        OrbitView(control,atlas,points,refs,labels,active,gps,plain,::save)
        LayerArrival(d,control.drawn!=null || control.failed)
        if (!plain && !tuning && (idle.visible || active!=null || control.circling)) {
            Row(Modifier.align(Alignment.TopStart).widthIn(max=640.dp).fillMaxWidth().padding(12.dp),
                horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
                Glyph(Icons.AutoMirrored.Outlined.ArrowBack,"Kembali",space,white){v.back()}
                Row(Modifier.weight(1f).clip(pill).background(space).clickable {browse()}
                    .height(46.dp).padding(horizontal=14.dp),horizontalArrangement=Arrangement.spacedBy(9.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Ic(I.Search,Lime,20)
                    Txt("Cari di Bumi",14,white,bold,lines=1)
                }
                Glyph(I.Layers,"Nama dan penanda",if(labels)Lime else space,if(labels)Deep else white) {labels=!labels}
                Glyph(I.Fullscreen,"Sembunyikan kontrol Bumi",space,white){plain=true}
            }
            if(!short || height>335.dp) {
                Column(Modifier.align(Alignment.TopEnd).padding(top=71.dp,end=12.dp),
                    verticalArrangement=Arrangement.spacedBy(7.dp)){
                    Box(Modifier.size(44.dp).clip(pill).background(space).clickable(onClickLabel="Utara di atas") {
                        free();control.fly(camera.copy(roll=0.0),380)
                    }, contentAlignment=Alignment.Center) {
                        Box(Modifier.graphicsLayer {rotationZ=camera.roll.toFloat()}) {Ic(I.Navigation,Color(0xffff886e),23,"Utara di atas")}
                    }
                    if(zoomKeys) {
                        Glyph(I.Add,"Perbesar Bumi",space,white) {control.zoom(1.2)}
                        Glyph(I.Remove,"Perkecil Bumi",space,white) {control.zoom(-1.2)}
                    }
                }
            }
            if(active==null && !control.circling) {
                Box(Modifier.align(Alignment.CenterStart).padding(start=12.dp)) {
                    Glyph(I.MyLocation,"Lokasi saya di Bumi",if(control.followFix) Lime else space,
                        if(control.followFix) Deep else white) {
                        v.locate { ok ->
                            if(ok) {control.followFix=true;control.gpsRequest++}
                            else v.message="Izinkan lokasi presisi untuk melihat posisi di Bumi"
                        }
                    }
                }
            }
            if(gps!=null) Box(Modifier.align(Alignment.TopStart)
                .padding(start=12.dp,end=74.dp,top=if(short) 110.dp else 148.dp)
                .clip(pill).background(space).clickable(onClickLabel="Matikan indikator GPS di Bumi") {
                    control.followFix=false;control.gpsRequest=0
                }.padding(horizontal=10.dp,vertical=7.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=tight) {
                    Txt(gps.text,11,if(gps.stale)Lime else white,bold,lines=2,mod=Modifier.weight(1f,fill=false))
                    Ic(I.Close,white,17)
                }
            }
            if(control.circling) Column(Modifier.align(Alignment.CenterStart).padding(12.dp),verticalArrangement=tight) {
                if(control.destinationLabel.isNotEmpty()) Tag(control.destinationLabel,white,space)
                Glyph(I.Pause,"Hentikan orbit",space,Lime) { control.halt() }
            }
            if(!short) {
                Row(Modifier.align(Alignment.TopStart).padding(start=14.dp,top=76.dp,end=72.dp)
                    .clip(pill).background(space).clickable {details()}
                    .padding(horizontal=11.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=tight) {
                    Ic(I.Info,ice,15)
                    Txt(source,11,ice,bold,lines=1)
                }
            }
            if(camera.level>=2.5 && (!short || height>325.dp))
                OrbitRuler(camera,control.short,Modifier.align(Alignment.TopStart)
                    .padding(start=14.dp,top=if(short)74.dp else 111.dp))
            Column(Modifier.align(Alignment.BottomCenter).widthIn(max=650.dp).fillMaxWidth()
                .padding(horizontal=12.dp,vertical=if(short)5.dp else 12.dp),
                verticalArrangement=Arrangement.spacedBy(9.dp)){
                if(active!=null && index!=null) {
                    OrbitTripBar(control,index,active,short,routeCover,::details,::endTour)
                } else if(!short){
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                        val picks=remember(atlas){ listOf(3,1,2,5,8,4,14,53).mapNotNull {n->atlas.areas.find { it.id==n }} }
                        for(t in picks) {
                            val selected=t.id==local?.id
                            Row(Modifier.clip(pill).background(if(selected)Lime else space).clickable { choose(t.center) }
                                .heightIn(min=42.dp).padding(horizontal=13.dp),verticalAlignment=Alignment.CenterVertically,
                                horizontalArrangement=Arrangement.spacedBy(5.dp)){
                                Ic(I.Terrain,if(selected)Deep else Lime,16)
                                Txt(t.name.removePrefix("Gunung "),12,if(selected)Deep else white,bold)
                            }
                        }
                    }
                }
                Column(Modifier.fillMaxWidth().clip(jumbo).background(space).padding(horizontal=9.dp,vertical=8.dp)) {
                    if(!short && active==null){
                        Row(Modifier.fillMaxWidth().padding(start=9.dp,end=4.dp,bottom=8.dp,top=4.dp),
                            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=tight){
                            Column(Modifier.weight(1f)){
                                Txt(place,if(close && local==null)14 else 18,white,bold,lines=1)
                                val z=altitude?.takeIf {it.first==point}?.second
                                val sub=when{
                                    routeCover!=null && points.size>=2 -> routeCover.label()
                                    local!=null -> coords(point)+(z?.let { " • "+meters(it) }?:"")
                                    close && point.inAtlas() -> "Di luar citra rinci • Buka peta untuk setapak"
                                    camera.level<1.15 -> "Geser untuk memutar • Cubit untuk zoom"
                                    camera.level>1.15 && !point.inAtlas() -> "Pilih gunung di Indonesia"
                                    else -> "${atlas.areas.size} area detail • Ketuk gunung untuk mendekat"
                                }
                                Txt(sub,11,ice,lines=2)
                            }
                            if(points.size>=2) Glyph(I.Info,"Cakupan citra jalur",rock,Lime){details()}
                            if(point.inAtlas() && close) Glyph(I.AddLocationAlt,"Tandai pusat Bumi",rock,Lime) {save(point)}
                            else if(points.size<2) Glyph(I.HelpOutline,"Panduan globe",rock,Lime){details()}
                        }
                        HorizontalDivider(color=Color(0x2854a3a9))
                        Spacer(Modifier.height(6.dp))
                    }
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(if(narrow)1.dp else 3.dp)) {
                        OrbitAction("Bumi",I.Public,camera.level<1.1){free();control.fly(OrbitCamera(),1120)}
                        OrbitAction("Indonesia",I.Explore,camera.level in 1.1..2.5 && point.inAtlas()){
                            free();control.fly(indonesiaCamera(),850)
                        }
                        if (index!=null) OrbitAction(if(touring)"Rute" else "Tur GPX",if(touring)I.Route else I.PlayArrow){
                            if(touring) {
                                endTour()
                                track()
                            } else {
                                control.halt()
                                touring=true
                                if (player?.stayFree==true) {
                                    if (initialCamera==0) track()
                                } else player?.follow()
                            }
                        }
                        if (!point.inAtlas() || !close) OrbitAction("Gunung",I.Terrain) {browse()}
                        if(point.inAtlas()){
                            OrbitAction("Peta 2D",I.Map){openLayer(false)}
                            OrbitAction("Medan 3D",I.ViewInAr){openLayer(true)}
                        }
                        if(short)OrbitAction("Info",I.Info){ details() }
                    }
                }
            }
        } else if(!tuning) GlyphAtCorner { plain=false;idle.show() }
        if(control.failed) Box(Modifier.align(Alignment.Center).padding(24.dp).background(card,round).padding(14.dp)) {
            Note("Citra belum terbaca. Peta jalur dapat dibuka dari menu Peta.",true)
        }
        }
        if(tuning) OrbitTuning(control) { tuning=false }
        if(search)OrbitSearch(atlas,{search=false},::choose) { chosen->
            endTour()
            id=chosen.id
            search=false
            control.fly(orbitRouteCamera(chosen.points),1120)
        }
        if(tools) EarthTools({ tools=false },{ tools=false;v.push(Screen.ABOUT) }) {
            if(points.size>=2) {
                if(routeCover==null) Sub("Mengukur jalur…")
                else OrbitCoverageDetails(routeCover,::choose)
                if(index!=null) Link("Buka tur GPX"){tools=false;touring=true;player?.follow()}
                Txt("Saat tur diputar, geser untuk melihat sekitar tanpa menjeda. Ketuk bidik untuk mengikuti lagi atau Rute untuk melihat seluruh jalur.",13)
            }
            EarthFavorites(control,atlas,place,{ tools=false;free();tuning=true }) { tools=false;free() }
            if(close && point.inAtlas()) Link("Kelilingi gunung 360°") {
                tools=false;free();control.orbit()
            }
            if(close && point.inAtlas()) Link("Tandai pusat Bumi"){tools=false;save(point)}
            Txt("Geser untuk memutar. Cubit untuk memperbesar dan putar dua jari untuk mengubah arah utara. Ketuk dua kali untuk mendekat. Tekan lama untuk menyiapkan penanda.")
            Txt("Citra global dan Indonesia memakai NASA Blue Marble tahun 2004. Detail Sentinel-2 terbatas pada ${atlas.areas.size} area seluas 11,52 × 11,52 km. Sebagian tertutup awan. Gunakan garis GPX dan peta jalur untuk navigasi.")
            Txt("Bayangan relief memakai elevasi setempat. Cahaya mengikuti pengaturan waktu di Peta dan grafis. Jarak pada skala berlaku di pusat tampilan.")
            Txt("Di pusat tampilan • $source")
            Txt("Contains modified Copernicus Sentinel data 2023–2025",12,muted)
        }
    }
}

@Composable
private fun BoxScope.GlyphAtCorner(click:()->Unit) {
    Box(Modifier.align(Alignment.TopEnd).padding(12.dp)) { Glyph(I.FullscreenExit,"Tampilkan kontrol Bumi",space,white,click=click) }
}
