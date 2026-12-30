package id.haula.trail

import java.io.*
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class CorridorVerificationTest {
    private fun asset(name: String) = AssetSlice(FileInputStream("src/main/assets/$name").channel)

    @Test fun allCorridorNodesMatchPinnedGeographicSourceAndSharedEdges() {
        CorridorGrid(asset("corridors.bin")).use { patches ->
            val nodes = (0 until patches.count).associate { patches.block(it) }
            assertEquals(patches.count,nodes.size)
            val bytes = ByteArray(3601*3601*2)
            val data = ByteBuffer.wrap(bytes)
            var verified = 0
            var edges = 0
            var transitions = 0
            val manifest = File("../scripts/skadi.sha256").readLines().filter { it.isNotBlank() }
            for (line in manifest) {
                val (digest,name) = line.split("  ")
                val file = File("../mapdata/skadi",name)
                val hash = MessageDigest.getInstance("SHA-256")
                file.inputStream().use { stream ->
                    val buffer = ByteArray(64*1024)
                    while (true) {
                        val n = stream.read(buffer)
                        if (n < 0) break
                        hash.update(buffer,0,n)
                    }
                }
                assertEquals(digest,hash.digest().joinToString("") { "%02x".format(it) })
                DataInputStream(GZIPInputStream(file.inputStream().buffered())).use {
                    it.readFully(bytes)
                    assertEquals(-1,it.read())
                }
                val north = (if (name[0]=='S') -1 else 1)*name.substring(1,3).toInt()+1
                val west = name.substring(4,7).toInt()
                for ((id,block) in nodes) {
                    val col = id%54000
                    val row = id/54000
                    if (col/150-180 != west || 90-row/150 != north) continue
                    val x0 = (col%150)*24
                    val y0 = (row%150)*24
                    for (y in 0..24) for (x in 0..24) {
                        val h = data.getShort(((y+y0)*3601+x+x0)*2)
                        if (h != block[y*25+x]) fail("Node mismatch in $name, block $id")
                        verified++
                    }
                    nodes[id+1]?.let { right ->
                        for (i in 0..24) assertEquals(block[i*25+24],right[i*25])
                        edges++
                    }
                    nodes[id+54000]?.let { below ->
                        for (i in 0..24) assertEquals(block[600+i],below[i])
                        edges++
                    }
                    val lat=90-(row+.5)/150
                    val lon=(col+.5)/150-180
                    assertEquals(block[12*25+12].toDouble(),patches.enhance(lat,lon,100.0),.001)
                    assertEquals(1.0,patches.weight(Geo(lat,lon)),.00001)
                    val edge=(col+1.0)/150-180
                    val leftH=patches.enhance(lat,edge-1e-10,200.0)
                    val rightH=patches.enhance(lat,edge+1e-10,200.0)
                    assertEquals(leftH,rightH,.001)
                    if (!nodes.containsKey(id+1)) {
                        assertEquals(200.0,leftH,.001)
                        assertTrue(patches.weight(Geo(lat,edge-1.5/3600)) in 0.49..0.51)
                        transitions++
                    }
                }
            }
            assertEquals(nodes.size*625,verified)
            assertTrue(edges > nodes.size)
            assertTrue(transitions > 10)
            println("Corridor source verified: $verified heights / ${nodes.size} blocks / $edges adjacent borders / $transitions eastern transitions")
        }
    }

    @Test fun coverageTracksTheActualSourceAndNeverChangesRecordingElevations() {
        val names = File("../scripts/detail.tsv").readLines().take(53)
        Terrain(asset("terrain.bin"),CorridorGrid(asset("corridors.bin"))).use { hd ->
            Terrain(asset("terrain.bin")).use { original ->
                var changed = 0
                val deltas=ArrayList<Double>()
                for (line in names) {
                    val (lat,lon,name) = line.split("\t")
                    val p = Geo(lat.toDouble(),lon.toDouble())
                    val d = hd.densityAt(p)!!
                    assertTrue(name,d.metres==31 || d.transition)
                    assertEquals(original.elevation(p),hd.elevation(p))
                    val shift=abs(original.surfaceHeight(p)!!-hd.surfaceHeight(p)!!)
                    if (shift>.05) changed++
                    deltas+=shift
                }
                assertTrue(changed>25)
                println("Summit change from display DEM: $changed / ${names.size}, median ${deltas.sorted()[26]} m, max ${deltas.max()} m")
                assertNull(hd.densityAt(Geo(53.0,1.0)))
                assertNull(hd.densityAt(Geo(Double.NaN,102.0)))
                val flags = HashSet<String>()
                for (i in 0..1200) {
                    val p = Geo(-7.8+i*.0008,110.2+i*.0003)
                    val d = hd.densityAt(p) ?: continue
                    assertTrue(d.predicted in 0..4)
                    if (d.predicted>0) assertTrue(d.step in 2..3)
                    flags.add(d.name)
                }
                assertTrue(flags.toString(),flags.contains("Interpolasi"))
                assertTrue(flags.toString(),flags.contains("Rapat"))
            }
        }
    }

    @Test fun invalidHeaderAndCorruptTileCannotFabricateElevation() {
        val src=File("src/main/assets/corridors.bin").readBytes()
        val test=File.createTempFile("corridor","bin")
        try {
            val buf=ByteBuffer.wrap(src)
            val id=buf.getInt(8)
            val pos=buf.getInt(12)
            src[pos]=0
            test.writeBytes(src)
            CorridorGrid(AssetSlice(test.inputStream().channel)).use { archive ->
                val p=Geo(90.0-(id/54000+.5)/150,(id%54000+.5)/150-180)
                assertEquals(0.0,archive.weight(p),0.0)
                assertEquals(999.0,archive.enhance(p.lat,p.lon,999.0),0.0)
            }
            buf.putInt(12,-1)
            test.writeBytes(src)
            assertTrue(runCatching { CorridorGrid(AssetSlice(test.inputStream().channel)) }.isFailure)
        } finally { test.delete() }
    }
}
