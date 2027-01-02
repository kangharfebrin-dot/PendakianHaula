package id.haula.trail

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class Overview43Test {
    @Test fun everyOverviewBitSurvivesPacking() {
        val raw = File("src/main/assets/overview.dat").readBytes()
        val packed = File("build/generated/haulaCatalogue/assets/overview.dat").readBytes()
        assertEquals(391925,raw.size)
        assertArrayEquals(raw,raw.inputStream().overviewStream().use { it.readBytes() })
        assertArrayEquals(raw,packed.inputStream().overviewStream().use { it.readBytes() })
        for (n in listOf(0,9,100,packed.size-1)) {
            assertTrue(runCatching { packed.copyOf(n).inputStream().overviewStream().use { it.readBytes() } }.isFailure)
        }
        assertTrue(runCatching { (packed+0.toByte()).inputStream().overviewStream() }.isFailure)
    }
}
