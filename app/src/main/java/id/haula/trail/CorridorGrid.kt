package id.haula.trail

import java.io.Closeable
import java.io.IOException
import java.nio.ByteBuffer
import java.util.zip.DataFormatException
import java.util.zip.Inflater
import kotlin.math.*

/** Read the small 1 arc-second HGT patches independently from the national DEM.
 * One 24 x 24 cell block includes its last row/column. The outer three cells
 * fade into the base near a missing neighbour, including diagonal gaps. */
internal class CorridorGrid(private val file: AssetSlice) : Closeable {
    private val keys: IntArray
    private val offset: IntArray
    val count get() = keys.size
    private val tiles = object : LinkedHashMap<Int,Patch>(48,.75f,true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int,Patch>?) = size > 64
    }
    private class Patch(val h: ShortArray, val gaps: Int)

    init {
        try {
            val header = ByteBuffer.wrap(file.bytes(0,8))
            if (header.int != 0x48444331) throw IOException("Format koridor tidak didukung")
            val size = header.int
            require(size in 1..50000)
            val data = ByteBuffer.wrap(file.bytes(8,8*size+4))
            keys = IntArray(size)
            offset = IntArray(size+1)
            for (i in 0 until size) {
                keys[i] = data.int
                offset[i] = data.int
                require(keys[i] in 0 until 54000*27000 && (i == 0 || keys[i] > keys[i-1]))
            }
            offset[size] = data.int
            require(offset[0] == 12+8*size && offset[size].toLong() == file.size())
            for (i in keys.indices) require(offset[i+1]-offset[i] in 8..2048)
        } catch (error: Exception) {
            file.close()
            throw error
        }
    }
    override fun close() = file.close()

    @Synchronized
    private fun read(index: Int): Patch {
        tiles[index]?.let { return it }
        val zip = Inflater()
        val raw = ByteArray(1251)
        try {
            zip.setInput(file.bytes(offset[index].toLong(),offset[index+1]-offset[index]))
            if (zip.inflate(raw) != 1250 || !zip.finished() || zip.remaining != 0)
                throw IOException("Blok elevasi tidak lengkap")
        } catch (error: DataFormatException) {
            throw IOException("Blok elevasi rusak",error)
        } finally { zip.end() }
        val h = ShortArray(625)
        for (i in h.indices) {
            val n = (raw[i].toInt() and 255) or ((raw[i+625].toInt() and 255) shl 8)
            var z = (n ushr 1) xor -(n and 1)
            if (i%25 != 0) z += h[i-1]
            if (i >= 25) z += h[i-25]
            if (i >= 25 && i%25 != 0) z -= h[i-26]
            if (z !in -400..9000) throw IOException("Elevasi koridor di luar batas")
            h[i] = z.toShort()
        }
        var gaps = 0
        for (j in -1..1) for (i in -1..1)
            if (keys.binarySearch(keys[index]+j*54000+i) < 0) gaps = gaps or (1 shl ((j+1)*3+i+1))
        return Patch(h,gaps).also { tiles[index] = it }
    }

    internal fun block(index: Int) = keys[index] to read(index).h.copyOf()

    private fun edge(gaps: Int, x: Double, y: Double): Double {
        if (gaps == 0 || (x in 3.0..21.0 && y in 3.0..21.0)) return 1.0
        var d = 3.0
        for (j in -1..1) for (i in -1..1) {
            if ((gaps and (1 shl ((j+1)*3+i+1))) == 0) continue
            val dx = if (i < 0) x else if (i > 0) 24.0-x else 0.0
            val dy = if (j < 0) y else if (j > 0) 24.0-y else 0.0
            d = min(d,max(dx,dy))
        }
        val t = d/3.0
        return t*t*(3-2*t)
    }

    private fun lookup(lat: Double,lon: Double,base: Double,weightOnly: Boolean): Double {
        val x = (lon+180)*150
        val y = (90-lat)*150
        val index = keys.binarySearch(y.toInt()*54000+x.toInt())
        if (index < 0) return if (weightOnly) 0.0 else base
        val tile = try { read(index) } catch (_: IOException) { return if (weightOnly) 0.0 else base }
        val u = (x-x.toInt())*24
        val v = (y-y.toInt())*24
        val blend = edge(tile.gaps,u,v)
        if (weightOnly) return blend
        val i = u.toInt()+v.toInt()*25
        val dx = u-u.toInt()
        val dy = v-v.toInt()
        val h = tile.h
        val value = (h[i]*(1-dx)+h[i+1]*dx)*(1-dy)+(h[i+25]*(1-dx)+h[i+26]*dx)*dy
        return base+(value-base)*blend
    }
    fun enhance(lat: Double,lon: Double,base: Double) = lookup(lat,lon,base,false)
    fun weight(p: Geo) = lookup(p.lat,p.lon,0.0,true)

    /** Allow the 2D relief renderer to skip entire rows outside the corridors. */
    fun intersects(lat: Double, west: Double, east: Double): Boolean {
        val start = ((90-lat)*150).toInt()*54000
        val hit = keys.binarySearch(start+((west+180)*150).toInt())
        return hit >= 0 || (-hit-1 < keys.size && keys[-hit-1] <= start+((east+180)*150).toInt())
    }
}

internal data class TerrainDensity(
    val metres: Int, val predicted: Int = 0, val step: Int = 1, val transition: Boolean = false,
) {
    val name get() = when {
        transition -> "Peralihan"
        metres == 31 -> "Koridor"
        predicted > 0 -> "Interpolasi"
        metres == 38 -> "Rapat"
        else -> "Renggang"
    }
    val short get() = name+" · "+when {
        transition -> "31–$metres m"
        predicted > 0 -> "hingga ${metres*step} m"
        else -> "≈$metres m"
    }
    fun explain() = when {
        transition -> "Tepi koridor memadukan kisi sekitar 31 m dengan data nasional."
        predicted > 0 -> "$predicted dari 4 sampel sekitar merupakan hasil interpolasi. Kisi dasar sekitar ${metres*step} m."
        metres == 31 -> "Kisi satu detik busur di koridor terpilih. Gambar dari data elevasi, bukan hasil survei jalur."
        else -> "Keempat sampel sekitar tersimpan dari kisi sumber."
    }
}
