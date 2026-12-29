package id.haula.trail

import android.location.GnssStatus
import org.junit.Assert.*
import org.junit.Test

class SignalStatusTest {
    @Test fun repeatedBandsCountAsOneSatelliteAndDifferentSystemsMayReuseNumbers() {
        val report = skyReport(listOf(
            Satellite(GnssStatus.CONSTELLATION_GPS, 7, false),
            Satellite(GnssStatus.CONSTELLATION_GPS, 7, true),
            Satellite(GnssStatus.CONSTELLATION_GPS, 8, true),
            Satellite(GnssStatus.CONSTELLATION_GALILEO, 7, false),
            Satellite(GnssStatus.CONSTELLATION_BEIDOU, 8, true)
        ))
        assertEquals(4, report.total)
        assertEquals(3, report.used)
        assertEquals(SatelliteGroup("GPS",2,2),report.groups.first())
        assertEquals(0, skyReport(emptyList()).used)
    }

    @Test fun staleRejectedAndRestoredPositionsCannotBecomeCurrentGuidance() {
        val report = Live(fix = Geo(-7.0,110.0), accuracy = 4.0, interval = 2, acceptedAt = 1000L)
        assertEquals(12000,report.fixRemainingMs(1000))
        assertEquals(0,report.fixRemainingMs(999))
        assertEquals(0,report.fixRemainingMs(13000))
        assertEquals(0,report.copy(accuracy = 75.0).fixRemainingMs(1050))
        assertEquals(0,report.copy(accuracy = null).fixRemainingMs(1050))
        assertEquals(0,report.copy(acceptedAt = null).fixRemainingMs(1050))
        assertEquals(0,report.copy(fix = null).fixRemainingMs(1050))
        assertTrue(report.copy(interval = 45).fixRemainingMs(50000) > 0)
        assertEquals(0,report.copy(interval = 45).fixRemainingMs(96000))
    }

    @Test fun receiverStatusAndCachedPreviewNeverCountAsAnAcceptedSample() {
        val sky = skyReport(listOf(Satellite(GnssStatus.CONSTELLATION_GPS, 1, true)))
        val searching = PositionSearch(sky = sky, enabled = true, firstFixMs = 4600)
        assertNull(searching.current)
        assertEquals("Mencari GPS • 1/1 satelit dipakai", searching.message)
        assertNull(searching.preview)
    }
}
