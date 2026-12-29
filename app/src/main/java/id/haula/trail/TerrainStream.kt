package id.haula.trail

import java.io.IOException
import java.util.zip.CRC32

/**
 * Decodes one bounded HDE4 arithmetic stream back to the HDE3 residual planes.
 * All state belongs to a TerrainGrid under Terrain.tile's lock. No disk cache.
 * See scripts/pack-grid.mjs for the corresponding byte layout.
 */
internal class TerrainStream {
    private val probabilities = IntArray(2304)
    private val checksum = CRC32()
    private lateinit var input: ByteArray
    private var cursor = 0
    private var lo = 0L
    private var hi = 0L
    private var code = 0L

    private fun corrupt(): Nothing = throw IOException("Blok elevasi rusak")
    private fun read(): Long {
        if (cursor >= input.size - 4) corrupt()
        return input[cursor++].toLong() and 255
    }

    private fun bit(context: Int): Int {
        val probability = probabilities[context]
        val split = lo + (((hi - lo) * probability) ushr 16)
        val value = if (code <= split) {
            probabilities[context] = probability + ((65535 - probability) ushr 6)
            hi = split
            0
        } else {
            probabilities[context] = probability - (probability ushr 6)
            lo = split + 1
            1
        }
        while ((lo xor hi) < 0x1000000L) {
            lo = (lo shl 8) and 0xffffffffL
            hi = ((hi shl 8) or 255L) and 0xffffffffL
            code = ((code shl 8) and 0xffffffffL) or read()
        }
        return value
    }

    private fun number(context: Int): Int {
        var k = 0
        while (bit(context * 32 + k) != 0) {
            if (++k > 16) corrupt()
        }
        var n = 1
        for (i in k - 1 downTo 0) n = (n shl 1) or bit(1024 + k * 16 + i)
        if (n > 65536) corrupt()
        return n - 1
    }

    private fun ByteArray.u(i: Int) = this[i].toInt() and 255
    private fun ByteArray.word(i: Int) = u(i) or (u(i + 1) shl 8)
    private fun level(n: Int) = 31 - Integer.numberOfLeadingZeros(n)

    fun inflate(bytes: ByteArray, raw: ByteArray, step: Int): Int {
        if (bytes.size < 11 || step !in 1..3) corrupt()
        checksum.reset()
        checksum.update(bytes, 0, bytes.size - 4)
        var expected = 0L
        for (i in bytes.size - 4 until bytes.size) expected = (expected shl 8) + bytes.u(i)
        if (checksum.value != expected) corrupt()

        val mask = if (step == 1) 0 else 8192
        val count = (bytes.u(1) shl 8) + bytes.u(2) + 1
        val width = (255 + step - 1) / step + 1
        if (count < width * width || mask + count * 2 > raw.size) corrupt()
        probabilities.fill(32768)
        input = bytes
        cursor = 3
        lo = 0
        hi = 0xffffffffL
        code = 0
        repeat(4) { code = (code shl 8) or read() }

        var last = 0
        for (i in 0 until count) {
            val at = mask + i
            val context = when {
                i >= width * width -> 14 + minOf(12, level(1 + last + raw.u(at - 2) + raw.u(at - 3)))
                i < width || i % width == 0 -> 12
                else -> {
                    val above = at - width
                    val sides = raw.u(above - 1) + raw.u(above + 1)
                    minOf(11, level(1 + last + raw.u(above) + (sides ushr 1)))
                }
            }
            last = number(context)
            raw[at] = last.toByte()
            raw[at + count] = (last ushr 8).toByte()
        }
        var left = 0
        for (i in 0 until mask step 2) {
            val above = if (i < step * 32) 0 else raw.word(i - step * 32)
            val ctx = 2000 + (if (left == 0) 0 else 1) + (if (above == 0) 0 else 2)
            var n = 0
            if (bit(ctx) != 0) {
                if (bit(ctx + 4) != 0) {
                    n = above
                } else {
                    val up = if (i < 32) 0 else raw.word(i - 32)
                    val y = i ushr 5
                    val lattice = y == 255 || y % step == 0
                    for (j in 0 until 16) {
                        val x = ((i shl 3) and 255) + j
                        if (lattice && (x == 255 || x % step == 0)) continue
                        val prefix = (((n shl 16) or left) ushr (13 + j)) and 7
                        val id = 2100 + prefix + (((above ushr j) and 1) shl 3) +
                            (((up ushr j) and 1) shl 4) + (((above ushr (j + 1)) and 1) shl 5)
                        n = n or (bit(id) shl j)
                    }
                }
            }
            raw[i] = n.toByte()
            raw[i + 1] = (n ushr 8).toByte()
            left = n
        }
        if (cursor != bytes.size - 4 || code != lo) corrupt()
        return mask + count * 2
    }
}
