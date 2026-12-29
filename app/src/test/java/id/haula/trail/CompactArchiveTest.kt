package id.haula.trail

import java.io.ByteArrayOutputStream
import java.io.FileInputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.ClosedChannelException
import java.util.concurrent.Executors
import java.util.zip.DeflaterOutputStream
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CompactArchiveTest {
    @get:Rule val folder = TemporaryFolder()
    private val page = MapPages.PAGE_SIZE

    private fun archive(data: ByteArray, page: Int = MapPages.PAGE_SIZE): ByteArray {
        val packed = data.indices.step(page).map { start ->
            val out = ByteArrayOutputStream()
            DeflaterOutputStream(out).use { it.write(data, start, minOf(page, data.size - start)) }
            out.toByteArray()
        }
        val first = 12 + 4 * (packed.size + 1)
        val result = ByteBuffer.allocate(first + packed.sumOf { it.size })
        result.putInt(0x484d5031).putInt(page).putInt(data.size)
        var pos = first
        for (part in packed) {
            result.putInt(pos)
            pos += part.size
        }
        result.putInt(pos)
        packed.forEach { result.put(it) }
        return result.array()
    }

    private fun slice(payload: ByteArray): AssetSlice {
        // The bytes surrounding an uncompressed entry in an APK must never be exposed.
        val file = folder.newFile()
        file.writeBytes(ByteArray(829) { 7 } + payload + ByteArray(997) { 42 })
        return AssetSlice(FileInputStream(file).channel, 829L, payload.size.toLong())
    }

    @Test fun legacyAndCurrentPagesHaveIdenticalLogicalData() {
        val bytes = Random(128).nextBytes(2 * page + 701)
        for (length in listOf(65536,131072)) {
            val packed = archive(bytes,length)
            slice(packed).use {
                assertArrayEquals(bytes,it.bytes(0,bytes.size))
                assertArrayEquals(bytes.copyOfRange(length-5,length+33),it.bytes(length-5L,38))
            }
            for (bad in listOf(-1,0,1024,98304,262144,Int.MAX_VALUE)) {
                val changed = packed.clone()
                ByteBuffer.wrap(changed).putInt(4,bad)
                assertThrows(IOException::class.java) { slice(changed) }
            }
        }
    }

    @Test fun splitReadsPreservePositionLimitsAndVirtualEof() {
        val data = Random(849).nextBytes(2 * page + 57)
        for (file in listOf(slice(data), slice(archive(data)))) {
            file.use {
                assertEquals(data.size.toLong(), it.size())
                it.position(page - 10L)
                val direct = ByteBuffer.allocateDirect(46)
                direct.position(3)
                direct.limit(39)
                assertEquals(36, it.read(direct))
                assertEquals(39, direct.limit())
                direct.position(3)
                val read = ByteArray(36)
                direct.get(read)
                assertArrayEquals(data.copyOfRange(page - 10, page + 26), read)
                assertArrayEquals(data, it.bytes(0, data.size))
                assertEquals(page + 26L, it.position())
                val last = ByteBuffer.allocate(12)
                assertEquals(4, it.read(last, data.size - 4L))
                assertEquals(12, last.limit())
                assertEquals(-1, it.read(last, data.size.toLong()))
                assertEquals(0, it.read(ByteBuffer.allocate(0), data.size.toLong()))
            }
            assertThrows(ClosedChannelException::class.java) { file.bytes(0, 1) }
        }
    }

    @Test fun cacheEvictionAndConcurrentReadsKeepDataIntact() {
        val data = ByteArray(67 * page + 123) { (it * 17 + it / page).toByte() }
        slice(archive(data)).use { file ->
            val pool = Executors.newFixedThreadPool(4)
            try {
                val jobs = List(4) { seed ->
                    pool.submit {
                        val rnd = Random(seed)
                        repeat(120) {
                            val at = rnd.nextInt(data.size - 2048)
                            assertArrayEquals(data.copyOfRange(at, at + 2048), file.bytes(at.toLong(), 2048))
                        }
                    }
                }
                jobs.forEach { it.get() }
            } finally { pool.shutdownNow() }
        }
    }

    @Test fun corruptIndexAndPayloadAreRejected() {
        val ok = archive(ByteArray(2 * page) { (it / page).toByte() })
        assertThrows(IOException::class.java) { slice(ok.copyOf(ok.size - 1)) }
        val corruptIndex = ok.clone()
        ByteBuffer.wrap(corruptIndex).putInt(16, 1)
        assertThrows(IOException::class.java) { slice(corruptIndex) }
        val broken = ok.clone()
        broken[broken.lastIndex] = (broken.last().toInt() xor 1).toByte()
        slice(broken).use {
            assertThrows(IOException::class.java) { it.bytes(page.toLong(), 1) }
            assertEquals(0, it.bytes(0, 1).first().toInt())
        }
    }
}
