package id.haula.trail

import java.io.IOException
import java.nio.ByteBuffer
import java.util.zip.DataFormatException
import java.util.zip.Inflater

/**
 * The file remains in the APK. Only the index (under 6 KiB on the national release) and pages recently touched
 * by Mapsforge live in RAM. Reading a new page cannot evict a rendered map tile.
 */
internal class MapPages private constructor(
    val logicalSize: Long,
    private val pageSize: Int,
    private val offsets: IntArray,
    private val readStored: (Long, ByteBuffer) -> Unit,
) {
    companion object {
        const val PAGE_SIZE = 128 * 1024
        private const val LEGACY_PAGE = 64 * 1024
        private const val CACHE_BYTES = 3 * 1024 * 1024
        private const val OVERHEAD = 1024
        private const val MAGIC = 0x484d5031 // HMP1

        fun open(storedSize: Long, readStored: (Long, ByteBuffer) -> Unit): MapPages? {
            if (storedSize < 12) return null
            val header = ByteBuffer.allocate(12)
            readStored(0L, header)
            header.flip()
            if (header.int != MAGIC) return null // ordinary .map in development builds
            val pageSize = header.int
            val size = header.int.toLong()
            if ((pageSize != PAGE_SIZE && pageSize != LEGACY_PAGE) || size <= 0L) throw IOException("Header peta tidak valid")
            val pages = ((size + pageSize - 1) / pageSize).toInt()
            val bytes = (pages + 1) * 4
            if (12L + bytes > storedSize) throw IOException("Indeks peta terpotong")
            val table = ByteBuffer.allocate(bytes)
            readStored(12L, table)
            table.flip()
            val offsets = IntArray(pages + 1) { table.int }
            if (offsets.first() != 12 + bytes || offsets.last().toLong() != storedSize)
                throw IOException("Ukuran peta tidak sesuai")
            for (i in 0 until pages) {
                if (offsets[i + 1].toLong() - offsets[i] !in 1L..(pageSize + OVERHEAD).toLong())
                    throw IOException("Indeks peta tidak valid")
            }
            return MapPages(size, pageSize, offsets, readStored)
        }
    }

    private val capacity = CACHE_BYTES / pageSize
    private val cache = LinkedHashMap<Int, ByteArray>(capacity, .75f, true)
    private val compressed = ByteArray(pageSize + OVERHEAD)
    private val inflater = Inflater()

    private fun page(index: Int): ByteArray {
        cache[index]?.let { return it }
        val start = offsets[index]
        val length = offsets[index + 1] - start
        readStored(start.toLong(), ByteBuffer.wrap(compressed, 0, length))
        val result = if (cache.size < capacity) ByteArray(pageSize + 1)
            else cache.remove(cache.keys.first())!!
        val expected = minOf(pageSize.toLong(), logicalSize - index.toLong() * pageSize).toInt()
        inflater.reset()
        inflater.setInput(compressed, 0, length)
        try {
            var size = 0
            while (!inflater.finished() && size <= expected) {
                val n = inflater.inflate(result, size, result.size - size)
                if (n == 0) break
                size += n
            }
            if (size != expected || !inflater.finished() || inflater.remaining != 0)
                throw IOException("Panjang blok peta tidak valid")
        } catch (e: DataFormatException) {
            throw IOException("Blok peta rusak", e)
        }
        cache[index] = result
        return result
    }

    // The shared inflater, access-ordered LRU and buffer are protected together.
    @Synchronized
    fun read(dst: ByteBuffer, at: Long, count: Int) {
        var cursor = at
        var left = count
        while (left > 0) {
            val offset = (cursor % pageSize).toInt()
            val n = minOf(left, pageSize - offset)
            dst.put(page((cursor / pageSize).toInt()), offset, n)
            left -= n
            cursor += n
        }
    }

    @Synchronized
    fun close() {
        cache.clear()
        inflater.end()
    }
}
