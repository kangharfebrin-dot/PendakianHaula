package id.haula.trail

import org.junit.Assert.*
import org.junit.Test

class MapLabelsTest {
    @Test fun tappingASummitNearACampChoosesClosestVisibleSymbol() {
        val center = Geo(-7.454, 110.44)
        val peak = Peak("Puncak", "Jawa", center)
        val camp = Pin("Kemah", center.copy(lat = center.lat + .0005))
        val user = Pin("Saya", center.copy(lon = center.lon - .0003))
        fun at(p: Geo, radius: Double = 100.0) =
            nearestFeature(p, radius, listOf(user), listOf(peak), camp)
        assertEquals(null to peak, at(center))
        assertEquals(camp to null, at(camp.at))
        assertEquals(user to null, at(user.at))
        assertEquals(null to null, at(center.copy(lon = center.lon + .001), 10.0))
        val same = user.copy(at = center)
        assertEquals(same to null, nearestFeature(center, 20.0, listOf(same), listOf(peak), same))
    }

    @Test fun titlesAvoidEachOtherMarkersAndContourText() {
        val labels = MapLabels()
        labels.reset(360,480,1f)
        labels.marker(110f, 100f, 7f)
        labels.marker(188f,100f,7f)
        assertTrue(labels.place(110f,100f,85f,18f,14f))
        assertTrue(labels.left < 110f)
        assertFalse(labels.contour(labels.left, labels.top, 32f, 15f))
        assertFalse(labels.contour(185f,95f,32f,15f))
        assertFalse(labels.contour(-10f,12f,18f,12f))
        assertTrue(labels.contour(10f,14f,40f,17f))
        assertFalse(labels.place(1f,1f,1000f,12f,12f))
        labels.reset(360,480,1f)
        assertTrue(labels.contour(10f,14f,40f,17f))
    }

    @Test fun symbolsAreIndividualAndUnknownTypesUseSimplePin() {
        val marks = listOf("Pos", "Shelter", "Kemah", "Basecamp", "Puncak", "Bahaya", "Sumber air")
        assertEquals(marks.size, marks.map { MapSymbol.from(it) }.distinct().size)
        assertEquals(MapSymbol.Pin, MapSymbol.from("Lainnya"))
    }
}
