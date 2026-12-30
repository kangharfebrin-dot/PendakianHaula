package id.haula.trail

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import java.io.*
import kotlinx.coroutines.*
import kotlinx.serialization.*
import kotlinx.serialization.json.*
import net.lingala.zip4j.io.inputstream.ZipInputStream
import net.lingala.zip4j.io.outputstream.ZipOutputStream
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.*

private fun Library.images() =
    (gear.map { it.photo } +
            pins.map { it.photo } +
            hikes.flatMap { it.photos } +
            trails.flatMap { t -> t.pins.map { it.photo } })
        .filter { it.isNotEmpty() }
        .toSet()

private val imageName = Regex("[a-f0-9-]{36}\\.jpg")

@OptIn(ExperimentalSerializationApi::class)
fun Store.archive(out: OutputStream, pass: String) {
    val snapshot = data
    check(snapshot.current == null) { "Akhiri rekaman sebelum mencadangkan." }
    val chars = pass.toCharArray()
    try {
        ZipOutputStream(out, chars).use { zip ->
            fun entry(name: String, fn: () -> Unit) {
                zip.putNextEntry(
                    ZipParameters().apply {
                        fileNameInZip = name
                        if (chars.isNotEmpty()) {
                            isEncryptFiles = true
                            encryptionMethod = EncryptionMethod.AES
                            aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
                        }
                    }
                )
                fn()
                zip.closeEntry()
            }
            entry("haula-v1.json") { codec.encodeToStream(snapshot, zip) }
            snapshot.hikes.forEach { h ->
                val list = runBlocking { points(h.id, true) }
                entry("samples/" + h.id + ".json") { codec.encodeToStream(list, zip) }
            }
            for (img in snapshot.images()) {
                require(img.matches(imageName))
                val file = File(folder, img)
                check(file.exists()) { "Foto untuk cadangan tidak ditemukan." }
                entry("photos/" + img) { file.inputStream().use { it.copyTo(zip) } }
            }
            entry("complete") { zip.write("HAULA1".toByteArray()) }
        }
        editProfile { it.copy(backup = now()) }
    } finally {
        chars.fill(' ')
    }
}

private class LimitStream(src: InputStream, val max: Long) : FilterInputStream(src) {
    var count = 0L

    private fun check(n: Int): Int {
        if (n > 0) count += n
        require(count <= max) { "Ukuran entri melewati batas pemulihan." }
        return n
    }

    override fun close() {}

    override fun read(): Int = super.read().also { if (it >= 0) check(1) }

    override fun read(b: ByteArray, off: Int, len: Int) = check(super.read(b, off, len))
}

@OptIn(ExperimentalSerializationApi::class)
suspend fun Store.restore(input: InputStream, pass: String) {
    val chars = pass.toCharArray()
    val stage = File(ctx.cacheDir, "restore-" + uid()).apply { mkdirs() }
    try {
        var library: Library? = null
        val samples = ArrayList<Sample>()
        val paths = HashSet<String>()
        var finished = false
        var total = 0L
        ZipInputStream(input, chars).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.fileName
                require(!finished && paths.size < 5000 && paths.add(name)) {
                    "Duplikasi atau urutan berkas tidak sah."
                }
                val stream =
                    LimitStream(zip, if (name.startsWith("photos/")) 12_000_000L else 45_000_000L)
                when {
                    name == "haula-v1.json" -> {
                        library = codec.decodeFromStream<Library>(stream)
                        val l = library!!
                        require(
                            l.current == null &&
                                l.profile.mode in intervals.indices &&
                                l.profile.trackingScreen in 0..4
                        )
                        require(l.images().all { it.matches(imageName) })
                        require(l.plans.all { it.people in 1..999 && it.days in 1..365 })
                        require(
                            l.pins.all { it.at.valid() } &&
                                l.trails.all { t ->
                                    t.points.size <= Gpx.LIMIT &&
                                        t.points.all { it.valid() } &&
                                        t.pins.all { it.at.valid() }
                                }
                        )
                        require(
                            l.hikes.all {
                                it.mode in intervals.indices &&
                                    it.id.matches(Regex("[a-f0-9-]{36}"))
                            }
                        )
                    }
                    name.startsWith("samples/") -> {
                        val id = name.removePrefix("samples/").removeSuffix(".json")
                        require(library?.hikes?.any { it.id == id } == true)
                        val chunk = codec.decodeFromStream<List<Sample>>(stream)
                        require(
                            chunk.all { it.hike == id && it.geo().valid() } &&
                                samples.size + chunk.size < 500000
                        )
                        samples.addAll(chunk)
                    }
                    name.startsWith("photos/") -> {
                        val file = name.removePrefix("photos/")
                        require(file.matches(imageName))
                        File(stage, file).outputStream().use { stream.copyTo(it) }
                    }
                    name == "complete" -> finished = stream.readBytes().decodeToString() == "HAULA1"
                    else -> error("Pilih arsip yang dibuat oleh Haula.")
                }
                check(stream.read() == -1)
                total += stream.count
                require(total <= 1024L * 1024 * 1024) { "Arsip terlalu besar" }
            }
        }
        val result = requireNotNull(library) { "Cadangan tidak dikenali" }
        check(finished && result.hikes.all { "samples/${it.id}.json" in paths }) {
            "Arsip tidak lengkap"
        }
        val names = result.images().associateWith { uid() + ".jpg" }
        names.forEach { (old, new) -> File(stage, old).copyTo(File(folder, new)) }
        fun renamed(p: Pin) = p.copy(photo = names[p.photo].orEmpty())
        val updated =
            result.copy(
                gear = result.gear.map { it.copy(photo = names[it.photo].orEmpty()) },
                pins = result.pins.map(::renamed),
                hikes =
                    result.hikes.map { h -> h.copy(photos = h.photos.mapNotNull { names[it] }) },
                trails = result.trails.map { it.copy(pins = it.pins.map(::renamed)) },
            )
        replace(updated, samples)
    } finally {
        chars.fill(' ')
        stage.listFiles()?.forEach { it.delete() }
        stage.delete()
    }
}

@Composable
fun BackupPage() {
    val db = repo
    val v = hub
    val l = lib
    var secure by remember { mutableStateOf(true) }
    var pass by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var restore by remember { mutableStateOf(false) }
    Page("Cadangan lokal") {
        Note(
            "Cadangan mencakup semua data pribadi, foto, stok, GPX, dan titik GPS mentah. Peta bawaan tidak disalin. Simpan arsip di luar HP."
        )
        Panel {
            Item(
                "Cadangan terakhir",
                if (l.profile.backup > 0) dateText(l.profile.backup, "d MMM yyyy, HH:mm")
                else "Belum pernah",
                I.Save,
            )
            Choices(listOf("Cadangkan", "Pulihkan"), if (restore) 1 else 0) {
                restore = it == 1
                pass = ""
                confirm = ""
            }
            SwitchRow("ZIP terenkripsi", secure, "AES 256 melalui Zip4j") {
                secure = it
                pass = ""
                confirm = ""
            }
            if (secure) {
                Field("Kata sandi", pass, password = true) { pass = it }
                if (!restore) Field("Ulangi kata sandi", confirm, password = true) { confirm = it }
                Sub(
                    "Gunakan minimal 8 karakter. Kata sandi tidak disimpan dan tidak dapat dipulihkan."
                )
            } else
                Note(
                    "Lokasi dan catatan pribadi di dalam arsip dapat dibaca siapa saja yang memiliki berkas.",
                    true,
                )
            if (l.current != null)
                Note("Selesaikan rekaman sebelum mencadangkan atau memulihkan.", true)
            if (!restore)
                Action(
                    "Simpan ZIP",
                    I.FileDownload,
                    enabled = l.current == null && (!secure || pass.length >= 8 && pass == confirm),
                ) {
                    val pwd = pass
                    v.export("Haula-" + today() + ".zip") { out -> db.archive(out, pwd) }
                    pass = ""
                    confirm = ""
                }
            else {
                Note(
                    "Pemulihan akan mengganti seluruh data lokal. Cadangkan data saat ini terlebih dahulu.",
                    true,
                )
                Action(
                    "Pilih cadangan Haula",
                    I.Restore,
                    enabled = l.current == null && (!secure || pass.isNotEmpty()),
                ) {
                    val pwd = pass
                    v.afterRestore = { uri ->
                        v.ask(
                            "Ganti semua data?",
                            "Isi lokal akan diganti setelah arsip selesai diperiksa.",
                            "Pulihkan",
                        ) {
                            v.runTask("Memeriksa dan memulihkan…") {
                                withContext(Dispatchers.IO) {
                                    db.ctx.contentResolver.openInputStream(uri)!!.use {
                                        db.restore(it, pwd)
                                    }
                                }
                                v.clearVisits()
                                v.root(Screen.HOME)
                                v.message = "Cadangan berhasil dipulihkan"
                            }
                        }
                    }
                    v.pickBackup()
                    pass = ""
                }
            }
        }
        Action("Ekspor peralatan ke CSV", I.FileDownload, alt = true) {
            v.export("Haula-inventaris.csv") { exportGear(l.gear, it) }
        }
    }
}
