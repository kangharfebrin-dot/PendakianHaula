package id.haula.trail

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class Catalog42Test {
    @Test fun allPeakAndPoiBytesAndOrderAreReversible() {
        for ((name,count) in listOf("peaks.tsv" to 21193, "spots.tsv" to 3141)) {
            val file=File("src/main/assets",name)
            val packed=File("build/generated/haulaCatalogue/assets",name).readBytes()
            val plain=packed.inputStream().catalogReader().use { it.readText() }
            assertArrayEquals(file.readBytes(),plain.toByteArray())
            assertEquals(plain,file.inputStream().catalogReader().use { it.readText() })
            assertEquals(count,plain.count { it=='\n' })
            assertTrue(runCatching { packed.copyOf(packed.size-1).inputStream().catalogReader() }.isFailure)
        }
    }
}
