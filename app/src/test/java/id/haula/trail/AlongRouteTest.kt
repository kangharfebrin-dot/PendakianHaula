package id.haula.trail

import org.junit.Assert.*
import org.junit.Test

class AlongRouteTest {
    private val a = Geo(-7.440,110.44, start = true)
    private val b = Geo(-7.430,110.44)
    private val c = Geo(-7.420,110.47, start = true)
    private val d = Geo(-7.410,110.47)
    private val water = Pin("Sumber",Geo(-7.435,110.4405),"Sumber air")
    private val hut = Pin("Pondok", Geo(-7.415,110.468),"Shelter")

    @Test fun comparesAlongDistanceAndPerpendicularOffsetWithoutLinkingGpxGaps() {
        val line = listOf(a,b,c,d)
        val inGap = Pin("Di celah",Geo(-7.425,110.455))
        val pins = listOf(hut,inGap,water)
        val result = nearRoute(line,pins,300.0)
        assertEquals(listOf(water,hut),result.map { it.pin })
        assertEquals(listOf(0,1),result.map { it.leg })
        assertEquals(distance(a,b)/2,result.first().along,.3)
        assertEquals(55.1,result.first().offset,1.0)
        assertEquals(220.5,result.last().offset,1.0)
        assertEquals(distance(a,b) + distance(c,d)/2,result.last().along,.3)
        assertEquals(listOf(water),itinerary(Trail("GPX",line,pins)).map { it.pin })
        val reversed = nearRoute(reversePath(line),pins,300.0)
        assertEquals(listOf(hut, water),reversed.map { it.pin })
        assertEquals(distance(c,d)/2,reversed.first().along,.3)
    }

    @Test fun widestRadiusIncludesSecondGridRowAndIgnoresDistantPins() {
        val point = Geo(.00399, 110.44)
        val near = Pin("Dekat",Geo(.00801,110.44))
        val far = Pin("Jauh",Geo(.00899,110.44))
        val result = nearRoute(listOf(point, point),listOf(far,near),500.0)
        assertEquals(near,result.single().pin)
        assertEquals(0.0,result.single().along,.001)
        assertTrue(nearRoute(listOf(point),listOf(near),300.0).isEmpty())
        assertTrue(nearRoute(emptyList(),listOf(near),300.0).isEmpty())
    }

    @Test fun longSegmentAndRepeatedPassKeepOneNearestOccurrencePerCandidate() {
        val line = listOf(a,b,a.copy(start = false),d)
        val found = nearRoute(line,listOf(water,hut),500.0)
        assertEquals(1, found.count { it.pin == water })
        assertEquals(1, found.first { it.pin == water }.index)
        val midpoint = Pin("Bukit",Geo(0.0,110.0))
        assertEquals(midpoint,nearRoute(listOf(Geo(-1.0,109.0),Geo(1.0,111.0)),
            listOf(midpoint),100.0).single().pin)
    }
}
