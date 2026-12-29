package id.haula.trail

import android.app.Application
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
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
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
    TERRAIN,
}

data class Destination(
    val page: Screen,
    val id: String = "",
    val extra: String = "",
    val at: Geo? = null,
    val key: String = uid(),
    val proposal: Plan? = null,
)

class Hub(app: Application) : AndroidViewModel(app) {
    val db = app.store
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
    var exportWriter: ((OutputStream) -> Unit)? = null
    var importedFor = ""
    internal var duplicate by mutableStateOf<DuplicateRoute?>(null)

    internal fun finishImport(t: Trail, planId: String, existing: Boolean = false) {
        duplicate = null
        if (!existing) db.save(t)
        db.data.plan(planId)?.let { db.save(it.copy(trail = t.id)) }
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

    fun push(s: Screen, id: String = "", extra: String = "", at: Geo? = null) {
        stack.add(Destination(s, id, extra, at))
    }

    fun root(s: Screen) {
        stack.clear()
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
    private val vm: Hub by viewModels()

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == "TRACK") vm.root(Screen.TRACK)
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
                when (state.profile.theme) {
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
            HaulaTheme(dark, state.profile.theme == 3) {
                CompositionLocalProvider(LocalHub provides vm, LocalLibrary provides state) {
                    FilesAndPermissions()
                    Box(
                        Modifier.fillMaxSize()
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

private val tabs = listOf(Screen.HOME, Screen.MAP, Screen.TRACK, Screen.GEAR, Screen.ME)

@Composable
fun Shell() {
    val vm = hub
    val d = vm.dest
    val snack = remember { SnackbarHostState() }
    val saved = rememberSaveableStateHolder()
    val tracked = remember { mutableSetOf<String>() }
    val entries = vm.stack.map { it.key }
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
                        Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val labels = listOf("Beranda", "Peta", "Rekam", "Peralatan", "Saya")
                        val icons = listOf(I.Home, I.Map, I.Navigation, I.Backpack, I.Person)
                        tabs.forEachIndexed { index, screen ->
                            val on = d.page == screen
                            val center = index == 2
                            Column(
                                Modifier.weight(1f)
                                    .clip(small)
                                    .clickable { if (!on) vm.root(screen) }
                                    .padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Box(
                                    Modifier.size(if (center) 44.dp else 28.dp)
                                        .background(
                                            if (center) Clay else Color.Transparent,
                                            CircleShape,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Ic(
                                        if (center && lib.current != null) I.MyLocation
                                        else icons[index],
                                        if (center) Deep else if (on) accent else muted,
                                        if (center) 25 else 23,
                                    )
                                }
                                Txt(
                                    if (center && lib.current != null) "Aktif" else labels[index],
                                    10,
                                    if (on) accent else muted,
                                    if (on) FontWeight.ExtraBold else FontWeight.SemiBold,
                                )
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
                    translationY = (1f - enter.value) * 10.dp.toPx()
                }) { Content(d) }
            } }
        }
    }
}

@Composable
fun Top(label: String, action: @Composable RowScope.() -> Unit = {}) {
    val v = hub
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Glyph(I.ArrowBack, "Kembali", card) { v.back() }
        Txt(label, 17, ink, FontWeight.ExtraBold, Modifier.weight(1f), lines = 2, spacing = -.3f)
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
