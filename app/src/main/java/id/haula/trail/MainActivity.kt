package id.haula.trail

import android.app.Application
import androidx.core.content.edit
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.activity.viewModels
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.core.view.WindowCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import java.io.OutputStream
import kotlinx.coroutines.*

enum class Screen {
    SAFETY, ALERTS, LOADOUT, REPLAY, VISITED,
    HOME,
    MAP,
    TRACK,
    GEAR,
    ME,
    PLANS,
    EDIT_PLAN,
    PLAN,
    PACK,
    KIT,
    COSTS,
    FOOD,
    GEAR_FORM,
    GEAR_ITEM,
    ANALYSIS,
    PEAKS,
    PEAK,
    ROUTES,
    ROUTE,
    EXPLORE,
    FIELD,
    PIN,
    PINS,
    HISTORY,
    REPORT,
    JOURNAL,
    STATS,
    SETTINGS,
    BACKUP,
    DEVICE,
    ABOUT,
    PREP,
    EDIT_ROUTE,
    TERRAIN, FINDER, FIELD_OPTIONS, ORIENT, DRILL, EARTH_VIEW, GRAPHICS,
}

data class Destination(
    val page: Screen,
    val id: String = "",
    val extra: String = "",
    val at: Geo? = null,
    val key: String = uid(),
    val proposal: Plan? = null,
    val routeCursor: Double? = null,
    val tool: String = "",
    val viewAngle:Double?=null,
    val viewSpan:Double?=null,
    val viewPitch:Double?=null,
    val tourRate:Int?=null,
    val backward:Boolean=false,
    val looping:Boolean=false,
    val pauseAtPost:Boolean=false,
) {
    // Shared only by views opened from the same tour. Never retain an Android View.
    internal var transfer:TourTransfer?=null
    internal var arrival:SceneCarry?=null
    // Consumed only on the next explicit view change. Back, configuration
    // changes and OS restore must not start a tour that was paused.
    internal var continueTour:Boolean?=null
}

class Hub(app: Application) : AndroidViewModel(app) {
    val db = app.store
    internal var meter by mutableStateOf<RenderMeter?>(null)
    var expandedMap by mutableStateOf(false)
    var touchLocked by mutableStateOf(false)
    val stack = mutableStateListOf(Destination(Screen.HOME))
    val dest
        get() = stack.last()

    var busy by mutableStateOf("")
    var message by mutableStateOf("")
    var confirm by mutableStateOf<Prompt?>(null)
    internal var draft = Sketch()
    var mapCenter = Geo(-2.8, 118.0)
    var mapZoom = 4
    internal val views=MapVisitHistory()
    internal var nationalCamera:MapPlane?=readViewport(app)
        private set
    internal var viewportSession=0
        private set
    internal fun rememberViewport(session:Int,p:MapPlane) {
        if (session!=viewportSession || !p.center.valid()) return
        mapCenter=Geo(p.center.lat,p.center.lon)
        mapZoom=p.level
        if (nationalCamera!=p) {
            nationalCamera=p.copy(center=mapCenter)
            saveViewport(db.ctx,p)
        }
    }
    private val tabEntries=mutableMapOf<Screen,Destination>()
    internal fun switchTab(s:Screen) {
        if (stack.size==1 && dest.page in tabs) tabEntries[dest.page]=dest
        val page=tabEntries.getOrPut(s){ Destination(s) }
        stack.clear()
        stack.add(page)
    }
    internal fun tabKeys()=tabEntries.values.map { it.key }
    internal fun clearVisits() {
        views.clear(); nationalCamera=null; tabEntries.clear()
        viewportSession++
        saveViewport(db.ctx,null)
        mapCenter=Geo(-2.8,118.0); mapZoom=4
        db.ctx.getSharedPreferences("tourPositions",0).edit { clear() }
    }

    internal fun changeView(page:Screen, id:String, at:Geo, label:String,
                            angle:Double,span:Double?,player:RoutePlayer?=null,pitch:Double?=null,
                            arrival:SceneCarry?=null) {
        val follow=player?.takeIf { it.playing }?.following
        player?.stop()
        val transfer=player?.let {
            (dest.transfer ?: TourTransfer().also { dest.transfer=it }).apply { capture(it) }
        }
        stack.add(Destination(page,id,label,at,routeCursor=player?.head?.value?.index,
            viewAngle=if(db.data.profile.field.graphics.keepNorth) 0.0 else signedAngle(angle),viewSpan=span,viewPitch=pitch,tourRate=player?.rate,backward=player?.reverse==true,
            looping=player?.loop==true,pauseAtPost=player?.autoPause==true).also { it.transfer=transfer; it.arrival=arrival; it.continueTour=follow })
    }
    var exportWriter: ((OutputStream) -> Unit)? = null
    var importedFor = ""
    internal var duplicate by mutableStateOf<DuplicateRoute?>(null)

    internal fun finishImport(t: Trail, planId: String, existing: Boolean = false) {
        duplicate = null
        if (!existing) db.save(t)
        db.data.plan(planId)?.let { db.save(it.primary(t.id)) }
        push(Screen.ROUTE, t.id)
        message = if (existing) "Jalur lama dipilih" else "GPX disimpan di perangkat"
    }
    var afterPhoto: ((String) -> Unit)? = null
    var afterRestore: ((Uri) -> Unit)? = null
    var permissionResult: ((Boolean) -> Unit)? = null
    lateinit var pickGpx: () -> Unit
    lateinit var pickPhoto: () -> Unit
    lateinit var pickBackup: () -> Unit
    lateinit var makeFile: (String) -> Unit
    lateinit var locationPermission: () -> Unit

    fun push(s: Screen, id: String = "", extra: String = "", at: Geo? = null, routeCursor: Double? = null) {
        stack.add(Destination(s, id, extra, at, routeCursor = routeCursor))
    }

    fun root(s: Screen) {
        stack.clear()
        tabEntries.remove(s)
        stack.add(Destination(s))
    }

    fun replace(s: Screen, id: String = "", extra: String = "", at: Geo? = null) {
        stack[stack.lastIndex] = Destination(s, id, extra, at)
    }

    fun back() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
        else if (dest.page != Screen.HOME) root(Screen.HOME)
    }

    fun ask(title: String, info: String, ok: String = "Hapus", action: () -> Unit) {
        confirm = Prompt(title, info, ok, action)
    }

    fun runTask(label: String, block: suspend () -> Unit) {
        if (busy.isNotEmpty()) return
        viewModelScope.launch {
            busy = label
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = e.message?.take(240) ?: "Proses gagal. Coba lagi."
            } finally {
                busy = ""
            }
        }
    }

    fun importRoute(plan: String = "") {
        importedFor = plan
        pickGpx()
    }

    fun export(name: String, writer: (OutputStream) -> Unit) {
        exportWriter = writer
        makeFile(name.replace(Regex("[^A-Za-z0-9_. -]"), "_"))
    }

    fun image(save: (String) -> Unit) {
        afterPhoto = save
        pickPhoto()
    }

    fun locate(callback: (Boolean) -> Unit) {
        if (db.ctx.precise()) callback(true)
        else {
            permissionResult = callback
            locationPermission()
        }
    }
}

data class Prompt(val title: String, val message: String, val action: String, val run: () -> Unit)

val LocalHub = staticCompositionLocalOf<Hub> { error("Haula belum siap") }
val LocalLibrary = compositionLocalOf { Library() }
val hub
    @Composable get() = LocalHub.current
val lib
    @Composable get() = LocalLibrary.current
val repo
    @Composable get() = hub.db

class MainActivity : ComponentActivity() {
    // Use the same Application as the recording service and notification receivers.
    private val vm: Hub by viewModels {
        androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory(application)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == "TRACK") vm.root(Screen.TRACK)
        if (intent.action==CONTACT_DUE) vm.root(Screen.HOME)
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        enableEdgeToEdge()
        if (b == null && intent?.action == "TRACK") vm.root(Screen.TRACK)
        setContent {
            val state by vm.db.state.collectAsStateWithLifecycle()
            val ready by vm.db.ready.collectAsStateWithLifecycle()
            val error by vm.db.error.collectAsStateWithLifecycle()
            val dark =
                state.profile.field.red || when (state.profile.theme) {
                    1 -> false
                    2, 3 -> true
                    else -> isSystemInDarkTheme()
                }
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            HaulaTheme(dark, state.profile.theme == 3,state.profile.field.graphics.outdoor) {
                CompositionLocalProvider(LocalHub provides vm, LocalLibrary provides state) {
                    FilesAndPermissions()
                    Box(
                        Modifier.fillMaxSize().redDisplay(state.profile.field.red)
                            .background(MaterialTheme.colorScheme.background)
                            .safeDrawingPadding()
                    ) {
                        if (ready) Shell()
                        else CircularProgressIndicator(Modifier.align(Alignment.Center))
                        if (vm.busy.isNotBlank())
                            AlertDialog(
                                onDismissRequest = {},
                                confirmButton = {},
                                text = {
                                    Column(verticalArrangement = gap) {
                                        LinearProgressIndicator(Modifier.fillMaxWidth())
                                        Txt(vm.busy)
                                    }
                                },
                            )
                        val p = vm.confirm
                        if (p != null)
                            Confirm(p.title, p.message, p.action, { vm.confirm = null }, p.run)
                        if (error != null)
                            AlertDialog(
                                onDismissRequest = {},
                                title = { Title("Perhatian") },
                                text = { Txt(error!!) },
                                confirmButton = { Link("Mengerti") { vm.db.error.value = null } },
                            )
                    }
                }
            }
        }
    }
}

@Composable
private fun FilesAndPermissions() {
    val vm = hub
    val db = repo
    val ctx = LocalContext.current
    val resolver = ctx.contentResolver
    vm.duplicate?.let { DuplicateDialog(it) }
    val load =
        rememberLauncherForActivityResult(OpenDocument()) { uri ->
            if (uri != null)
                vm.runTask("Membaca segmen, waypoint, dan ketinggian…") {
                    val t =
                        withContext(Dispatchers.IO) {
                            val name =
                                resolver
                                    .query(
                                        uri,
                                        arrayOf(OpenableColumns.DISPLAY_NAME),
                                        null,
                                        null,
                                        null,
                                    )
                                    ?.use {
                                        if (it.moveToFirst())
                                            it.getString(0)?.substringBeforeLast('.')
                                        else null
                                    }
                            resolver.openInputStream(uri)!!.use {
                                Gpx.read(it, name ?: "Rute GPX") { p -> db.terrain?.elevation(p) }
                            }
                        }
                    val routes = db.data.trails
                    val existing = withContext(Dispatchers.Default) { routes.firstOrNull { t.sameGeometry(it) } }
                    if (existing != null) vm.duplicate = DuplicateRoute(t,existing,vm.importedFor)
                    else vm.finishImport(t,vm.importedFor)
                }
        }
    val save =
        rememberLauncherForActivityResult(CreateDocument("application/octet-stream")) { uri ->
            val writer = vm.exportWriter
            vm.exportWriter = null
            if (uri != null && writer != null)
                vm.runTask("Menyimpan berkas…") {
                    db.flush()
                    withContext(Dispatchers.IO) {
                        resolver.openOutputStream(uri, "wt")!!.use(writer)
                    }
                    vm.message = "Berkas tersimpan"
                }
        }
    val photo =
        rememberLauncherForActivityResult(GetContent()) { uri ->
            val cb = vm.afterPhoto
            vm.afterPhoto = null
            if (uri != null && cb != null)
                vm.runTask("Menyiapkan foto lokal…") {
                    cb(withContext(Dispatchers.IO) { db.saveImage(uri) })
                }
        }
    val restore =
        rememberLauncherForActivityResult(OpenDocument()) { uri ->
            val cb = vm.afterRestore
            vm.afterRestore = null
            if (uri != null) cb?.invoke(uri)
        }
    val loc =
        rememberLauncherForActivityResult(RequestMultiplePermissions()) {
            vm.permissionResult?.invoke(ctx.precise())
            vm.permissionResult = null
        }
    SideEffect {
        vm.pickGpx = { load.launch(arrayOf("*/*")) }
        vm.makeFile = { save.launch(it) }
        vm.pickPhoto = { photo.launch("image/*") }
        vm.pickBackup = { restore.launch(arrayOf("*/*")) }
        vm.locationPermission = {
            loc.launch(
                arrayOf(
                    android.Manifest.permission.ACCESS_COARSE_LOCATION,
                    android.Manifest.permission.ACCESS_FINE_LOCATION,
                )
            )
        }
    }
}

internal val tabTones = linkedMapOf(
    Screen.HOME to TrailTone.Travel, Screen.MAP to TrailTone.Water, Screen.TRACK to TrailTone.Safety,
    Screen.GEAR to TrailTone.Climb, Screen.ME to TrailTone.Time,
)
private val tabs = tabTones.keys

@Composable
fun Shell() {
    val vm = hub
    val d = vm.dest
    val meter = vm.meter
    LaunchedEffect(meter,meter?.until) {
        if (meter != null && meter.running) {
            delay((meter.until - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0))
            meter.stop()
        }
    }
    val snack = remember { SnackbarHostState() }
    val saved = rememberSaveableStateHolder()
    val tracked = remember { mutableSetOf<String>() }
    val entries = vm.stack.map { it.key } + vm.tabKeys()
    LaunchedEffect(entries) {
        val gone = tracked - entries.toSet()
        gone.forEach { saved.removeState(it) }
        tracked.clear()
        tracked.addAll(entries)
    }
    val inTab = d.page in tabs && vm.stack.size == 1
    BackHandler(vm.stack.size > 1 || d.page != Screen.HOME) { vm.back() }
    LaunchedEffect(vm.message) {
        if (vm.message != "") {
            snack.currentSnackbarData?.dismiss()
            snack.showSnackbar(vm.message, duration = SnackbarDuration.Short)
            vm.message = ""
        }
    }
    Scaffold(
        snackbarHost = { SnackbarHost(snack) },
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (inTab && !vm.expandedMap && !vm.touchLocked)
                Surface(color = card, shadowElevation = 6.dp) {
                    Row(
                        Modifier.fillMaxWidth().selectableGroup().padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val labels = listOf("Beranda", "Peta", "Rekam", "Peralatan", "Saya")
                        val icons = listOf(I.Home, I.Map, I.Navigation, I.Backpack, I.Person)
                        tabs.forEachIndexed { index, screen ->
                            val on = d.page == screen
                            val active = screen == Screen.TRACK && lib.current != null
                            val tone = tabTones.getValue(screen)
                            val dark = card.luminance() < .4f
                            val color = tone.text(dark)
                            val background by androidx.compose.animation.animateColorAsState(
                                if (on) tone.base(dark) else card,
                                androidx.compose.animation.core.tween(155), label = "Menu aktif",
                            )
                            Column(
                                Modifier.weight(1f).padding(horizontal = 1.dp).clip(small)
                                    .background(background)
                                    .selectable(selected = on, role = Role.Tab) { if (!on) vm.switchTab(screen) }
                                    .heightIn(min = 58.dp).padding(vertical = 5.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                            ) {
                                val scale by androidx.compose.animation.core.animateFloatAsState(
                                    if (on) 1.08f else 1f, androidx.compose.animation.core.tween(180), label="Ikon pilihan")
                                Box(Modifier.graphicsLayer { scaleX=scale;scaleY=scale }.size(38.dp,28.dp)
                                    .background(if (on || active) color else Color.Transparent, pill),
                                    contentAlignment = Alignment.Center) {
                                    Ic(if (active) I.MyLocation else icons[index],
                                        if (on || active) tone.base(dark) else muted, if (on) 21 else 23)
                                }
                                Txt(if (active) "Aktif" else labels[index], if (LocalDensity.current.fontScale>1.12f) 10 else 11,
                                    if (on || active) color else muted,
                                    if (on) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    align = TextAlign.Center)
                            }
                        }
                    }
                }
        },
    ) { inner ->
        Box(Modifier.fillMaxSize().padding(inner)) {
            saved.SaveableStateProvider(d.key) { key(d.key) {
                val enter = remember { androidx.compose.animation.core.Animatable(0f) }
                LaunchedEffect(Unit) { enter.animateTo(1f, androidx.compose.animation.core.tween(175)) }
                Box(Modifier.fillMaxSize().graphicsLayer {
                    translationY = (1f - enter.value) * (if (inTab) 4.dp else 9.dp).toPx()
                }) { Content(d) }
            } }
        }
    }
}

@Composable
fun Top(label: String, action: @Composable RowScope.() -> Unit = {}) {
    val v = hub
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Glyph(I.ArrowBack, "Kembali", card) { v.back() }
        Txt(label, 18, ink, FontWeight.ExtraBold, Modifier.weight(1f).semantics { heading() }, lines = 2, spacing = -.3f)
        action()
    }
}

@Composable
fun Page(
    label: String = "",
    action: @Composable RowScope.() -> Unit = {},
    body: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().imePadding()) {
        if (label != "") Top(label, action)
        Column(
            Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(top = if (label.isBlank()) 18.dp else 6.dp, bottom = 30.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = body,
        )
    }
}
