package id.haula.trail

import java.io.BufferedReader
import java.io.InputStream

/** The release contains the same rows in column order. Plain TSV still works in
 * development builds. Keep six decimal digits and all empty fields verbatim. */
internal fun InputStream.catalogReader():BufferedReader {
    val stream=buffered()
    stream.mark(4)
    val magic=stream.read()==72 && stream.read()==67 && stream.read()==84 && stream.read()==49
    if (!magic) {
        stream.reset()
        return stream.bufferedReader()
    }
    val bytes=stream.use { it.readBytes() }
    return decodeCatalog(bytes).reader().buffered()
}

internal fun decodeCatalog(bytes:ByteArray):String {
    var pos=0
    fun next()=bytes[pos++].toInt() and 255
    fun number():Int {
        var n=0
        for (shift in 0..21 step 7) {
            val b=next()
            n=n or ((b and 127) shl shift)
            if (b<128) return n
        }
        error("Ukuran kolom tidak valid")
    }
    val columns=next()
    val first=next()
    val crlf=next()==2
    val n=number()
    require(n in 1..100000 && ((columns==7 && first==2) || (columns==4 && first==1)))
    val offsets=IntArray(columns)
    val ends=IntArray(columns)
    val coord=Array(2){IntArray(n)}
    for(c in 0 until columns) {
        if (c in first..first+1) {
            val v=coord[c-first]
            for(i in v.indices) v[i]=next()
            for(i in v.indices) v[i]=v[i] or (next() shl 8)
            var previous=0
            for(i in v.indices) {
                val high=number()
                require(high<=11000)
                val code=v[i] or (high shl 16)
                previous+=(code ushr 1) xor -(code and 1)
                require(previous in -180000000..180000000)
                v[i]=previous
            }
        } else {
            val len=number()
            offsets[c]=pos
            pos+=len
            require(pos<=bytes.size)
            ends[c]=pos
        }
    }
    require(pos==bytes.size)
    return buildString(n*50) {
        for(i in 0 until n) {
            for(c in 0 until columns) {
                if(c>0) append('\t')
                if(c in first..first+1) {
                    val x=coord[c-first][i]
                    if(x<0) append('-')
                    val value=kotlin.math.abs(x)
                    append(value/1000000).append('.')
                    append((value%1000000).toString().padStart(6,'0'))
                } else {
                    val begin=offsets[c]
                    var end=begin
                    while(end<ends[c] && bytes[end]!=10.toByte())end++
                    require(end<ends[c])
                    if(end>begin) append(String(bytes,begin,end-begin,Charsets.UTF_8))
                    offsets[c]=end+1
                }
            }
            if(crlf)append('\r')
            append('\n')
        }
        require(offsets.contentEquals(ends))
    }
}
