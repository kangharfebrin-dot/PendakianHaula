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

// Mapsforge reads positions relative to the .map file, not the outer APK.
// Never expose the rest of the APK, never unpack a second 1.85 GB copy.
class AssetSlice(assets: AssetManager, name: String) : FileChannel() {
    private val afd = assets.openFd(name)
    private val offset = afd.startOffset
    private val length = afd.length
    private val stream =
        ParcelFileDescriptor.AutoCloseInputStream(ParcelFileDescriptor.dup(afd.fileDescriptor))
    private val file = stream.channel
    private var pos = 0L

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
        require(at >= 0)
        if (!dst.hasRemaining()) return 0
        if (at >= length) return -1
        val limit = dst.limit()
        val max = minOf(dst.remaining().toLong(), length - at).toInt()
        dst.limit(dst.position() + max)
        var count = 0
        try {
            while (dst.hasRemaining()) {
                val n = file.read(dst, offset + at + count)
                if (n <= 0) break
                count += n
            }
        } finally {
            dst.limit(limit)
        }
        return if (count == 0) -1 else count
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
            stream.close()
        } finally {
            afd.close()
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

class Terrain(assets: AssetManager) {
    private val src = AssetSlice(assets, "terrain.bin")
    private val index = HashMap<Int, Pair<Int, Int>>()
    private val cache =
        object : LinkedHashMap<Int, ShortArray>(24, .75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, ShortArray>?) =
                size > 28
        }

    init {
        val header = ByteBuffer.wrap(src.bytes(0, 8))
        check(header.int == 0x4844454d)
        val size = header.int
        val entries = ByteBuffer.wrap(src.bytes(8, size * 12))
        repeat(size) { index[entries.int] = Pair(entries.int, entries.int) }
    }

    val count
        get() = index.size

    private fun key(z: Int, x: Int, y: Int) = (z shl 26) + (x shl 13) + y

    fun has(z: Int, x: Int, y: Int) = index.containsKey(key(z, x, y))

    @Synchronized
    fun tile(z: Int, x: Int, y: Int): ShortArray? {
        val id = key(z, x, y)
        cache[id]?.let {
            return it
        }
        val (start, length) = index[id] ?: return null
        val raw = ByteArray(131072)
        DataInputStream(InflaterInputStream(src.bytes(start.toLong(), length).inputStream())).use {
            it.readFully(raw)
        }
        val heights = ShortArray(65536)
        var v = 0
        for (i in heights.indices) {
            if (i % 256 == 0) v = 0
            v += (raw[i].toInt() and 255) + (raw[i + 65536].toInt() shl 8)
            heights[i] = v.toShort()
        }
        cache[id] = heights
        return heights
    }

    fun elevation(p: Geo): Double? {
        for (z in intArrayOf(12, 10)) {
            val xx = tileX(p.lon, z)
            val yy = tileY(p.lat, z)
            val x = floor(xx).toInt()
            val y = floor(yy).toInt()
            val h = tile(z, x, y) ?: continue
            val fx = ((xx - x) * 256 - .5).coerceIn(0.0, 254.999)
            val fy = ((yy - y) * 256 - .5).coerceIn(0.0, 254.999)
            val row = fy.toInt() * 256 + fx.toInt()
            val dx = fx - fx.toInt()
            val dy = fy - fy.toInt()
            val value =
                (1 - dy) * (h[row] * (1 - dx) + h[row + 1] * dx) +
                    dy * (h[row + 256] * (1 - dx) + h[row + 257] * dx)
            return kotlin.math.round(value)
        }
        return null
    }
}

fun readPeaks(ctx: Context): List<Peak> {
    fun read(path: String) = runCatching {
        ctx.assets.open(path).bufferedReader().useLines { lines ->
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
                    )
                }
                .toList()
        }
    }
        .getOrDefault(emptyList())
    return read("peaks.tsv")
}
