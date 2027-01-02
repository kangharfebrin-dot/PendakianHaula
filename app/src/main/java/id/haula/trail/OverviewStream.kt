package id.haula.trail

import java.io.DataInputStream
import java.io.InputStream
import java.nio.ByteBuffer

/** Restore exact IEEE-754 bit patterns before the first Path is constructed.
 * Debug builds and older archives contain the original big endian stream. */
internal fun InputStream.overviewStream(): DataInputStream {
    val raw = buffered()
    raw.mark(8)
    val stream = DataInputStream(raw)
    if (stream.readInt() != 0x484f5631) {
        raw.reset()
        return stream
    }
    val shapes = stream.readInt()
    val n = stream.readInt()
    require(shapes in 1..9999 && n in 1..999999)
    val one = (n+7)/8
    val pair = (n+3)/4
    val axis = one*2+pair*15
    val header = 5*shapes
    val data = ByteArray(header+axis*2)
    stream.use { it.readFully(data); require(it.read() == -1) }
    val meta = ByteBuffer.wrap(data)
    val restored = ByteBuffer.allocate(4+header+8*n).putInt(shapes)
    var index = 0
    val previous = IntArray(2)
    repeat(shapes) {
        val flag = meta.get()
        val count = meta.int
        require(count in 1..(n-index))
        restored.put(flag).putInt(count)
        repeat(count) {
            for (j in 0..1) {
                var q = header+j*axis
                var bits = (data[q+index/8].toInt() ushr (index and 7)) and 1
                q += one
                for (p in 1..29 step 2) {
                    val value = (data[q+index/4].toInt() ushr (index%4*2)) and 3
                    bits = bits or (value shl p)
                    q += pair
                }
                bits = bits or (data[q+index/8].toInt() shl (31-(index and 7)) and Int.MIN_VALUE)
                previous[j] += (bits ushr 1) xor -(bits and 1)
                restored.putInt(previous[j])
            }
            index++
        }
    }
    require(index==n)
    return DataInputStream(restored.array().inputStream())
}
