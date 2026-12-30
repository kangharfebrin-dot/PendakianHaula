package id.haula.trail

import android.app.Application
import android.content.Context
import androidx.room.*
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.*
import kotlinx.serialization.json.Json
import org.mapsforge.map.android.graphics.AndroidGraphicFactory

val codec = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

@Entity(primaryKeys = ["kind", "id", "chunk"])
data class Document(val kind: String, val id: String, val chunk: Int, val data: String)

@Serializable
@Entity(indices = [Index(value = ["hike", "seq"])])
data class Sample(
    @PrimaryKey(autoGenerate = true) val seq: Long = 0,
    val hike: String,
    val lat: Double,
    val lon: Double,
    val altitude: Double?,
    val time: Long,
    val accuracy: Double,
    val reason: String = "",
    val start: Boolean = false,
    val rawAltitude: Double? = null,
    val speed: Double? = null,
    val estimated: Boolean = false,
) {
    fun geo() = Geo(lat, lon, altitude, time, start, estimated)
}

@Dao
interface TrailDao {
    @Query("SELECT * FROM Document ORDER BY kind,id,chunk") fun all(): List<Document>

    @Query("DELETE FROM Document WHERE kind=:kind AND id=:id") fun delete(kind: String, id: String)

    @Insert fun add(rows: List<Document>)

    @Query("DELETE FROM Document") fun clear()

    @Insert fun addPoint(point: Sample)

    @Query("SELECT * FROM Sample WHERE hike=:id AND reason='' ORDER BY seq")
    fun accepted(id: String): List<Sample>

    @Query("SELECT * FROM Sample WHERE hike=:id ORDER BY seq") fun samples(id: String): List<Sample>

    @Query("DELETE FROM Sample WHERE hike=:id") fun removePoints(id: String)

    @Query("DELETE FROM Sample") fun clearPoints()
}

@Database(entities = [Document::class, Sample::class], version = 1)
abstract class TrailDb : RoomDatabase() {
    abstract fun dao(): TrailDao
}

private inline fun <reified T> docs(kind: String, id: String, entry: T) =
    codec.encodeToString(entry).chunked(140_000).mapIndexed { n, s -> Document(kind, id, n, s) }

private fun loadLibrary(dao: TrailDao): Library {
    val items =
        dao.all()
            .groupBy { it.kind }
            .mapValues { (_, v) ->
                v.groupBy { it.id }.values.map { it.joinToString("") { part -> part.data } }
            }
    return Library(
        items["profile"]?.firstOrNull()?.let { codec.decodeFromString<Profile>(it) }
            ?: Profile(showPlaces = items.isEmpty()),
        items["gear"].orEmpty().map { codec.decodeFromString<Gear>(it) },
        items["plan"].orEmpty().map { codec.decodeFromString<Plan>(it) },
        items["pin"].orEmpty().map { codec.decodeFromString<Pin>(it) },
        items["hike"].orEmpty().map { codec.decodeFromString<Hike>(it) },
        items["trail"].orEmpty().map { codec.decodeFromString<Trail>(it) },
    )
}

private fun persist(dao: TrailDao, before: Library?, after: Library) {
    if (before?.profile != after.profile) {
        dao.delete("profile", "me")
        dao.add(docs("profile", "me", after.profile))
    }
    fun <T> sync(
        kind: String,
        old: List<T>?,
        fresh: List<T>,
        key: (T) -> String,
        encode: (T) -> List<Document>,
    ) {
        if (old === fresh) return
        val original = old.orEmpty().associateBy(key)
        val current = fresh.associateBy(key)
        for (id in original.keys - current.keys) {
            dao.delete(kind, id)
            if (kind == "hike") dao.removePoints(id)
        }
        for ((id, item) in current) {
            if (original[id] != item) {
                dao.delete(kind, id)
                dao.add(encode(item))
            }
        }
    }
    sync("gear", before?.gear, after.gear, { it.id }) { docs("gear", it.id, it) }
    sync("plan", before?.plans, after.plans, { it.id }) { docs("plan", it.id, it) }
    sync("pin", before?.pins, after.pins, { it.id }) { docs("pin", it.id, it) }
    sync("hike", before?.hikes, after.hikes, { it.id }) { docs("hike", it.id, it) }
    sync("trail", before?.trails, after.trails, { it.id }) { docs("trail", it.id, it) }
}

class Store(val ctx: Context) {
    private val db = Room.databaseBuilder(ctx, TrailDb::class.java, "haula.db").build()
    private val dao = db.dao()
    val state = MutableStateFlow(Library())
    val ready = MutableStateFlow(false)
    val error = MutableStateFlow<String?>(null)
    val data
        get() = state.value

    val folder = File(ctx.filesDir, "images").apply { mkdirs() }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queue = Channel<() -> Unit>(Channel.UNLIMITED)
    private var committed: Library? = null
    val peaks = MutableStateFlow<List<Peak>>(emptyList())
    val places by lazy { Places(ctx) }
    private val summits by lazy { readPeaks(ctx) }
    internal val catalogLabels by lazy { CatalogLabels(summits, places.all) }
    val terrain by lazy { runCatching { Terrain(ctx.assets) }.getOrNull() }
    private val atlas=lazy { runCatching { EarthAtlas(ctx.assets) }.getOrNull() }
    internal val earth get()=atlas.value
    internal fun trimEarth() { if(atlas.isInitialized()) atlas.value?.trim() }
    internal val tail=Breadcrumb(ctx.noBackupFilesDir)
    internal val tailProblem=MutableStateFlow(false)
    val live = MutableStateFlow(Live())
    val recording = MutableStateFlow(false)
    val backtrack = MutableStateFlow<List<Geo>>(emptyList())
    @Volatile private var replacing = false

    init {
        scope.launch {
            try {
                val s = loadLibrary(dao)
                committed = s
                state.value = s
                ready.value = true
                if (s.plans.nextContact()!=null) ctx.scheduleContact(s.plans)
            } catch (e: Exception) {
                error.value = "Gagal membuka data lokal. Data tidak dihapus. " + e.message
                return@launch
            }
            for (task in queue) {
                try {
                    task()
                } catch (e: Exception) {
                    error.value = "Penyimpanan gagal. Periksa ruang kosong. " + e.message
                }
            }
        }
        scope.launch { peaks.value = summits }
    }

    // One ordered writer. Each accepted location and its statistics commit together.
    @Synchronized
    fun change(point: Sample? = null, block: (Library) -> Library) {
        if (!ready.value || replacing) return
        val updated = block(data)
        state.value = updated
        queue
            .trySend {
                val old=committed
                val prev=old?.current
                val active=updated.current
                // A full disk must not let a failed spare write suppress the Room transaction.
                try {
                    if (point!=null && point.reason.isEmpty() && active?.id==point.hike) {
                        tail.append(active,point.geo())
                        tailProblem.value=false
                    }
                    if (prev!=null && (active==null || active.paused && !prev.paused)) tail.flush()
                } catch (_:Exception) { tailProblem.value=true }
                db.runInTransaction {
                    persist(dao, committed, updated)
                    if (point != null) dao.addPoint(point)
                }
                committed = updated
                if (old?.plans !== updated.plans && (old?.plans?.nextContact()!=updated.plans.nextContact() ||
                    old?.plans?.any {it.contactAlerted && !it.contactDone}!=updated.plans.any {it.contactAlerted && !it.contactDone}) &&
                    !ctx.scheduleContact(updated.plans) && updated.plans.nextContact()!=null)
                    error.value="Pengingat kabar belum terjadwal. Periksa pengaturan pengingat."
                if (old!=null && old.hikes.size>updated.hikes.size) {
                    val copy=tail.read()
                    if (copy!=null && updated.hikes.none(copy::belongsTo)) {
                        try {tail.forget();tailProblem.value=false} catch (_:Exception) {tailProblem.value=true}
                    }
                }
            }
            .getOrThrow()
    }

    fun save(g: Gear) = change { it.copy(gear = it.gear.filterNot { old -> old.id == g.id } + g) }

    fun save(t: Trail) = change {
        it.copy(trails = it.trails.filterNot { old -> old.id == t.id } + t)
    }

    fun save(p: Plan) = change { it.copy(plans = it.plans.filterNot { old -> old.id == p.id } + p) }

    fun save(pin: Pin) = change {
        it.copy(pins = it.pins.filterNot { old -> old.id == pin.id } + pin)
    }

    fun save(h: Hike) = change { it.copy(hikes = it.hikes.filterNot { old -> old.id == h.id } + h) }

    fun editProfile(fn: (Profile) -> Profile) = change { it.copy(profile = fn(it.profile)) }

    fun updateHike(id: String, point: Sample? = null, fn: (Hike) -> Hike) =
        change(point) { lib ->
            lib.copy(hikes = lib.hikes.map { if (it.id == id) fn(it) else it })
        }

    fun applyStock(h: Hike) = change { lib ->
        if (lib.hikes.none { it.id == h.id && it.done && !it.stockApplied } ||
            h.consumed.any { (id, qty) -> qty > 0 && lib.gear.find { it.id == id }?.let { h.stockDebit(it) } == null }
        ) lib
        else
            lib.copy(
                hikes = lib.hikes.map { if (it.id == h.id) h.copy(stockApplied = true) else it },
                gear =
                    lib.gear.map { g ->
                        val qty = h.stockDebit(g) ?: 0.0
                        if (g.consumable && qty > 0)
                            g.copy(stock = (g.stock - qty).coerceAtLeast(0.0))
                        else g
                    },
            )
    }

    suspend fun flush() {
        val wait = CompletableDeferred<Unit>()
        check(ready.value)
        queue.send { wait.complete(Unit) }
        wait.await()
    }

    suspend fun points(id: String, raw: Boolean = false) =
        withContext(Dispatchers.IO) {
            flush()
            if (raw) dao.samples(id) else dao.accepted(id)
        }

    suspend fun path(id: String) = points(id).map { it.geo() }

    suspend fun replace(newData: Library, points: List<Sample>) =
        withContext(Dispatchers.IO) {
            synchronized(this@Store) {
                check(ready.value && !replacing && data.current == null) {
                    "Akhiri rekaman sebelum memulihkan data"
                }
                replacing = true
            }
            try {
                flush()
                db.runInTransaction {
                    dao.clearPoints()
                    dao.clear()
                    persist(dao, null, newData)
                    points.forEach { dao.addPoint(it.copy(seq = 0)) }
                }
                try { tail.forget();tailProblem.value=false } catch (_:Exception) {tailProblem.value=true}
                committed = newData
                state.value = newData
                ctx.scheduleContact(newData.plans)
            } finally {
                replacing = false
            }
        }
}

class HaulaApp : Application() {
    internal val baseTiles = TileBackdrop()

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        baseTiles.clear()
        if (storeHolder.isInitialized()) storeHolder.value.trimEarth()
    }

    private val storeHolder=lazy { Store(this) }
    val store by storeHolder

    override fun onCreate() {
        super.onCreate()
        // Start north-up and expand only on rotation. A square buffer can require >60 tiles on
        // a tall phone, including many invisible tiles that displace visible ones.
        org.mapsforge.core.util.Parameters.SQUARE_FRAME_BUFFER = false
        org.mapsforge.core.util.Parameters.NUMBER_OF_THREADS =
            Runtime.getRuntime().availableProcessors().coerceIn(1, 3)
        AndroidGraphicFactory.createInstance(this)
    }
}

val Context.store
    get() = (applicationContext as HaulaApp).store
