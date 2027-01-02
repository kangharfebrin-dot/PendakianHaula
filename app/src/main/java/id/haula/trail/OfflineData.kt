package id.haula.trail

import android.content.Context
import android.content.res.AssetManager
import android.os.ParcelFileDescriptor
import java.io.*
import java.nio.ByteBuffer
import java.nio.MappedByteBuffer
import java.nio.channels.*
import java.util.zip.InflaterInputStream
import kotlin.math.floor

// All reads are relative to the APK entry. Map pages are decoded only on demand.
class AssetSlice internal constructor(
    private val file: FileChannel,
    private val offset: Long = 0L,
    private val storedLength: Long = file.size() - offset,
) : FileChannel() {
    private constructor(entry: Entry) : this(entry.channel, entry.start, entry.size)
    constructor(assets: AssetManager, name: String) : this(openEntry(assets, name))

    private class Entry(val channel: FileChannel, val start: Long, val size: Long)

    companion object {
        private fun openEntry(assets: AssetManager, name: String) = assets.openFd(name).use { afd ->
            val input = ParcelFileDescriptor.AutoCloseInputStream(
                ParcelFileDescriptor.dup(afd.fileDescriptor)
            )
            Entry(input.channel, afd.startOffset, afd.length)
        }
    }

    private val pages = try {
        require(offset >= 0 && storedLength >= 0 && storedLength <= file.size() - offset)
        MapPages.open(storedLength, ::readStored)
    } catch (e: Exception) {
        file.close()
        throw e
    }
    private val length = pages?.logicalSize ?: storedLength
    private var pos = 0L

    private fun readStored(at: Long, dst: ByteBuffer) {
        if (at < 0 || at > storedLength - dst.remaining()) throw EOFException("Aset terpotong")
        var cursor = offset + at
        while (dst.hasRemaining()) {
            val n = file.read(dst, cursor)
            if (n <= 0) throw EOFException("Aset tidak terbaca")
            cursor += n
        }
    }

    override fun size() = length

    @Synchronized override fun position() = pos

    @Synchronized
    override fun position(newPosition: Long): FileChannel {
        require(newPosition >= 0)
        pos = newPosition
        return this
    }

    @Synchronized
    override fun read(dst: ByteBuffer): Int {
        val n = read(dst, pos)
        if (n > 0) pos += n
        return n
    }

    override fun read(dst: ByteBuffer, at: Long): Int {
        if (!isOpen) throw ClosedChannelException()
        require(at >= 0)
        if (!dst.hasRemaining()) return 0
        if (at >= length) return -1
        val limit = dst.limit()
        val max = minOf(dst.remaining().toLong(), length - at).toInt()
        dst.limit(dst.position() + max)
        try {
            if (pages != null) pages.read(dst, at, max) else readStored(at, dst)
        } finally {
            dst.limit(limit)
        }
        return max
    }

    override fun read(dsts: Array<out ByteBuffer>, offset: Int, length: Int): Long {
        var total = 0L
        for (i in offset until offset + length) {
            val n = read(dsts[i])
            if (n < 0) return if (total == 0L) -1L else total
            total += n
        }
        return total
    }

    fun bytes(at: Long, size: Int): ByteArray {
        require(size >= 0 && size <= 1024 * 1024)
        val data = ByteArray(size)
        check(read(ByteBuffer.wrap(data), at) == size)
        return data
    }

    override fun implCloseChannel() {
        try {
            pages?.close()
        } finally {
            file.close()
        }
    }

    override fun map(mode: MapMode, position: Long, size: Long): MappedByteBuffer =
        throw UnsupportedOperationException()

    override fun transferTo(position: Long, count: Long, target: WritableByteChannel): Long =
        throw UnsupportedOperationException()

    override fun transferFrom(src: ReadableByteChannel, position: Long, count: Long): Long =
        throw NonWritableChannelException()

    override fun write(src: ByteBuffer): Int = throw NonWritableChannelException()

    override fun write(src: ByteBuffer, position: Long): Int = throw NonWritableChannelException()

    override fun write(srcs: Array<out ByteBuffer>, offset: Int, length: Int): Long =
        throw NonWritableChannelException()

    override fun force(metaData: Boolean) {}

    override fun truncate(size: Long): FileChannel = throw NonWritableChannelException()

    override fun lock(position: Long, size: Long, shared: Boolean): FileLock =
        throw UnsupportedOperationException()

    override fun tryLock(position: Long, size: Long, shared: Boolean): FileLock =
        throw UnsupportedOperationException()
}

class Terrain internal constructor(private val src: AssetSlice, internal val corridors: CorridorGrid? = null) : Closeable {
    constructor(assets: AssetManager) : this(AssetSlice(assets, "terrain.bin"),
        try { CorridorGrid(AssetSlice(assets,"corridors.bin")) } catch (_: Exception) { null })
    private val predicted: Boolean
    private val grid: TerrainGrid?
    override fun close() { try { src.close() } finally { corridors?.close() } }
    private class Page(val heights: ShortArray, val step: Int = 1, val mask: ByteArray? = null) {
        fun predicted(x: Int,y: Int): Boolean {
            if (mask == null || (x == 255 || x%step == 0) && (y == 255 || y%step == 0)) return false
            val i = y*256+x
            return (mask[i ushr 3].toInt() and (1 shl (i and 7))) == 0
        }
    }
    private val index = HashMap<Int, Pair<Int, Int>>()
    private val cache =
        object : LinkedHashMap<Int, Page>(24, .75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Page>?) =
                size > 28
        }

    init {
        val header = ByteBuffer.wrap(src.bytes(0, 8))
        val format = header.int
        grid = when (format) {
            0x48444533 -> TerrainGrid()
            0x48444534 -> TerrainGrid(compact = true)
            else -> null
        }
        predicted = when (format) {
            0x4844454d -> false // HDEM
            0x48444532 -> true  // HDE2
            0x48444533, 0x48444534 -> false // HDE3/HDE4 share the same samples and lattice.
            else -> throw IOException("Header elevasi tidak valid")
        }
        val size = header.int
        check(size in 1..87000)
        val entries = ByteBuffer.wrap(src.bytes(8, size * 12))
        var end = 8 + size * 12
        repeat(size) {
            val id = entries.int
            val start = entries.int
            val bytes = entries.int
            check(start == end && bytes in 1..1048576 && start.toLong() + bytes <= src.size())
            check(index.put(id, start to bytes) == null)
            end += bytes
        }
        check(end.toLong() == src.size())
    }

    val count
        get() = index.size

    private fun key(z: Int, x: Int, y: Int) = (z shl 26) + (x shl 13) + y

    fun has(z: Int, x: Int, y: Int) = index.containsKey(key(z, x, y))

    @Synchronized
    fun tile(z: Int, x: Int, y: Int): ShortArray? {
        val id = key(z, x, y)
        cache[id]?.let { return it.heights }
        val (start, length) = index[id] ?: return null
        if (grid != null) {
            val bytes = src.bytes(start.toLong(), length)
            val heights = grid.decode(bytes)
            val step = bytes[0].toInt()
            cache[id] = Page(heights,step,grid.mask(step))
            return heights
        }
        val raw = ByteArray(131072)
        DataInputStream(InflaterInputStream(src.bytes(start.toLong(), length).inputStream())).use {
            it.readFully(raw)
        }
        val heights = ShortArray(65536)
        val previous = if (predicted) IntArray(256) else null
        var v = 0
        for (i in heights.indices) {
            val column = i and 255
            if (column == 0) v = 0
            val bits = (raw[i].toInt() and 255) or ((raw[i + 65536].toInt() and 255) shl 8)
            if (previous == null) v += bits.toShort().toInt()
            else {
                // The first sample of each row is an absolute height in HDEM.
                // Its vertical residual follows the same rule as the other columns.
                previous[column] += (bits ushr 1) xor -(bits and 1)
                v += previous[column]
            }
            heights[i] = v.toShort()
        }
        cache[id] = Page(heights)
        return heights
    }

    /** Report the provenance of the four HDE samples actually surrounding a
     * point, including reads crossing a tile edge. Do not infer it from zoom. */
    @Synchronized
    internal fun densityAt(p: Geo): TerrainDensity? {
        if (!p.valid()) return null
        val weight = corridors?.weight(p) ?: 0.0
        for (z in intArrayOf(12,10)) {
            val xx = tileX(p.lon,z)
            val yy = tileY(p.lat,z)
            val x = floor(xx).toInt()
            val y = floor(yy).toInt()
            if (tile(z,x,y) == null) continue
            if (weight >= 1.0) return TerrainDensity(31)
            val main = cache.getValue(key(z,x,y))
            val u = floor((xx-x)*256-.5).toInt()
            val v = floor((yy-y)*256-.5).toInt()
            var count = 0
            var step = 1
            for (j in v..v+1) for (i in u..u+1) {
                val a = x+(i shr 8)
                val b = y+(j shr 8)
                val page = if (tile(z,a,b) != null) cache.getValue(key(z,a,b)) else null
                val predict = page?.predicted(i and 255,j and 255)
                    ?: main.predicted(i.coerceIn(0,255),j.coerceIn(0,255))
                if (predict) {
                    count++
                    step = maxOf(step,(page ?: main).step)
                }
            }
            return TerrainDensity(if (z==12) 38 else 153,count,step,weight>0.0)
        }
        return null
    }

    fun elevation(p: Geo): Double? = surfaceHeight(p, false)?.let { kotlin.math.round(it) }

    /** The 3D renderer keeps sub-metre interpolation until rasterisation.
     * Leave legacy numerical outputs and recorded elevations unchanged. */
    internal fun surfaceHeight(p: Geo, seamless: Boolean = true, distant: Boolean = false): Double? {
        val base = baseHeight(p,seamless,distant) ?: return null
        // Preserve the previous elevation behaviour for the recorder and GPX.
        return if (seamless && !distant) corridors?.enhance(p.lat,p.lon,base) ?: base else base
    }

    private fun baseHeight(p: Geo,seamless: Boolean,distant: Boolean): Double? {
        var z = if (distant) 10 else 12
        while (z >= 10) {
            val xx = tileX(p.lon, z)
            val yy = tileY(p.lat, z)
            val x = floor(xx).toInt()
            val y = floor(yy).toInt()
            val h = tile(z, x, y)
            if (h == null) { z -= 2; continue }
            val u = (xx - x) * 256 - .5
            val v = (yy - y) * 256 - .5
            if (seamless && (u < 0 || v < 0 || u >= 255 || v >= 255)) {
                val ix = floor(u).toInt()
                val iy = floor(v).toInt()
                fun corner(i: Int, j: Int): Short {
                    if (i in 0..255 && j in 0..255) return h[j*256+i]
                    val adjacent = tile(z,x+(i shr 8),y+(j shr 8))
                    return adjacent?.get((j and 255)*256 + (i and 255))
                        ?: h[j.coerceIn(0,255)*256 + i.coerceIn(0,255)]
                }
                val dx = u-ix
                val dy = v-iy
                return (1-dy)*(corner(ix,iy)*(1-dx)+corner(ix+1,iy)*dx) +
                    dy*(corner(ix,iy+1)*(1-dx)+corner(ix+1,iy+1)*dx)
            }
            val fx = u.coerceIn(0.0, 254.999)
            val fy = v.coerceIn(0.0, 254.999)
            val row = fy.toInt() * 256 + fx.toInt()
            val dx = fx - fx.toInt()
            val dy = fy - fy.toInt()
            val value =
                (1 - dy) * (h[row] * (1 - dx) + h[row + 1] * dx) +
                    dy * (h[row + 256] * (1 - dx) + h[row + 257] * dx)
            return value
        }
        return null
    }
}

internal fun Peak.withSummitContext():Peak {
    if(region!="Jawa Tengah") return this
    if(referenceHeight!=null) return copy(region="Magelang, Jawa Tengah",
        access=access.ifEmpty { "Sawit · Pendem · Gugik · Temu · Kudusan · Sekararum Kembangan" },
        notes=listOf(notes,"Rujukan ketinggian puncak dari Pariwisata Jawa Tengah. Puncak Makam, Jiwa, Andong dan Alap-alap memiliki lokasi berbeda. Periksa titik tujuan dan pintu masuk sebelum berangkat.").filter(String::isNotBlank).joinToString(" "))
    if((name=="Puncak Alap-alap" && at.lat == -7.386952 && at.lon == 110.372795) ||
        (name=="Puncak Makam" && at.lat == -7.389376 && at.lon == 110.368703))
        return copy(region="Andong, Magelang, Jawa Tengah")
    return this
}

fun readPeaks(ctx: Context): List<Peak> {
    fun read(path: String) = runCatching {
        ctx.assets.open(path).catalogReader().useLines { lines ->
            lines
                .filter { it.isNotBlank() && !it.startsWith("#") }
                .map { line ->
                    val v = line.split('\t')
                    Peak(
                        v[0],
                        v[1],
                        Geo(v[2].toDouble(), v[3].toDouble(), v[4].toDoubleOrNull()),
                        v.getOrNull(5).orEmpty(),
                        v.getOrNull(6).orEmpty(),
                    ).withSummitContext()
                }
                .toList()
        }
    }
        .getOrDefault(emptyList())
    return read("peaks.tsv")
}
