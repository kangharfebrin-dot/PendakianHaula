package id.haula.trail

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import kotlin.math.*

internal data class EarthFavorite(val name:String,val camera:OrbitCamera) {
    fun line()=camera.run {
        listOf(lat,lon,level,roll,pitch).joinToString("|")+"|"+name.replace('\n',' ').replace('\r',' ').trim().take(54)
    }
    companion object {
        fun parse(text:String):EarthFavorite? {
            val parts=text.split('|',limit=6)
            if(parts.size!=6 || parts[5].isBlank()) return null
            val p=DoubleArray(5) { i->parts[i].toDoubleOrNull() ?: Double.NaN }
            if(p[0] !in -90.0..90.0 || p[1] !in -180.0..180.0 || p[2] !in 0.0..14.0 ||
                p[3] !in -180.0..180.0 || p[4] !in 0.0..56.0) return null
            return EarthFavorite(parts[5].take(54),OrbitCamera(p[0],p[1],p[2],p[3],p[4]))
        }
    }
}

/** In the same window as the globe. Let the keyboard resize the editor
 * once, without measuring an input field inside a nested platform dialog. */
@Composable
internal fun EarthTools(close:()->Unit,credits:()->Unit,body:@Composable ColumnScope.()->Unit) {
    androidx.activity.compose.BackHandler(onBack=close)
    Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().imePadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=6.dp),
                verticalAlignment=Alignment.CenterVertically) {
                Title("Jelajahi Bumi",Modifier.weight(1f))
                Glyph(I.Close,"Tutup alat Bumi",click=close)
            }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal=16.dp,vertical=6.dp),verticalArrangement=gap,content=body)
            HorizontalDivider()
            Row(Modifier.fillMaxWidth().padding(horizontal=14.dp),horizontalArrangement=Arrangement.SpaceBetween) {
                Link("Sumber data",click=credits)
                Link("Mengerti",click=close)
            }
        }
    }
}

@Composable
internal fun EarthFavorites(control:OrbitControl,atlas:EarthAtlas,place:String,
    adjust:()->Unit,close:()->Unit) {
    val ctx=LocalContext.current
    val local=remember { ctx.getSharedPreferences("tourPositions",0) }
    var views by remember { mutableStateOf(local.getString("earthSaved",null).orEmpty().lines()
        .mapNotNull { EarthFavorite.parse(it) }.take(40)) }
    var selected by remember { mutableStateOf<List<EarthTile>>(emptyList()) }
    var name by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<EarthFavorite?>(null) }
    var chooser by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf("") }
    var all by remember { mutableStateOf(false) }
    val seen=control.drawn ?: control.pose
    val v=hub
    fun save(next:List<EarthFavorite>) {
        views=next
        local.edit { putString("earthSaved",next.joinToString("\n") { it.line() }) }
    }
    Link("Atur jarak dan kemiringan kamera",click=adjust)
    SwitchRow("Relief di atas citra",control.photoRelief,"Perjelas bentuk lereng gunung ketika kamera berhenti.") {
        control.photoRelief=it
    }
    if(name==null) Link("Simpan sudut pandang • "+views.size+"/40") {
        if(views.size>=40) v.message="Hapus satu sudut pandang lebih dahulu."
        else name=place.take(54)
    } else {
        Field("Nama sudut pandang",name.orEmpty()) { name=it.take(54) }
        Row(horizontalArrangement=gap) {
            Link("Batal") { name=null }
            Link("Simpan") {
                val label=name?.trim().orEmpty()
                if(label.isNotEmpty()) {
                    val entry=EarthFavorite(label,seen)
                    save(listOf(entry)+(views-entry))
                    name=null
                }
            }
        }
    }
    if(views.isNotEmpty()) {
        Link(if(all)"Lipat favorit" else "Buka favorit • "+views.size) { all=!all }
        if(all) for(entry in views) Row(verticalAlignment=Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Link(entry.name) { close();control.fly(entry.camera,900) } }
            Glyph(I.Delete,"Hapus "+entry.name,soft) {
                removing=entry
            }
        }
    }
    removing?.let { entry->
        Sub("Hapus sudut pandang “"+entry.name+"”?")
        Row(horizontalArrangement=gap) {
            Link("Batal") { removing=null }
            Link("Hapus",bad) { save(views-entry);removing=null }
        }
    }
    val list=remember(atlas) { atlas.areas.sortedBy { it.name } }
    Line()
    Cap("Tur beberapa gunung")
    if(selected.size<8) Link(if(chooser)"Tutup daftar" else "Tambah gunung • "+selected.size+"/8") {
        chooser=!chooser
        filter=""
    }
    if(chooser && selected.size<8) {
        Field("Cari gunung",filter) { filter=it }
        val matches=list.filter { it !in selected && it.name.contains(filter,true) }
        if(matches.isEmpty()) Sub("Tidak ada gunung yang cocok.")
        else Column(Modifier.fillMaxWidth().heightIn(max=210.dp).verticalScroll(rememberScrollState())) {
            for(area in matches) Link(area.name) {
                selected=selected+area
                chooser=false
                filter=""
            }
        }
    }
    if(selected.isNotEmpty()) {
        Sub(selected.joinToString("  →  ") { it.name })
        Row(horizontalArrangement=tight) {
            Link("Hapus terakhir") { selected=selected.dropLast(1) }
            if(selected.size>=2) Link("Terbang") { close();control.visit(selected) }
        }
    }
    Link("Tur tiga gunung terdekat") {
        val nearest=atlas.areas.sortedBy { distance(it.center,seen.center) }.take(3)
        close();control.visit(nearest)
    }
}

@Composable
internal fun BoxScope.OrbitTuning(control:OrbitControl,dismiss:()->Unit) {
    val pose=control.pose
    Column(Modifier.align(Alignment.BottomCenter).widthIn(max=530.dp).fillMaxWidth()
        .navigationBarsPadding().padding(12.dp).background(card,round).padding(14.dp)) {
        Txt("Tinggi kamera virtual • "+num(pose.heightKm,1)+" km",15,ink,bold)
        Slider(pose.level.toFloat(),{control.adjust(it.toDouble())},valueRange=0f..14f)
        Sub("Kemiringan "+num(pose.lean,0)+"° • aktif saat mendekat")
        Slider(pose.pitch.toFloat(),{control.adjust(pitch=it.toDouble())},valueRange=0f..56f)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            Link("Tegak") { control.adjust(pitch=0.0) }
            Link("Orbit 360°") { dismiss();control.orbit() }
            Link("Selesai",click=dismiss)
        }
    }
}
