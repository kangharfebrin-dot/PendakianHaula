package id.haula.trail

import org.junit.Assert.*
import org.junit.Test

class AcquisitionTest {
    @Test fun rapidStartEndsAtGoodFixOrBatteryDeadline() {
        val a = Acquisition()
        a.reset(1000)
        assertEquals(1, a.seconds(1000,45,false))
        assertEquals(1, a.seconds(30_999,45,true))
        assertEquals(45, a.seconds(31_000,45,true))
        assertEquals(1, a.seconds(90_999,6,false))
        assertEquals(6, a.seconds(91_000,6,false))
        a.sample(95_000,true,10.0)
        assertEquals(6, a.seconds(95_100,6,false))
    }

    @Test fun shortCanopyDropAcceleratesWithoutRestartingOnEachBadReading() {
        val a = Acquisition()
        a.reset(0)
        a.sample(1000,true,8.0)
        assertEquals(6,a.seconds(19000,6,false))
        assertEquals(1,a.seconds(21000,6,false))
        a.sample(23000,true,12.0)
        assertEquals(6,a.seconds(24000,6,false))
        a.sample(26000,true,39.0)
        a.sample(66000,false,153.0)
        assertEquals(1,a.seconds(75000,6,false))
        assertEquals(6,a.seconds(116000,6,false))
        a.sample(120000,true,8.0)
        assertEquals(45,a.seconds(182000,45,false))
        a.reset(185000)
        assertEquals(1,a.seconds(185000,45,false))
    }

    @Test fun previewCanNeverPromoteAStaleOrImpreciseFix() {
        assertTrue(usablePreview(300000,150f))
        assertFalse(usablePreview(300001,2f))
        assertFalse(usablePreview(-1,2f))
        assertFalse(usablePreview(1,Float.NaN))
        assertFalse(usablePreview(10,0f))
        assertFalse(usablePreview(0,151f))
        assertFalse(freshSatelliteFix(12001,9f))
        assertTrue(freshSatelliteFix(12000,48f))
        assertFalse(freshSatelliteFix(0,48.01f))
        assertEquals("Akurasi rendah",filterFix(null,Geo(-7.6,111.1),49.0,1))
    }
}
