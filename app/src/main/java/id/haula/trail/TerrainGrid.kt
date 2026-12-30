package id.haula.trail

import java.io.IOException
import java.util.zip.DataFormatException
import java.util.zip.Inflater

/** A single bounded 256 x 256 terrain tile. Instances are used under Terrain.tile's lock. */
internal class TerrainGrid(compact: Boolean = false) {
    private val stream = if (compact) TerrainStream() else null
    private val raw = ByteArray(65536 * 2 + 8192 + 1)

    fun mask(step: Int) = if (step == 1) null else raw.copyOf(8192)

    fun decode(bytes: ByteArray): ShortArray {
        if (bytes.size <= 1) throw IOException("Ubin medan terpotong")
        val step = bytes[0].toInt()
        if (step !in 1..3) throw IOException("Interval medan tidak dikenal")
        val length = stream?.inflate(bytes, raw, step) ?: inflateLegacy(bytes)
        val mask = if (step == 1) 0 else 8192
        val count = (length - mask) / 2
        if (count !in 1..65536 || length != mask + count * 2) throw IOException("Ukuran medan tidak valid")
        val result = ShortArray(65536)
        var cursor = 0
        fun next(): Int {
            if (cursor >= count) throw IOException("Sampel elevasi kurang")
            val i = mask + cursor++
            val n = (raw[i].toInt() and 255) or ((raw[i + count].toInt() and 255) shl 8)
            return (n ushr 1) xor -(n and 1)
        }

        // Decode the regular lattice first. The final sample in every row
        // and column lies at 255 even when the step does not divide 255.
        val edge = (255 + step - 1) / step
        for (row in 0..edge) for (column in 0..edge) {
            val x = minOf(255, column * step)
            val y = minOf(255, row * step)
            val a = (column - 1) * step
            val b = (row - 1) * step
            var h = next()
            if (column > 0) h += result[y * 256 + a]
            if (row > 0) h += result[b * 256 + x]
            if (column > 0 && row > 0) h -= result[b * 256 + a]
            result[y * 256 + x] = h.toShort()
        }
        if (step != 1) for (y in 0..255) for (x in 0..255) {
            if ((y == 255 || y % step == 0) && (x == 255 || x % step == 0)) continue
            val i = y * 256 + x
            val h = if (raw[i ushr 3].toInt() and (1 shl (i and 7)) != 0) {
                // Exact trail sample relative to neighbours already reconstructed.
                var v = next()
                if (x > 0) v += result[i - 1]
                if (y > 0) v += result[i - 256]
                if (x > 0 && y > 0) v -= result[i - 257]
                v
            } else {
                val a = x / step * step
                val b = y / step * step
                val right = minOf(255, a + step)
                val bottom = minOf(255, b + step)
                val w = maxOf(1, right - a)
                val h = maxOf(1, bottom - b)
                val dx = x - a
                val dy = y - b
                val u = result[b*256+a] * (w-dx) + result[b*256+right] * dx
                val v = result[bottom*256+a] * (w-dx) + result[bottom*256+right] * dx
                (u * (h-dy) + v * dy + w*h/2) / (w*h)
            }
            result[i] = h.toShort()
        }
        if (cursor != count) throw IOException("Jumlah sampel medan tidak cocok")
        return result
    }

    private fun inflateLegacy(bytes: ByteArray): Int {
        val inflater = Inflater()
        var length = 0
        try {
            inflater.setInput(bytes, 1, bytes.size - 1)
            while (!inflater.finished() && length < raw.size) {
                val n = inflater.inflate(raw, length, raw.size - length)
                if (n == 0) break
                length += n
            }
            if (!inflater.finished() || inflater.remaining != 0) throw IOException("Ubin medan tidak lengkap")
        } catch (e: DataFormatException) {
            throw IOException("Data medan rusak", e)
        } finally {
            inflater.end()
        }
        return length
    }
}
