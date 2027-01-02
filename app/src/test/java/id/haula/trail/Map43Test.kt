package id.haula.trail

import org.junit.Assert.*
import org.junit.Test
import org.mapsforge.core.model.Point
import kotlin.math.*

class Map43Test {
    private val center=Geo(-7.1,110.8)
    private val p=MapPlane(center,15.3,63.0,385)

    @Test fun zoomPivotStaysAtFingerFromStartToFinish() {
        val under=p.at(141.1,229.5)
        for(i in 0..40) {
            val next=p.transform(141.1,229.5,141.1,229.5,p.zoom+easeTap(i/40.0),p.angle)
            assertTrue(distance(under,next.at(141.1,229.5))<.0001)
        }
        assertTrue(easeTap(.02)<.003 && easeTap(.98)>.997)
        assertEquals(.0f,tileBlend(150))
        assertTrue(tileBlend(75) in .1f.. .5f)
    }

    @Test fun flingAndPredictionAreBoundedEvenAtVeryHighSpeed() {
        val slow=coast(270.0)
        val fast=coast(4200.0)
        assertTrue(fast.duration>slow.duration)
        assertTrue(coast(12000.0).seconds*12000<870)
        val lead=LeadVector(time=10L).next(p,p.pan(450.0,150.0),28L)
        val predicted=lead.prediction(120,p.scale,p.tile)!!
        assertTrue(hypot(predicted.first,predicted.second)<=p.tile*1.851)
        assertNull(lead.prediction(860,p.scale,p.tile))
    }

    @Test fun nearbyCorridorCannotPreloadAcrossGpxBreak() {
        val c=Corridor()
        val scale=256.0*(1 shl 16)
        val points=(0..10).map { center.copy(lon=center.lon+it*.002) }
        val origin=Point(tileX(center.lon,0)*scale-180,tileY(center.lat,0)*scale-150)
        val ahead=c.ahead(points,0.0,false,16,256,origin,360,300)
        assertTrue(ahead.size in 1..3)
        assertEquals(ahead.distinct(),ahead)
        val gap=points.mapIndexed { i,at->at.copy(start=i==1) }
        assertTrue(c.ahead(gap,0.0,false,16,256,origin,360,300).isEmpty())
        assertTrue(c.ahead(points,0.0,true,16,256,origin,360,300).isEmpty())
    }

    @Test fun geographicInkAndLiveChangesStayIndependentFromTheBase() {
        val a=Scene(mapTools=true,profile=Profile(showContours=true),position=center)
        assertTrue(a.sameLayers(a.copy(visual=center,observedAt=300,signalPower=33f,stepSketch=true)))
        assertTrue(a.screenWays)
        assertFalse(a.copy(ruler=true).screenWays)
        assertTrue(lineWeight(4.0,14.0,2f)<lineWeight(.4,18.5,2f))
    }
}
